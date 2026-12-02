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
    private lateinit var empty:TextView
    private var hasModel=false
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
            if(v!=null&&hasModel){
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
        label=TextView(this).apply{text="Optional GLB gallery • not the 360sona SDK";setTextColor(android.graphics.Color.WHITE);textSize=18f;setPadding(16,8,16,8)}
        root.addView(label)
        val bar=LinearLayout(this)
        fun button(name:String,action:()->Unit){bar.addView(Button(this).apply{text=name;isAllCaps=false;setOnClickListener{action()}},LinearLayout.LayoutParams(0,-2,1f))}
        button("Import GLB"){if(!loading)startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},301)}
        button("Reset view"){if(!loading&&model.isFile)load()}
        button("Remove"){if(!loading)android.app.AlertDialog.Builder(this).setTitle("Remove avatar copy?").setMessage("Original file is unchanged.").setPositiveButton("Remove"){_,_->viewer?.destroyModel();model.delete();hasModel=false;empty.visibility=View.VISIBLE;surface.visibility=View.INVISIBLE;label.text="No avatar selected"}.setNegativeButton("Cancel",null).show()}
        button("Back"){MetroAudio.back(this);finish()}
        root.addView(bar)
        val stage=FrameLayout(this).apply{setBackgroundColor(0xff25322c.toInt())}
        surface=SurfaceView(this).apply{visibility=View.INVISIBLE}
        empty=TextView(this).apply{text="No 3D model selected\n\nImport a self-contained .glb file you own.\nFor classic Xbox 360 avatars, return to Avatar Studio.\nThe SDK ZIP is not a 3D model.";gravity=Gravity.CENTER;textSize=20f;setTextColor(android.graphics.Color.WHITE);setPadding(28,16,28,16)}
        stage.addView(surface,FrameLayout.LayoutParams(-1,-1))
        stage.addView(empty,FrameLayout.LayoutParams(-1,-1))
        root.addView(stage,LinearLayout.LayoutParams(-1,0,1f));setContentView(root)
        if(model.isFile)load()
    }
    private fun load(){
        if(loading)return
        loading=true;label.text="Loading local 3D model…"
        io.execute{
            val data=runCatching{require(model.length() in 20..GlbPolicy.MAX_BYTES.toLong()){"Model exceeds 64 MiB or is empty"};model.readBytes().also{GlbPolicy.validate(it)}}
            runOnUiThread{loading=false;if(!isDestroyed&&!isFinishing){
                runCatching{showModel(data.getOrThrow())}.onFailure{failure(it)}
            }}
        }
    }
    private fun showModel(bytes:ByteArray){
        GlbPolicy.validate(bytes)
        val v=viewer?:run{Utils.init();ModelViewer(surface).also{viewer=it;surface.setOnTouchListener(it)}}
        val buffer=ByteBuffer.allocateDirect(bytes.size).apply{put(bytes);rewind()}
        v.loadModelGlb(buffer);require(v.asset!=null){"The renderer could not decode this GLB"}
        v.transformToUnitCube();start=0L;hasModel=true;empty.visibility=View.GONE;surface.visibility=View.VISIBLE
        label.text="Local model • drag to rotate, pinch to zoom"
    }
    private fun failure(e:Throwable){
        val msg=if(e is IllegalArgumentException||e is IllegalStateException)e.message?.take(160) else null
        label.text=msg?:"Unable to render the model on this device"
        if(!hasModel){surface.visibility=View.INVISIBLE;empty.visibility=View.VISIBLE}
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data)
        val uri=data?.data?:return;if(request!=301||result!=RESULT_OK||loading)return
        loading=true;label.text="Checking imported file…"
        io.execute{
            val tmp=File(filesDir,"avatar-model.tmp")
            val imported=runCatching{
                val input=contentResolver.openInputStream(uri)?:error("Could not open file")
                input.use{source->tmp.outputStream().use{out->val b=ByteArray(65536);var total=0L;while(true){if(Thread.currentThread().isInterrupted)error("Cancelled");val count=source.read(b);if(count<0)break;total+=count;require(total<=GlbPolicy.MAX_BYTES){"File exceeds 64 MiB"};out.write(b,0,count)}}}
                tmp.readBytes().also{GlbPolicy.validate(it)}
            }
            runOnUiThread{
                loading=false
                if(isDestroyed||isFinishing){tmp.delete();return@runOnUiThread}
                if(imported.isFailure){tmp.delete();failure(imported.exceptionOrNull()!!);return@runOnUiThread}
                val ok=runCatching{
                    showModel(imported.getOrThrow())
                    require(tmp.renameTo(model)){"Unable to save model"}
                }
                tmp.delete()
                if(ok.isFailure){
                    hasModel=false;viewer?.destroyModel();failure(ok.exceptionOrNull()!!)
                    if(model.isFile)load()
                }
            }
        }
    }
    override fun onResume(){super.onResume();running=true;Choreographer.getInstance().postFrameCallback(frame)}
    override fun onPause(){running=false;Choreographer.getInstance().removeFrameCallback(frame);super.onPause()}
    override fun onDestroy(){running=false;Choreographer.getInstance().removeFrameCallback(frame);io.shutdownNow();super.onDestroy()}
}
object GlbPolicy{
    const val MAX_BYTES=64*1024*1024
    fun validateHeader(bytes:ByteArray):Int{
        require(bytes.size in 20..MAX_BYTES){"GLB is empty, truncated or larger than 64 MiB"}
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(b.int==0x46546c67){"Not a GLB file. SDK ZIP files belong in the developer build, not this gallery."}
        require(b.int==2){"Only GLB version 2 is supported"}
        require(b.int==bytes.size){"GLB file is incomplete"}
        val n=b.int;require(n in 2..minOf(bytes.size-20,4*1024*1024)&&n%4==0&&b.int==0x4e4f534a){"Invalid GLB JSON chunk"}
        return n
    }
    fun validate(bytes:ByteArray){
        val n=validateHeader(bytes)
        val json=org.json.JSONObject(String(bytes,20,n,Charsets.UTF_8).trimEnd(' ','\u0000'))
        for(key in listOf("buffers","images")){
            val a=json.optJSONArray(key)?:continue
            require(a.length()<=256)
            for(i in 0 until a.length())require(!a.getJSONObject(i).has("uri")){"External resources are not supported; export a self-contained GLB"}
        }
        require((json.optJSONArray("nodes")?.length()?:0)<=2048)
    }
}
