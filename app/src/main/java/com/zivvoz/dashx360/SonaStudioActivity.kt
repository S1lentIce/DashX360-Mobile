package com.zivvoz.dashx360

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.graphics.Color
import android.util.AtomicFile
import android.view.*
import android.widget.*
import java.io.File
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object SonaBridge {
    val loaded by lazy { runCatching { System.loadLibrary("dashsona");true }.getOrDefault(false) }
    external fun create(licence:ByteArray,catalogue:ByteArray,saved:ByteArray?):Long
    external fun frame(h:Long,w:Int,height:Int,dt:Float,yaw:Float,zoom:Float):Int
    external fun edit(h:Long,command:Int):String
    external fun save(h:Long):ByteArray?
    external fun close(h:Long,lost:Boolean)
}

/** The authentic renderer is optional and runs in its own GL owner thread. */
class SonaStudioActivity:Activity(){
    companion object { fun available()=SonaBridge.loaded }
    private lateinit var gl:GLSurfaceView
    private lateinit var status:TextView
    private val appearance by lazy { AtomicFile(File(filesDir,"sona-avatar.manifest")) }
    private var licence=ByteArray(0)
    private var catalogue=ByteArray(0)
    private var handle=0L // GL thread only
    private var widthPx=0;private var heightPx=0
    private var last=0L;private var lastStatus=Int.MIN_VALUE
    @Volatile private var yaw=0f
    @Volatile private var zoom=1f
    @Volatile private var paused=false
    private fun say(value:String){runOnUiThread{if(!isFinishing&&!isDestroyed)status.text=value}}
    override fun onCreate(state:Bundle?){
        super.onCreate(state);window.decorView.systemUiVisibility=5894
        if(!available()){Toast.makeText(this,"Licensed SDK build required",Toast.LENGTH_LONG).show();finish();return}
        val data=runCatching{
            licence=assets.open("sona/sona-licence.json").use{it.readBytes()}
            catalogue=assets.open("sona/sona-catalogue.bin").use{it.readBytes()}
            require(licence.size in 1..65536&&catalogue.size in 1..(16*1024*1024))
        }
        if(data.isFailure){Toast.makeText(this,"SDK files missing",Toast.LENGTH_LONG).show();finish();return}
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff343f3d.toInt())}
        val heading=TextView(this).apply{text="Avatar Studio";textSize=27f;setTextColor(Color.WHITE);setPadding(20,8,20,8)}
        status=TextView(this).apply{text="Checking 360sona licence…";textSize=15f;setTextColor(Color.WHITE);setPadding(20,4,20,6)}
        root.addView(heading);root.addView(status)
        val content=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(12,4,12,4)}
        val scroll=ScrollView(this).apply{addView(panel)}
        fun button(label:String,run:()->Unit){
            panel.addView(Button(this).apply{text=label;isAllCaps=false;setTextColor(Color.WHITE);backgroundTintList=android.content.res.ColorStateList.valueOf(0xff107c10.toInt());setOnClickListener{run()}},LinearLayout.LayoutParams(-1,-2))
        }
        listOf("Casual","Smart","Sporty","Random look","Shirt","Trousers","Shoes","Hair","Headwear","Glasses","Eyes","Eyebrows","Mouth","Facial hair","Chin","Nose","Ears","New male avatar","New female avatar","Skin tone","Hair colour","Eye colour").forEachIndexed{i,name->button(name){if(!paused)gl.queueEvent{if(handle!=0L)say(SonaBridge.edit(handle,i))}}}
        button("Save avatar"){saveAvatar()}
        button("My 360sona account"){startActivityForResult(Intent(this,SonaAccountActivity::class.java),701)}
        button("Reset camera"){yaw=0f;zoom=1f}
        button("Reload Studio"){recreate()}
        button("Back"){MetroAudio.back(this);finish()}
        content.addView(scroll,LinearLayout.LayoutParams(0,-1,1f))
        gl=GLSurfaceView(this).apply{
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8,8,8,8,16,0)
            preserveEGLContextOnPause=false
            setRenderer(object:GLSurfaceView.Renderer{
                override fun onSurfaceCreated(unused:GL10?,config:EGLConfig?){
                    if(handle!=0L){SonaBridge.close(handle,true);handle=0}
                    last=0;lastStatus=Int.MIN_VALUE
                    val saved=runCatching{appearance.readFully().takeIf{it.size==1000}}.getOrNull()
                    runCatching{handle=SonaBridge.create(licence,catalogue,saved)}.onFailure{say("360sona initialization failed: "+(it.message?:"Unknown error"))}
                }
                override fun onSurfaceChanged(unused:GL10?,w:Int,h:Int){widthPx=w;heightPx=h}
                override fun onDrawFrame(unused:GL10?){
                    if(handle==0L||paused)return
                    val now=System.nanoTime();val dt=if(last==0L)0f else ((now-last)/1e9).toFloat().coerceIn(0f,.1f);last=now
                    val result=SonaBridge.frame(handle,widthPx,heightPx,dt,yaw,zoom)
                    if(result!=lastStatus){lastStatus=result;say(when(result){
                        0->"Ready • drag to rotate, pinch to zoom";1->"Building avatar…";2->"Checking licence and connecting to 360sona…"
                        -3,-4,-11,-12->"SDK licence / app / platform rejected ($result)"
                        -5,-16->"360sona assets unreachable ($result). Reopen when connected."
                        else->"Renderer / avatar error ($result). Reopen to retry."
                    })}
                }
            })
        }
        val detector=ScaleGestureDetector(this,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
            override fun onScale(d:ScaleGestureDetector):Boolean{zoom=(zoom*d.scaleFactor).coerceIn(.65f,1.8f);return true}
        })
        var previous=0f
        gl.setOnTouchListener{_,e->
            detector.onTouchEvent(e)
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->previous=e.x
                MotionEvent.ACTION_MOVE->{if(!detector.isInProgress&&e.pointerCount==1)yaw=(yaw+(e.x-previous)*.5f)%360f;previous=e.x}
                MotionEvent.ACTION_POINTER_UP->previous=e.getX(if(e.actionIndex==0&&e.pointerCount>1)1 else 0)
            };true
        }
        content.addView(gl,LinearLayout.LayoutParams(0,-1,2f))
        root.addView(content,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(TextView(this).apply{text="Powered by 360sona";textSize=14f;setTextColor(Color.WHITE);setPadding(20,6,20,6);setOnClickListener{runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://360sona.com")))}}})
        setContentView(root)
    }
    private fun saveAvatar(){
        if(!::gl.isInitialized||paused)return
        gl.queueEvent{
            val bytes=if(handle!=0L)SonaBridge.save(handle)else null
            if(bytes==null){say("Wait until the avatar is ready");return@queueEvent}
            var stream:java.io.FileOutputStream?=null
            try{stream=appearance.startWrite();stream.write(bytes);appearance.finishWrite(stream);say("Avatar saved locally")}
            catch(e:Exception){stream?.let{appearance.failWrite(it)};say("Could not save avatar")}
        }
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){super.onActivityResult(request,result,data);if(request==701&&result==RESULT_OK)recreate()}
    override fun onResume(){super.onResume();paused=false;if(::gl.isInitialized)gl.onResume()}
    override fun onPause(){
        paused=true
        if(::gl.isInitialized){
            // Queue disposal before pausing EGL. All renderer calls stay on the owner thread.
            gl.queueEvent{if(handle!=0L){SonaBridge.close(handle,false);handle=0}}
            gl.onPause()
        }
        super.onPause()
    }
    override fun onBackPressed(){MetroAudio.back(this);finish()}
}
