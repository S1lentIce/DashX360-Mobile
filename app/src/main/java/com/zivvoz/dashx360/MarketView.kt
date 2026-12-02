package com.zivvoz.dashx360
import android.graphics.*
import android.view.*
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator

/** Console-style full-screen tile grid and information pages. */
class MarketView(
    private val activity:android.app.Activity,private val heading:String,private val subtitle:String,
    private val cards:List<Card>,private val mode:String,
    private val artwork:(RecompCatalog.Entry)->Bitmap?,private val action:(Int)->Unit,private val back:()->Unit
):View(activity){
    data class Card(val label:String,val icon:String="info",val entry:RecompCatalog.Entry?=null,val detail:String="",val enabled:Boolean=true)
    private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var selected=if(mode=="tutorial")1 else 0
    private var dragMoved=false
    private var touchValid=false
    private var lastDragY=0f
    private var scale=1f;private var ox=0f;private var oy=0f
    private var downX=0f;private var downY=0f;private var focus=1f
    private var anim:ValueAnimator?=null
    init{isFocusableInTouchMode=true;isClickable=true;contentDescription=heading}
    private fun text(c:Canvas,t:String,x:Float,y:Float,size:Float,color:Int=Color.WHITE,bold:Boolean=false){
        p.color=color;p.textSize=size;p.typeface=Typeface.create(if(bold)"sans-serif-medium" else "sans-serif-light",0);c.drawText(t,x,y,p)
    }
    private fun rect(c:Canvas,r:RectF,color:Int){p.color=color;c.drawRect(r,p)}
    private fun wrap(c:Canvas,t:String,x:Float,y:Float,w:Float,size:Float,color:Int,max:Int=3){
        var yy=y;var line="";var n=0;p.textSize=size;p.typeface=Typeface.create("sans-serif-light",0)
        for(word in t.split(" ")){val next=if(line.isBlank())word else "$line $word";if(p.measureText(next)>w&&line.isNotBlank()){
            text(c,line,x,yy,size,color);n++;yy+=size*1.25f;line=word;if(n>=max)return
        }else line=next};if(line.isNotBlank()&&n<max)text(c,line,x,yy,size,color)
    }
    private fun start():Int=when(mode){"grid"->selected/10*10;"list"->(selected-2).coerceAtLeast(0).coerceAtMost((cards.size-6).coerceAtLeast(0));else->0}
    private fun rects():List<Pair<Int,RectF>>{
        val a=start()
        return when(mode){
            "home"->cards.indices.map{i->i to when(i){
                0->RectF(498f,176f,1180f,570f)
                else->{val n=i-1;val x=100f+(n%2)*194f;val y=176f+(n/2)*132f;RectF(x,y,x+184f,y+122f)}
            }}
            "tutorial"->cards.indices.map{i->i to when(i){0->RectF(100f,180f,1180f,440f);else->{val x=100f+(i-1)*365f;RectF(x,470f,x+350f,570f)}}}
            "grid"->(a until minOf(a+10,cards.size)).map{i->val n=i-a;val x=100f+(n%5)*218f;val y=166f+(n/5)*214f;i to RectF(x,y,x+207f,y+202f)}
            else->(a until minOf(a+6,cards.size)).map{i->val y=170f+(i-a)*72f;i to RectF(100f,y,1178f,y+66f)}
        }
    }
    override fun onDraw(c:Canvas){
        scale=minOf(width/1280f,height/720f).coerceAtLeast(.01f);ox=(width-1280*scale)/2;oy=(height-720*scale)/2
        p.shader=LinearGradient(0f,0f,0f,height.toFloat(),intArrayOf(0xff30383a.toInt(),0xff647071.toInt(),0xffa6aaa8.toInt()),floatArrayOf(0f,.55f,1f),Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,width.toFloat(),height.toFloat(),p);p.shader=null
        c.save();c.translate(ox,oy);c.scale(scale,scale)
        text(c,"recomp marketplace",100f,68f,25f,0xffd4dddd.toInt())
        c.save();c.clipRect(100f,80f,1190f,130f);text(c,heading,100f,123f,40f,Color.WHITE,true);c.restore()
        p.textSize=22f;text(c,subtitle.take(70),100f,153f,20f,0xffe0e6e4.toInt())
        for((i,r0) in rects().sortedBy{if(it.first==selected)1 else 0}){
            val card=cards[i];val active=i==selected
            c.save();if(active)c.scale(focus,focus,r0.centerX(),r0.centerY())
            val r=r0;rect(c,RectF(r.left+4,r.top+5,r.right+4,r.bottom+5),0x44000000)
            if(mode=="tutorial"&&i==0){rect(c,r,0xffe9eeed.toInt());wrap(c,card.label,r.left+34,r.top+55,r.width()-68f,32f,0xff303638.toInt(),5)}
            else if(mode=="tutorial"){rect(c,r,if(active)0xff028d02.toInt()else 0xff455052.toInt());wrap(c,card.label,r.left+20,r.top+58,r.width()-40f,25f,Color.WHITE,2)}
            else if(mode=="list"){
                rect(c,r,if(active)0xff028d02.toInt()else 0xffe9eeed.toInt())
                val color=if(active)Color.WHITE else 0xff303638.toInt()
                MetroIcons.draw(c,p,card.icon,r.left+16,r.top+19,28f,color)
                wrap(c,card.label,r.left+60,r.top+26,r.width()-80f,23f,color,2)
                if(card.detail.isNotBlank())wrap(c,card.detail,r.left+60,r.top+52,r.width()-80f,17f,color,1)
            }else{
                rect(c,r,if(card.entry==null)0xff138d05.toInt()else 0xff394749.toInt())
                val e=card.entry
                if(e!=null){
                    val image=artwork(e)
                    if(image!=null){
                        val top=if(mode=="home")r.top else r.top+4
                        val h=if(mode=="home")r.height() else r.height()-51f
                        val k=if(mode=="home")minOf(r.width()/image.width,h/image.height) else minOf(r.width()/image.width,h/image.height)
                        val ww=image.width*k;val hh=image.height*k;p.color=Color.WHITE
                        c.drawBitmap(image,null,RectF(r.centerX()-ww/2,top+(h-hh)/2,r.centerX()+ww/2,top+(h+hh)/2),p)
                    }else MetroIcons.draw(c,p,"gamepad",r.centerX()-34f,r.top+35f,68f,Color.WHITE)
                    val bottom=if(mode=="home")95f else 55f
                    rect(c,RectF(r.left,r.bottom-bottom,r.right,r.bottom),0xe523292a.toInt())
                    wrap(c,card.label,r.left+9,r.bottom-bottom+24f,r.width()-18f,if(mode=="home")29f else 18f,Color.WHITE,2)
                    if(mode=="home")text(c,card.detail.take(74),r.left+12,r.bottom-12,19f,0xffcbd4d2.toInt())
                    else text(c,(if(e.stage=="Release")"Public" else e.stage)+" • "+e.platform,r.left+9,r.bottom-7f,14f,0xffcbd4d2.toInt())
                }else{
                    MetroIcons.draw(c,p,card.icon,r.centerX()-26f,r.top+16f,52f,Color.WHITE)
                    wrap(c,card.label,r.left+10,r.bottom-32f,r.width()-18f,20f,Color.WHITE,2)
                }
            }
            if(active){p.color=Color.WHITE;p.style=Paint.Style.STROKE;p.strokeWidth=3f;c.drawRect(r,p);p.style=Paint.Style.FILL}
            c.restore()
        }
        val actions=listOf("A  Select" to 100f,"B  Back" to 330f)+(if(mode=="home")emptyList()else listOf("LB  Previous" to 550f,"RB  Next" to 790f))
        actions.forEach{(label,x)->rect(c,RectF(x,625f,x+200f,680f),0x38404040);text(c,label,x+15,660f,22f)}
        if(mode=="grid"||mode=="list")text(c,(selected+1).coerceAtMost(cards.size).toString()+" / "+cards.size,1040f,665f,22f)
        c.restore()
    }
    private fun focusTo(next:Int){
        if(cards.isEmpty())return
        selected=next.coerceIn(if(mode=="tutorial")1 else 0,cards.lastIndex);anim?.cancel();anim=ValueAnimator.ofFloat(1f,1.035f).apply{duration=140;interpolator=DecelerateInterpolator();addUpdateListener{focus=it.animatedValue as Float;invalidate()};start()};invalidate()
    }
    private fun pageBy(delta:Int){if(mode=="tutorial"){action(if(delta<0)2 else 1);return};if(mode!="home")focusTo(selected+delta*if(mode=="grid")10 else 6)}
    private fun select(){if(cards.getOrNull(selected)?.enabled==true){MetroAudio.select(activity);action(selected)}}
    private fun move(dx:Int,dy:Int){
        if(mode=="list"||mode=="tutorial"){focusTo((selected+if(dy!=0)dy else dx).coerceAtLeast(if(mode=="tutorial")1 else 0));return}
        if(mode=="grid"){focusTo(selected+if(dy!=0)dy*5 else dx);return}
        val rs=rects();val r=rs.firstOrNull{it.first==selected}?.second?:return
        val next=rs.filter{it.first!=selected}.mapNotNull{(i,b)->val x=b.centerX()-r.centerX();val y=b.centerY()-r.centerY();if(dx*x+dy*y<=0)null else i to (kotlin.math.abs(dx*x+dy*y)+2*kotlin.math.abs(dy*x+dx*y))}.minByOrNull{it.second}
        if(next!=null)focusTo(next.first)
    }
    override fun onKeyDown(code:Int,e:KeyEvent):Boolean{
        when(code){
            KeyEvent.KEYCODE_DPAD_LEFT->move(-1,0);KeyEvent.KEYCODE_DPAD_RIGHT->move(1,0)
            KeyEvent.KEYCODE_DPAD_UP->move(0,-1);KeyEvent.KEYCODE_DPAD_DOWN->move(0,1)
            KeyEvent.KEYCODE_BUTTON_L1->pageBy(-1)
            KeyEvent.KEYCODE_BUTTON_R1->pageBy(1)
            KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->if(e.repeatCount==0)select()
            KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BACK,KeyEvent.KEYCODE_ESCAPE->{MetroAudio.back(activity);back()}
            else->return super.onKeyDown(code,e)
        };return true
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        val x=(e.x-ox)/scale;val y=(e.y-oy)/scale
        if(e.actionMasked==MotionEvent.ACTION_DOWN){downX=x;downY=y;lastDragY=y;dragMoved=false;touchValid=true;return true}
        if(e.actionMasked==MotionEvent.ACTION_CANCEL){touchValid=false;return true}
        if(e.actionMasked==MotionEvent.ACTION_MOVE&&touchValid&&mode=="list"){
            val steps=((lastDragY-y)/60f).toInt()
            if(steps!=0){focusTo(selected+steps);lastDragY-=steps*60f;dragMoved=true};return true
        }
        if(e.actionMasked==MotionEvent.ACTION_UP&&touchValid){
            touchValid=false
            if(dragMoved)return true
            val dx=x-downX;val dy=y-downY
            if(mode in listOf("grid","list")&&(kotlin.math.abs(dx)>80||kotlin.math.abs(dy)>80)){focusTo(selected+if(mode=="grid"){if(dx+dy<0)10 else -10}else{if(dy<0)4 else -4});return true}
            if(y in 625f..680f){when(x){in 100f..300f->select();in 330f..530f->{MetroAudio.back(activity);back()};in 550f..750f->pageBy(-1);in 790f..990f->pageBy(1)};return true}
            rects().firstOrNull{it.second.contains(x,y)&&cards[it.first].enabled}?.let{focusTo(it.first);select()}
        };return true
    }
    override fun onDetachedFromWindow(){anim?.cancel();super.onDetachedFromWindow()}
}
