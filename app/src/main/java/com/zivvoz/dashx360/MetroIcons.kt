package com.zivvoz.dashx360

import android.graphics.*
import android.view.View
import android.view.KeyEvent
import android.view.MotionEvent

/** Original vector line icons; no emoji or platform-dependent symbol fonts. */
object MetroIcons{
    fun draw(c:Canvas,p:Paint,name:String,x:Float,y:Float,size:Float,color:Int){
        c.save();c.translate(x,y);c.scale(size/24f,size/24f)
        val q=Paint(Paint.ANTI_ALIAS_FLAG).apply{this.color=color;style=Paint.Style.STROKE;strokeWidth=1.8f;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
        fun line(a:Float,b:Float,d:Float,e:Float)=c.drawLine(a,b,d,e,q)
        fun path(vararg xy:Float){val v=Path();v.moveTo(xy[0],xy[1]);for(i in 2 until xy.size step 2)v.lineTo(xy[i],xy[i+1]);c.drawPath(v,q)}
        when(name){
            "disc"->{c.drawCircle(12f,12f,9f,q);c.drawCircle(12f,12f,2.5f,q);line(17f,6f,19f,8f)}
            "insert"->{c.drawRoundRect(3f,13f,21f,21f,2f,2f,q);line(12f,3f,12f,12f);path(8f,8f,12f,12f,16f,8f)}
            "play"->{path(8f,4f,20f,12f,8f,20f,8f,4f)}
            "eject"->{path(4f,15f,12f,5f,20f,15f,4f,15f);line(4f,20f,20f,20f)}
            "image"->{c.drawRoundRect(3f,3f,21f,21f,2f,2f,q);c.drawCircle(8f,8f,2f,q);path(4f,18f,10f,12f,14f,16f,17f,13f,21f,18f)}
            "filter"->{line(3f,5f,21f,5f);line(6f,12f,18f,12f);line(10f,19f,14f,19f)}
            "info"->{c.drawCircle(12f,12f,9f,q);line(12f,11f,12f,17f);c.drawCircle(12f,7f,.5f,q)}
            "back"->{path(12f,5f,5f,12f,12f,19f);line(5f,12f,21f,12f)}
            "star"->{val v=Path();for(i in 0..9){val a=-Math.PI/2+i*Math.PI/5;val r=if(i%2==0)10.0 else 4.5;val xx=12f+(kotlin.math.cos(a)*r).toFloat();val yy=12f+(kotlin.math.sin(a)*r).toFloat();if(i==0)v.moveTo(xx,yy)else v.lineTo(xx,yy)};v.close();c.drawPath(v,q)}
            "gamepad"->{c.drawRoundRect(2f,6f,22f,18f,5f,5f,q);line(6f,12f,12f,12f);line(9f,9f,9f,15f);c.drawCircle(16f,10f,1f,q);c.drawCircle(19f,14f,1f,q)}
            "menu"->{line(4f,6f,20f,6f);line(4f,12f,20f,12f);line(4f,18f,20f,18f)}
            "settings"->{c.drawCircle(12f,12f,7f,q);c.drawCircle(12f,12f,2.5f,q);for(i in 0..7){val a=i*Math.PI/4;line(12f+(kotlin.math.cos(a)*7).toFloat(),12f+(kotlin.math.sin(a)*7).toFloat(),12f+(kotlin.math.cos(a)*10).toFloat(),12f+(kotlin.math.sin(a)*10).toFloat())}}
            "speed"->{c.drawArc(3f,3f,21f,21f,180f,180f,false,q);line(12f,12f,17f,7f);line(4f,15f,20f,15f)}
            "left"->path(15f,5f,8f,12f,15f,19f)
            "right"->path(9f,5f,16f,12f,9f,19f)
            "up"->path(5f,15f,12f,8f,19f,15f)
            "down"->path(5f,9f,12f,16f,19f,9f)
            "exit"->{path(13f,4f,4f,4f,4f,20f,13f,20f);line(9f,12f,21f,12f);path(17f,8f,21f,12f,17f,16f)}
            "edit"->{path(4f,20f,5f,14f,16f,3f,21f,8f,10f,19f,4f,20f);line(14f,5f,19f,10f)}
            "trash"->{line(3f,6f,21f,6f);path(6f,6f,7f,21f,17f,21f,18f,6f);path(9f,6f,9f,3f,15f,3f,15f,6f)}
            else->{c.drawCircle(12f,12f,9f,q);line(8f,12f,16f,12f)}
        };c.restore()
    }
}

/** Full-screen console-style selector shared by library and in-game Guide. */
class MetroOverlay(private val activity:android.app.Activity,private val heading:String,private val items:List<Pair<String,String>>,private val selectedAction:(Int)->Unit,private val back:()->Unit):View(activity){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private var selected=0
    private var scale=1f;private var ox=0f;private var oy=0f
    private var touchDown=0f
    private var touchMoved=false
    private var touchValid=false
    init{isFocusableInTouchMode=true;isClickable=true;contentDescription=heading}
    private fun rect(c:Canvas,l:Float,t:Float,r:Float,b:Float,col:Int){p.color=col;c.drawRect(l,t,r,b,p)}
    private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,col:Int){p.color=col;p.textSize=size;p.typeface=Typeface.create("sans-serif-light",0);c.drawText(s,x,y,p)}
    override fun onDraw(c:Canvas){
        super.onDraw(c);c.drawColor(0xB9000000.toInt());scale=minOf(width/1280f,height/720f).coerceAtLeast(.01f);ox=(width-1280*scale)/2;oy=(height-720*scale)/2;c.save();c.translate(ox,oy);c.scale(scale,scale)
        val start=(selected-3).coerceAtLeast(0).coerceAtMost((items.size-8).coerceAtLeast(0))
        val count=minOf(8,items.size)
        rect(c,300f,95f,980f,625f,0xFFE8ECEE.toInt());rect(c,300f,95f,980f,161f,0xFF454B4E.toInt())
        c.save();c.clipRect(325f,95f,955f,161f);text(c,heading,326f,138f,29f,Color.WHITE);c.restore()
        for(i in start until minOf(start+8,items.size)){
            val y=166f+(i-start)*51f;val active=i==selected
            val color=if(active)Color.WHITE else 0xFF333638.toInt()
            rect(c,307f,y,973f,y+49f,if(active)0xFF028D02.toInt() else 0xFFF4F6F5.toInt())
            MetroIcons.draw(c,p,items[i].first,324f,y+11f,26f,color)
            c.save();c.clipRect(363f,y,963f,y+49f);text(c,items[i].second,365f,y+33f,23f,color);c.restore()
        }
        text(c,"A  Select     B  Back",326f,604f,18f,0xFF333638.toInt())
        if(items.size>count)text(c,(selected+1).toString()+" / "+items.size,879f,604f,18f,0xFF333638.toInt())
        c.restore()
    }
    private fun goBack(){MetroAudio.back(activity);back()}
    private fun select(i:Int){if(items[i].first=="back"||items[i].first=="exit")MetroAudio.back(activity);selectedAction(i)}
    fun key(code:Int):Boolean{
        when(code){
            KeyEvent.KEYCODE_DPAD_UP->selected=(selected-1).coerceAtLeast(0)
            KeyEvent.KEYCODE_DPAD_DOWN->selected=(selected+1).coerceAtMost(items.lastIndex)
            KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->select(selected)
            KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BACK,KeyEvent.KEYCODE_ESCAPE,KeyEvent.KEYCODE_BUTTON_MODE->goBack()
            else->return false
        };invalidate();return true
    }
    override fun onKeyDown(code:Int,event:KeyEvent):Boolean=key(code)||super.onKeyDown(code,event)
    override fun onTouchEvent(e:MotionEvent):Boolean{
        if(e.actionMasked==MotionEvent.ACTION_DOWN){touchDown=(e.y-oy)/scale;touchMoved=false;touchValid=true;return true}
        if(e.actionMasked==MotionEvent.ACTION_CANCEL){touchValid=false;return true}
        if(e.actionMasked==MotionEvent.ACTION_MOVE&&touchValid){
            val y=(e.y-oy)/scale;val step=((touchDown-y)/48f).toInt()
            if(step!=0&&items.isNotEmpty()){selected=(selected+step).coerceIn(0,items.lastIndex);touchDown-=step*48f;touchMoved=true;invalidate()};return true
        }
        if(e.actionMasked==MotionEvent.ACTION_UP&&touchValid){
            touchValid=false;if(touchMoved)return true
            val x=(e.x-ox)/scale;val y=(e.y-oy)/scale
            val delta=touchDown-y
            if(kotlin.math.abs(delta)>40f){selected=(selected+(delta/51f).toInt().let{if(it==0)if(delta>0)1 else -1 else it}).coerceIn(0,items.lastIndex);invalidate();return true}
            val start=(selected-3).coerceAtLeast(0).coerceAtMost((items.size-8).coerceAtLeast(0))
            if(x in 307f..973f&&y in 166f..574f){val i=start+((y-166f)/51f).toInt();if(i in items.indices){selected=i;select(i)}}else if(y in 578f..625f&&x in 320f..420f&&items.isNotEmpty())select(selected)else if(y in 578f..625f&&x in 420f..540f)goBack()else if(x !in 300f..980f)goBack()
            invalidate()
        };return true
    }
}
