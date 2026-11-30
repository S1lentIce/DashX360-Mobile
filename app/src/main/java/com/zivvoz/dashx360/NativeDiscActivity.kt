package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.*
import android.widget.Toast
import java.io.File
import kotlin.math.abs

/** Experimental same-APK isolated process using pinned XenDroid JNI APIs. */
class NativeDiscActivity:Activity(),SurfaceHolder.Callback{
    private var core:Any?=null
    private var type:Class<*>?=null
    private var booted=false
    private var surfaceReady=false
    private var closing=false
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
            setContentView(view);view.requestFocus()
        }catch(t:Throwable){fail(t)}
    }
    private fun fail(t:Throwable){android.util.Log.e("DashX360Emu","Native core initialization",t);if(!isFinishing)AlertDialog.Builder(this).setTitle("Unable to start disc").setMessage((t.cause?:t).toString()).setPositiveButton("Dashboard"){_,_->finish()}.setCancelable(false).show()}
    override fun surfaceCreated(h:SurfaceHolder){if(closing||core==null)return;try{call("setup_surface",arrayOf(Surface::class.java),h.surface);surfaceReady=true;if(!booted){booted=true;call("boot")}else if(call("is_paused")==true)call("resume")}catch(t:Throwable){fail(t)}}
    override fun surfaceChanged(h:SurfaceHolder,f:Int,w:Int,height:Int){if(booted&&surfaceReady)runCatching{call("change_surface",arrayOf(ints,ints),w,height)}}
    override fun surfaceDestroyed(h:SurfaceHolder){surfaceReady=false;if(booted&&!closing)runCatching{call("pause");call("setup_surface",arrayOf(Surface::class.java),null)}}
    private fun ready():Boolean=booted&&surfaceReady&&!closing&&runCatching{call("is_running")==true}.getOrDefault(false)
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
    override fun onBackPressed(){if(!booted){finish();return};runCatching{call("pause")};AlertDialog.Builder(this).setTitle("Xbox Guide").setItems(arrayOf("Resume game","Exit to dashboard")){_,i->if(i==0)runCatching{call("resume")}else finish()}.setOnCancelListener{runCatching{call("resume")}}.show()}
    override fun onPause(){if(booted&&!closing)runCatching{call("pause");call("flush_gpu_caches")};super.onPause()}
    override fun onResume(){super.onResume();if(booted&&surfaceReady&&!closing)runCatching{if(call("is_paused")==true)call("resume")}}
    override fun onDestroy(){closing=true;super.onDestroy();android.os.Process.killProcess(android.os.Process.myPid())}
}
