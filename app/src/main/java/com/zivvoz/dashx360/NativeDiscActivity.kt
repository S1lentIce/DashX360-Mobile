package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.*
import android.widget.Toast
import android.widget.FrameLayout
import android.widget.TextView
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import java.io.File
import kotlin.math.abs

/** Experimental same-APK isolated process using pinned XenDroid JNI APIs. */
class NativeDiscActivity:Activity(),SurfaceHolder.Callback{
    private var core:Any?=null
    private var type:Class<*>?=null
    private var booted=false
    private var surfaceReady=false
    private var closing=false
    private var guideVisible=false
    private var controls:TouchPad?=null
    private val handler=android.os.Handler(android.os.Looper.getMainLooper())
    private var fpsView:TextView?=null
    private var showFps=false
    private var gameId=""
    private var gameName="Xbox 360 game"
    private var touchEnabled=true
    private val settings by lazy{getSharedPreferences("emu_settings",0)}
    private val ticker=object:Runnable{override fun run(){if(closing)return;val v=fpsView;v?.visibility=if(showFps)View.VISIBLE else View.GONE;if(showFps&&ready()){val fps=runCatching{(call("average_fps") as Number).toDouble()}.getOrDefault(0.0);v?.text=String.format(java.util.Locale.US,"%.1f FPS",fps)};handler.postDelayed(this,1000)}}
    private val ints=Int::class.javaPrimitiveType!!
    private val bool=Boolean::class.javaPrimitiveType!!
    private fun call(name:String,types:Array<Class<*>> = emptyArray(),vararg args:Any?):Any?=type!!.getMethod(name,*types).invoke(core,*args)
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility=5894
        try{
            require(Build.VERSION.SDK_INT>=29&&Build.SUPPORTED_ABIS.contains("arm64-v8a"))
            require(packageManager.hasSystemFeature("android.hardware.vulkan.version"))
            val path=File(intent.getStringExtra("path")?:error("No disc")).canonicalFile
            val folder=File(getExternalFilesDir(null)?:filesDir,"virtual-discs").canonicalFile
            require(path.parentFile==folder&&path.isFile)
            gameId=path.name;gameName=intent.getStringExtra("name")?:gameName
            touchEnabled=settings.getBoolean(gameId+".touch",true);showFps=settings.getBoolean(gameId+".fps",false)
            // Avoid the upstream Application's eager native initialization in the dashboard process.
            val app=Class.forName("xendroid.compose.Application")
            app.getField("ctx").set(null,applicationContext)
            val processor=Class.forName("xendroid.hardware.ProcessorInfo")
            val gpu=processor.getMethod("gpu_get_physical_device_name_vk").invoke(null) as? String
            require(!gpu.isNullOrBlank()){"Vulkan device unavailable"}
            app.getField("gpu_device_name_vk").set(null,gpu)
            val storage=getExternalFilesDir("compose")?:error("Storage unavailable")
            listOf("cache","cache0","cache1").forEach{File(storage,it).mkdirs()}
            val config=File(storage,"xenia-canary.config.toml")
            val defaults=File(storage,"default_config.toml")
            assets.open("config/default_config.toml").use{input->defaults.outputStream().use{input.copyTo(it)}}
            if(!config.exists())defaults.copyTo(config)
            val uriList=File(storage,"uri_info_list.json");if(!uriList.exists())uriList.writeText("{}")
            type=Class.forName("xendroid.compose.Emulator")
            type!!.getMethod("load_library").invoke(null)
            core=type!!.getField("get").get(null)
            call("setup_context",arrayOf(Context::class.java),this)
            call("setup_game_path",arrayOf(String::class.java),path.absolutePath)
            call("setup_launch_args",arrayOf(Array<String>::class.java),arrayOf("--storage_root="+storage.absolutePath,"--config="+config.absolutePath,"--log_file="+File(storage,"xe.log").absolutePath))
            call("setup_uri_info_list_file",arrayOf(String::class.java),uriList.absolutePath)
            val view=SurfaceView(this).apply{isFocusableInTouchMode=true;holder.addCallback(this@NativeDiscActivity)}
            val root=FrameLayout(this)
            root.addView(view,FrameLayout.LayoutParams(-1,-1))
            controls=TouchPad().apply{visibility=if(!touchEnabled||hasController())View.GONE else View.VISIBLE}
            root.addView(controls,FrameLayout.LayoutParams(-1,-1))
            val guide=TextView(this).apply{text="☰";textSize=24f;setTextColor(Color.WHITE);setBackgroundColor(0x66333333);gravity=Gravity.CENTER;setOnClickListener{onBackPressed()}}
            root.addView(guide,FrameLayout.LayoutParams(dp(48),dp(40),Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            fpsView=TextView(this).apply{setTextColor(Color.WHITE);setBackgroundColor(0x88000000.toInt());textSize=14f;visibility=View.GONE}
            root.addView(fpsView,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.RIGHT))
            setContentView(root);view.requestFocus();handler.post(ticker)
        }catch(t:Throwable){fail(t)}
    }
    private fun fail(t:Throwable){android.util.Log.e("DashX360Emu","Native core initialization",t);if(!isFinishing)AlertDialog.Builder(this).setTitle("Unable to start disc").setMessage((t.cause?:t).toString()).setPositiveButton("Dashboard"){_,_->finish()}.setCancelable(false).show()}
    override fun surfaceCreated(h:SurfaceHolder){if(closing||core==null)return;try{call("setup_surface",arrayOf(Surface::class.java),h.surface);surfaceReady=true;if(!booted){booted=true;call("boot")}else if(call("is_paused")==true)call("resume")}catch(t:Throwable){fail(t)}}
    override fun surfaceChanged(h:SurfaceHolder,f:Int,w:Int,height:Int){if(booted&&surfaceReady)runCatching{call("change_surface",arrayOf(ints,ints),w,height)}}
    override fun surfaceDestroyed(h:SurfaceHolder){surfaceReady=false;if(booted&&!closing)runCatching{call("pause");call("setup_surface",arrayOf(Surface::class.java),null)}}
    private fun ready():Boolean=booted&&surfaceReady&&!closing&&!guideVisible&&runCatching{call("is_running")==true}.getOrDefault(false)
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun hasController()=InputDevice.getDeviceIds().any{id->val s=InputDevice.getDevice(id)?.sources?:0;(s and InputDevice.SOURCE_GAMEPAD)==InputDevice.SOURCE_GAMEPAD}
    private inner class TouchPad:View(this@NativeDiscActivity){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private val held=mutableMapOf<Int,Int>()
        private val sticks=mutableMapOf<Int,Int>()
        private val positions=mutableMapOf<Int,Pair<Float,Float>>()
        private fun center(i:Int)=width*(if(i==0).35f else .65f) to height*.72f
        private fun stickRadius()=minOf(width,height)*.125f
        private val buttons=listOf(Triple(0,"◀",.08f to .76f),Triple(1,"▲",.15f to .64f),Triple(2,"▶",.22f to .76f),Triple(3,"▼",.15f to .88f),Triple(4,"A",.88f to .88f),Triple(5,"B",.95f to .76f),Triple(6,"X",.81f to .76f),Triple(7,"Y",.88f to .64f),Triple(10,"LB",.10f to .16f),Triple(11,"RB",.90f to .16f),Triple(14,"LT",.10f to .32f),Triple(15,"RT",.90f to .32f),Triple(8,"Back",.42f to .90f),Triple(9,"Start",.58f to .90f))
        private fun radius()=minOf(width,height)*.058f
        override fun onDraw(c:Canvas){
            super.onDraw(c);val r=radius()
            for((key,label,pos) in buttons){val x=width*pos.first;val y=height*pos.second;paint.color=if(held.containsValue(key))0xBB028D02.toInt()else 0x66454545;c.drawCircle(x,y,r,paint);paint.color=0xDDFFFFFF.toInt();paint.textSize=r*.72f;paint.textAlign=Paint.Align.CENTER;c.drawText(label,x,y-(paint.ascent()+paint.descent())/2,paint)}
            for(i in 0..1){val (x,y)=center(i);val sr=stickRadius();paint.color=0x66454545;c.drawCircle(x,y,sr,paint);val pos=positions[i]?: (0f to 0f);paint.color=0x99C7C9C8.toInt();c.drawCircle(x+pos.first*sr,y+pos.second*sr,sr*.48f,paint)}
        }
        private fun hit(x:Float,y:Float):Int?=buttons.firstOrNull{val dx=x-width*it.third.first;val dy=y-height*it.third.second;dx*dx+dy*dy<=radius()*radius()*1.5f}?.first
        private fun axis(i:Int,x:Float,y:Float){
            val k=if(i==0)16 else 20
            fun send(v:Float,negative:Int,positive:Int){
                val magnitude=if(abs(v)<.10f)0 else (abs(v).coerceAtMost(1f)*32767).toInt()
                input(negative,v<0&&magnitude>0,if(v<0)magnitude else 0);input(positive,v>0&&magnitude>0,if(v>0)magnitude else 0)
            }
            if(ready()){send(x,k,k+2);send(y,k+1,k+3)}
        }
        fun release(){
            held.values.toSet().forEach{input(it,false)}
            if(core!=null&&booted){positions.keys.forEach{i->val k=if(i==0)16 else 20;for(j in k..k+3)input(j,false,0)}}
            held.clear();sticks.clear();positions.clear();invalidate()
        }
        private fun update(id:Int,x:Float,y:Float){
            val stick=sticks[id]
            if(stick!=null){val (cx,cy)=center(stick);val dx=(x-cx)/stickRadius().coerceAtLeast(1f);val dy=(y-cy)/stickRadius().coerceAtLeast(1f);val length=kotlin.math.sqrt(dx*dx+dy*dy).coerceAtLeast(1f);val xx=dx/length;val yy=dy/length;positions[stick]=xx to yy;axis(stick,xx,yy);invalidate();return}
            val before=held[id];val next=hit(x,y);if(before==next)return
            if(before!=null){held.remove(id);if(before !in held.values)input(before,false)}
            if(next!=null&&ready()){if(next !in held.values)input(next,true);held[id]=next};invalidate()
        }
        private fun down(id:Int,x:Float,y:Float){
            for(i in 0..1){val (cx,cy)=center(i);val dx=x-cx;val dy=y-cy;if(i !in sticks.values&&dx*dx+dy*dy<=stickRadius()*stickRadius()){sticks[id]=i;update(id,x,y);return}}
            update(id,x,y)
        }
        override fun onTouchEvent(e:MotionEvent):Boolean{
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN,MotionEvent.ACTION_POINTER_DOWN->{val i=e.actionIndex;down(e.getPointerId(i),e.getX(i),e.getY(i))}
                MotionEvent.ACTION_MOVE->{for(i in 0 until e.pointerCount)update(e.getPointerId(i),e.getX(i),e.getY(i))}
                MotionEvent.ACTION_UP,MotionEvent.ACTION_POINTER_UP->{val id=e.getPointerId(e.actionIndex);sticks.remove(id)?.let{positions.remove(it);axis(it,0f,0f)};held.remove(id)?.let{if(it !in held.values)input(it,false)};invalidate()}
                MotionEvent.ACTION_CANCEL->release()
            };return true
        }
    }
    private val mapping=mapOf(KeyEvent.KEYCODE_DPAD_LEFT to 0,KeyEvent.KEYCODE_DPAD_UP to 1,KeyEvent.KEYCODE_DPAD_RIGHT to 2,KeyEvent.KEYCODE_DPAD_DOWN to 3,KeyEvent.KEYCODE_BUTTON_A to 4,KeyEvent.KEYCODE_BUTTON_B to 5,KeyEvent.KEYCODE_BUTTON_X to 6,KeyEvent.KEYCODE_BUTTON_Y to 7,KeyEvent.KEYCODE_BUTTON_SELECT to 8,KeyEvent.KEYCODE_BUTTON_START to 9,KeyEvent.KEYCODE_BUTTON_L1 to 10,KeyEvent.KEYCODE_BUTTON_R1 to 11,KeyEvent.KEYCODE_BUTTON_L2 to 14,KeyEvent.KEYCODE_BUTTON_R2 to 15)
    private fun input(key:Int,down:Boolean,value:Int=-1){runCatching{call("key_event",arrayOf(ints,bool,ints),key,down,value)}}
    override fun dispatchKeyEvent(e:KeyEvent):Boolean{
        if(e.keyCode==KeyEvent.KEYCODE_BUTTON_MODE&&e.action==KeyEvent.ACTION_DOWN){onBackPressed();return true}
        val k=mapping[e.keyCode]?:return super.dispatchKeyEvent(e);if(ready()&&e.repeatCount==0)input(k,e.action==KeyEvent.ACTION_DOWN);return true
    }
    override fun onGenericMotionEvent(e:MotionEvent):Boolean{
        if((e.source and InputDevice.SOURCE_JOYSTICK)!=InputDevice.SOURCE_JOYSTICK)return super.onGenericMotionEvent(e)
        if(ready()){
            val axes=listOf(e.getAxisValue(MotionEvent.AXIS_X),e.getAxisValue(MotionEvent.AXIS_Y),e.getAxisValue(MotionEvent.AXIS_Z),e.getAxisValue(MotionEvent.AXIS_RZ))
            axes.forEachIndexed{i,v->val magnitude=if(abs(v)<.12f)0 else (abs(v).coerceAtMost(1f)*32767).toInt();val k=listOf(16,17,20,21)[i];input(k,v<0&&magnitude>0,if(v<0)magnitude else 0);input(k+2,v>0&&magnitude>0,if(v>0)magnitude else 0)}
        };return true
    }
    override fun onBackPressed(){
        if(!booted){finish();return}
        if(guideVisible)return
        controls?.release();guideVisible=true
        runCatching{call("pause")}
        fun resumeGame(){guideVisible=false;runCatching{call("resume")}}
        AlertDialog.Builder(this).setTitle("Xbox Guide • "+gameName).setItems(arrayOf("Resume game","Toggle touch controls","Toggle FPS display","Exit to dashboard")){_,i->when(i){0->resumeGame();1->{controls?.let{it.visibility=if(it.visibility==View.VISIBLE)View.GONE else View.VISIBLE;touchEnabled=it.visibility==View.VISIBLE};settings.edit().putBoolean(gameId+".touch",touchEnabled).apply();resumeGame()};2->{showFps=!showFps;settings.edit().putBoolean(gameId+".fps",showFps).apply();resumeGame()};3->finish()}}.setOnCancelListener{resumeGame()}.show()
    }
    override fun onPause(){controls?.release();if(booted&&!closing)runCatching{call("pause");call("flush_gpu_caches")};super.onPause()}
    override fun onResume(){super.onResume();if(booted&&surfaceReady&&!closing)runCatching{if(call("is_paused")==true)call("resume")}}
    override fun onDestroy(){closing=true;handler.removeCallbacksAndMessages(null);controls?.release();super.onDestroy();android.os.Process.killProcess(android.os.Process.myPid())}
}
