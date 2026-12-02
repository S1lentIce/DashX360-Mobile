package com.zivvoz.dashx360
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.*
import android.widget.*
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors

/** Real native GLB rendering for user-supplied authorized assets. Not a 360sona SDK or editor. */
class NativeAvatarActivity:Activity(){
    private lateinit var surface:SurfaceView
    private lateinit var label:TextView
    private var viewer:ModelViewer?=null
    private var running=false
    private var loading=false
    private val io=Executors.newSingleThreadExecutor()
    private val model by lazy{File(filesDir,"avatar-model.glb")}
    private var start=0L
    private val frame=object:Choreographer.FrameCallback{
        override fun doFrame(time:Long){
            if(!running)return
            val v=viewer
            if(v!=null){
                if(start==0L)start=time
                v.animator?.let{a->if(a.animationCount>0){a.applyAnimation(0,((time-start)/1e9).toFloat());a.updateBoneMatrices()}}
                v.render(time)
            }
            if(running)Choreographer.getInstance().postFrameCallback(this)
        }
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state);window.decorView.systemUiVisibility=5894
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff3c4647.toInt())}
        label=TextView(this).apply{text="Native 3D avatar gallery • import an authorized GLB";setTextColor(android.graphics.Color.WHITE);textSize=18f;setPadding(16,8,16,8)}
        root.addView(label)
        val bar=LinearLayout(this)
        fun button(name:String,action:()->Unit){bar.addView(Button(this).apply{text=name;isAllCaps=false;setOnClickListener{action()}},LinearLayout.LayoutParams(0,-2,1f))}
        button("Import GLB"){if(!loading)startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},301)}
        button("Reset view"){if(!loading&&model.isFile)load()}
        button("Remove"){if(!loading)android.app.AlertDialog.Builder(this).setTitle("Remove avatar copy?").setMessage("Original file is unchanged.").setPositiveButton("Remove"){_,_->viewer?.destroyModel();model.delete();label.text="No avatar selected"}.setNegativeButton("Cancel",null).show()}
        button("Back"){MetroAudio.back(this);finish()}
        root.addView(bar);surface=SurfaceView(this);root.addView(surface,LinearLayout.LayoutParams(-1,0,1f));setContentView(root)
        runCatching{Utils.init();viewer=ModelViewer(surface);surface.setOnTouchListener(viewer)}.onFailure{label.text="Native renderer unavailable on this device";return}
        if(model.isFile)load()
    }
    private fun load(){
        if(loading||viewer==null)return
        loading=true;label.text="Loading local 3D model…"
        io.execute{
            val data=runCatching{require(model.length() in 20..(32L*1024*1024));model.readBytes().also{GlbPolicy.validate(it)}}
            runOnUiThread{loading=false;if(!isDestroyed&&!isFinishing){
                runCatching{val bytes=data.getOrThrow();val v=viewer?:error("Renderer unavailable");v.loadModelGlb(ByteBuffer.wrap(bytes));require(v.asset!=null){"Invalid GLB model"};v.transformToUnitCube();start=0;label.text="Local avatar • drag to rotate, pinch to zoom"}.onFailure{label.text="Unable to render this model"}
            }}
        }
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data)
        val uri=data?.data?:return;if(request!=301||result!=RESULT_OK||loading)return
        loading=true;label.text="Importing authorized GLB…"
        io.execute{
            val tmp=File(filesDir,"avatar-model.tmp")
            val ok=runCatching{contentResolver.openInputStream(uri)!!.use{input->tmp.outputStream().use{out->val b=ByteArray(65536);var total=0L;while(true){val n=input.read(b);if(n<0)break;total+=n;require(total<=32L*1024*1024);out.write(b,0,n)}}};GlbPolicy.validate(tmp.readBytes());require(tmp.renameTo(model))}.isSuccess
            tmp.delete()
            runOnUiThread{loading=false;if(!isDestroyed&&!isFinishing){if(ok)load()else label.text="Invalid or oversized GLB; previous model preserved"}}
        }
    }
    override fun onResume(){super.onResume();running=true;Choreographer.getInstance().postFrameCallback(frame)}
    override fun onPause(){running=false;Choreographer.getInstance().removeFrameCallback(frame);super.onPause()}
    override fun onDestroy(){running=false;Choreographer.getInstance().removeFrameCallback(frame);io.shutdownNow();super.onDestroy()}
}
object GlbPolicy{
    fun validate(bytes:ByteArray){
        require(bytes.size in 20..(32*1024*1024))
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(b.int==0x46546c67&&b.int==2&&b.int==bytes.size)
        val n=b.int;require(n in 2..minOf(bytes.size-20,2*1024*1024)&&n%4==0&&b.int==0x4e4f534a)
        val json=org.json.JSONObject(String(bytes,20,n,Charsets.UTF_8).trimEnd(' ','\u0000'))
        for(key in listOf("buffers","images")){
            val a=json.optJSONArray(key)?:continue
            require(a.length()<=256)
            for(i in 0 until a.length())require(!a.getJSONObject(i).has("uri")){"Only self-contained binary GLB models"}
        }
        require((json.optJSONArray("nodes")?.length()?:0)<=2048)
    }
}
