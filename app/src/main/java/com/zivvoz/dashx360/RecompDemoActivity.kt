package com.zivvoz.dashx360
import android.app.Activity
import android.os.Bundle
import android.graphics.*
import android.view.*
object RecompDemo {
    private external fun stepNative(x:Int,y:Int,tx:Int,ty:Int,score:Int,dx:Int,dy:Int):IntArray?
    fun available()=runCatching{require(android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a"));System.loadLibrary("dash_recomp_test");true}.getOrDefault(false)
    fun step(s:IntArray,dx:Int,dy:Int):IntArray?=runCatching{
        if(!available())null else stepNative(s[0],s[1],s[2],s[3],s[4],dx,dy)?.takeIf{it.size==261}
    }.getOrNull()
}
class RecompDemoActivity:Activity(){
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;val v=DemoView();setContentView(v);v.requestFocus()}
    private inner class DemoView:View(this@RecompDemoActivity){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        private var s=RecompDemo.step(intArrayOf(2,2,8,8,0),0,0)
        init{isFocusableInTouchMode=true;contentDescription="Original recompiled grid demo. Move with D-pad or touch."}
        private fun move(dx:Int,dy:Int){val old=s?:return;s=RecompDemo.step(old,dx,dy);invalidate()}
        override fun onDraw(c:Canvas){
            c.drawColor(0xff12191d.toInt());p.color=Color.WHITE;p.textSize=height*.042f;p.textAlign=Paint.Align.LEFT
            c.drawText("Native Recomp • Grid Runner",width*.04f,height*.07f,p)
            val frame=s
            if(frame==null){c.drawText("ARM64 demo unavailable",width*.04f,height*.20f,p);return}
            c.drawText("Score: "+frame[4],width*.04f,height*.14f,p)
            val edge=minOf(height*.76f,width*.48f);val x=width*.5f-edge/2;val y=height*.17f;val cell=edge/16
            for(i in 0 until 256){p.color=when(frame[i+5]){1->0xffffc54a.toInt();2->0xff75d34d.toInt();else->0xff263238.toInt()};val a=x+(i%16)*cell;val b=y+(i/16)*cell;c.drawRect(a,b,a+cell-1,b+cell-1,p)}
            val k=height*.10f;val lx=width*.12f;val rx=width*.88f;val my=height*.55f
            MetroIcons.draw(c,p,"left",lx-k/2,my-k/2,k,Color.WHITE);MetroIcons.draw(c,p,"right",rx-k/2,my-k/2,k,Color.WHITE)
            MetroIcons.draw(c,p,"up",lx-k/2,my-k*1.7f,k,Color.WHITE);MetroIcons.draw(c,p,"down",lx-k/2,my+k*.7f,k,Color.WHITE)
            p.color=Color.WHITE;p.textSize=height*.031f;c.drawText("D-pad or touch • B Back",width*.04f,height*.96f,p)
        }
        override fun onKeyDown(code:Int,event:KeyEvent):Boolean{
            when(code){KeyEvent.KEYCODE_DPAD_LEFT->move(-1,0);KeyEvent.KEYCODE_DPAD_RIGHT->move(1,0);KeyEvent.KEYCODE_DPAD_UP->move(0,-1);KeyEvent.KEYCODE_DPAD_DOWN->move(0,1);KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BACK->finish();else->return super.onKeyDown(code,event)};return true
        }
        override fun onTouchEvent(e:MotionEvent):Boolean{
            if(e.actionMasked==MotionEvent.ACTION_UP){
                if(e.y>height*.94f){finish();return true}
                if(e.x>width*.75f)move(1,0)else if(e.x<width*.25f){if(e.y<height*.48f)move(0,-1)else if(e.y>height*.62f)move(0,1)else move(-1,0)}
            };return true
        }
    }
}
