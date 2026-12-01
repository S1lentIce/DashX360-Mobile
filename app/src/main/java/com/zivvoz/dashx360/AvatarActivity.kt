package com.zivvoz.dashx360
import android.app.Activity
import android.os.Bundle
import android.graphics.*
import android.view.*
/** Local original avatar art, not imported Microsoft models or Xbox account data. */
class AvatarActivity:Activity(){
    private val prefs by lazy{getSharedPreferences("avatar_local",0)}
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;val v=Editor();setContentView(v);v.requestFocus()}
    private inner class Editor:View(this@AvatarActivity){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        private val skin=intArrayOf(0xffffdbb5.toInt(),0xffdfac80.toInt(),0xffa76c45.toInt(),0xff6b4231.toInt())
        private val hair=intArrayOf(0xff4a3026.toInt(),0xff202023.toInt(),0xffc59650.toInt(),0xff9d4932.toInt())
        private val shirt=intArrayOf(0xff138d35.toInt(),0xff287bb9.toInt(),0xffaa3838.toInt(),0xff42464f.toInt(),0xffe4e5e6.toInt())
        private val labels=listOf("Skin tone","Hair color","Hair style","Shirt","Trousers","Glasses")
        private val counts=intArrayOf(4,4,3,5,3,2)
        private val values=IntArray(labels.size){prefs.getInt("part"+it,0).coerceIn(0,counts[it]-1)}
        private var selected=0;private var scale=1f;private var ox=0f;private var oy=0f
        init{isFocusableInTouchMode=true;contentDescription="Local avatar editor"}
        private fun change(delta:Int){values[selected]=(values[selected]+delta+counts[selected])%counts[selected];prefs.edit().putInt("part"+selected,values[selected]).apply();invalidate()}
        private fun rect(c:Canvas,l:Float,t:Float,r:Float,b:Float,color:Int,rad:Float=0f){p.color=color;c.drawRoundRect(l,t,r,b,rad,rad,p)}
        private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int=Color.WHITE){p.color=color;p.textSize=size;p.typeface=Typeface.create("sans-serif-light",0);c.drawText(s,x,y,p)}
        override fun onDraw(c:Canvas){
            c.drawColor(0xff475154.toInt());scale=minOf(width/1280f,height/720f).coerceAtLeast(.01f);ox=(width-1280*scale)/2;oy=(height-720*scale)/2;c.save();c.translate(ox,oy);c.scale(scale,scale)
            text(c,"Avatar Editor",180f,94f,40f);text(c,"Local avatar • original artwork",180f,128f,22f)
            for(i in labels.indices){val y=185f+i*65;rect(c,170f,y,680f,y+59,if(i==selected)0xff028d02.toInt()else 0xffe6ecee.toInt());val col=if(i==selected)Color.WHITE else 0xff333638.toInt();text(c,labels[i],191f,y+38,28f,col);text(c,(values[i]+1).toString()+" / "+counts[i],555f,y+38,24f,col)}
            val sk=skin[values[0]];val h=hair[values[1]];val sh=shirt[values[3]]
            p.color=0xff30383b.toInt();c.drawOval(790f,590f,1100f,624f,p)
            val pants=intArrayOf(0xff304364.toInt(),0xff28292d.toInt(),0xff92795c.toInt())[values[4]]
            rect(c,878f,415f,937f,587f,pants,20f);rect(c,948f,415f,1007f,587f,pants,20f)
            rect(c,860f,567f,939f,602f,0xff202327.toInt(),13f);rect(c,947f,567f,1026f,602f,0xff202327.toInt(),13f)
            rect(c,838f,295f,879f,445f,sk,20f);rect(c,1007f,295f,1048f,445f,sk,20f)
            rect(c,873f,279f,1014f,438f,sh,28f);rect(c,922f,256f,962f,298f,sk,12f)
            p.color=sk;c.drawOval(873f,137f,1010f,279f,p);c.drawOval(861f,193f,888f,227f,p);c.drawOval(995f,193f,1022f,227f,p)
            p.color=h;c.drawArc(867f,124f,1016f,234f,180f,180f,true,p)
            if(values[2]==1)rect(c,875f,138f,1009f,177f,h,14f)
            if(values[2]==2){rect(c,870f,159f,891f,238f,h,10f);rect(c,995f,159f,1017f,238f,h,10f)}
            p.color=0xff323238.toInt();c.drawCircle(919f,204f,5f,p);c.drawCircle(963f,204f,5f,p)
            p.style=Paint.Style.STROKE;p.strokeWidth=3f;c.drawArc(926f,222f,958f,246f,15f,150f,false,p)
            if(values[5]==1){c.drawRoundRect(898f,189f,936f,219f,6f,6f,p);c.drawRoundRect(946f,189f,984f,219f,6f,6f,p);c.drawLine(936f,202f,946f,202f,p)}
            p.style=Paint.Style.FILL;text(c,"A Change    B Back    Changes saved locally",180f,670f,24f);c.restore()
        }
        override fun onKeyDown(code:Int,event:KeyEvent):Boolean{when(code){KeyEvent.KEYCODE_DPAD_UP->selected=(selected-1).coerceAtLeast(0);KeyEvent.KEYCODE_DPAD_DOWN->selected=(selected+1).coerceAtMost(labels.lastIndex);KeyEvent.KEYCODE_DPAD_LEFT->change(-1);KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER->change(1);KeyEvent.KEYCODE_BACK,KeyEvent.KEYCODE_BUTTON_B->{MetroAudio.back(this@AvatarActivity);finish()};else->return super.onKeyDown(code,event)};invalidate();return true}
        override fun onTouchEvent(e:MotionEvent):Boolean{if(e.actionMasked==MotionEvent.ACTION_UP){val x=(e.x-ox)/scale;val y=(e.y-oy)/scale;if(y>=630){MetroAudio.back(this@AvatarActivity);finish()}else if(x in 170f..680f&&y in 185f..575f){selected=((y-185)/65).toInt().coerceIn(0,labels.lastIndex);change(1)}};return true}
    }
}
