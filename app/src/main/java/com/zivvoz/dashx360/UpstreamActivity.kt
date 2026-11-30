package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.*
import android.os.Bundle
import android.provider.Settings
import android.view.*
import android.widget.EditText
import android.widget.Toast
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.min

/** Source-backed WPF Metro layout adapter. No Windows code is executed. */
class UpstreamActivity : Activity() {
    private lateinit var scene: MetroScene
    private val artwork by lazy { File(filesDir, "upstream-art") }
    private val prefs by lazy { getSharedPreferences("upstream", MODE_PRIVATE) }
    private val pickZip = 360
    private var importing = false
    private data class Installed(val name:String,val pkg:String,val game:Boolean)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        immersive()
        val data = runCatching { assets.open("upstream/metro.json").bufferedReader().use { JSONObject(it.readText()) } }.getOrNull()
        if(data == null) {
            AlertDialog.Builder(this).setTitle("Upstream layout missing")
                .setMessage("Generate the original XAML scene with tools/import_upstream.py before building.")
                .setPositiveButton("Close"){_,_->finish()}.setCancelable(false).show()
            return
        }
        scene=MetroScene(data)
        setContentView(scene)
        if(!artwork.isDirectory) {
            AlertDialog.Builder(this).setTitle("Original DashX360 artwork")
                .setMessage("Import your own ZivvoZ/dashx360 source ZIP to use its original graphics. Without it, only the source-derived layout is shown.")
                .setPositiveButton("Import ZIP"){_,_->chooseZip()}
                .setNegativeButton("Continue without artwork",null).show()
        }
    }
    private fun immersive() {
        window.decorView.systemUiVisibility = 5894
    }
    override fun onResume(){super.onResume(); immersive()}
    private fun chooseZip(){
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
            addCategory(Intent.CATEGORY_OPENABLE); type="*/*"
        },pickZip)
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data)
        val uri=data?.data ?: return
        if(request!=pickZip || result!=RESULT_OK || importing) return
        importing=true
        Toast.makeText(this,"Importing original artwork…",Toast.LENGTH_SHORT).show()
        Thread {
            val tmp=File(filesDir,"upstream-art-staging")
            val old=File(filesDir,"upstream-art-backup")
            val ok=runCatching {
                tmp.deleteRecursively(); tmp.mkdirs()
                var total=0L; var count=0
                contentResolver.openInputStream(uri)!!.use { input ->
                    ZipInputStream(input).use { zip ->
                        while(true){
                            val entry=zip.nextEntry ?: break
                            val path=entry.name.substringAfter("Assets/","")
                            if(!entry.isDirectory && path.isNotEmpty() && !path.contains('\\') &&
                                path.split('/').none { it==".." || it=="." } &&
                                path.substringAfterLast('.').lowercase() in setOf("png","jpg","jpeg","webp","bmp","wav","ttf","otf")){
                                val out=File(tmp,path)
                                require(out.canonicalPath.startsWith(tmp.canonicalPath+File.separator))
                                require(++count <= 4000)
                                out.parentFile?.mkdirs()
                                out.outputStream().use { dest ->
                                    val buffer=ByteArray(32768); var size=0L
                                    while(true){
                                        val n=zip.read(buffer); if(n<0) break
                                        size+=n; total+=n
                                        require(size<=32L*1024*1024 && total<=300L*1024*1024)
                                        dest.write(buffer,0,n)
                                    }
                                }
                            }
                            zip.closeEntry()
                        }
                    }
                }
                require(count>0)
                old.deleteRecursively()
                if(artwork.exists()) require(artwork.renameTo(old))
                if(!tmp.renameTo(artwork)){old.renameTo(artwork); error("Cannot install artwork")}
                old.deleteRecursively()
            }.isSuccess
            tmp.deleteRecursively()
            runOnUiThread {
                importing=false
                if(!isFinishing && ::scene.isInitialized) {
                    scene.clearArtwork()
                    Toast.makeText(this,if(ok)"Original artwork imported" else "Invalid or oversized source ZIP",Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
    private fun installed():List<Installed>{
        val pm=packageManager
        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent,0).filter{it.activityInfo.packageName!=packageName}
            .map{
                val a=it.activityInfo.applicationInfo
                Installed(it.loadLabel(pm).toString(),it.activityInfo.packageName,
                    (a.flags and ApplicationInfo.FLAG_IS_GAME)!=0 ||
                    (android.os.Build.VERSION.SDK_INT>=26 && a.category==ApplicationInfo.CATEGORY_GAME) ||
                    listOf("retroarch","ppsspp","dolphin","aethersx2","nether","citra","drastic","emulator").any{key->a.packageName.contains(key,true)})
            }.distinctBy{it.pkg}.sortedBy{it.name.lowercase()}
    }
    private fun launch(pkg:String){
        val i=packageManager.getLaunchIntentForPackage(pkg)
        if(i==null){Toast.makeText(this,"App unavailable",Toast.LENGTH_SHORT).show();return}
        runCatching{startActivity(i)}.onSuccess {
            val recent=readList("recent").filter{it!=pkg}
            prefs.edit().putString("recent",JSONArray(listOf(pkg)+recent.take(39)).toString()).apply()
        }.onFailure{Toast.makeText(this,"Cannot launch app",Toast.LENGTH_SHORT).show()}
    }
    private fun readList(key:String):List<String>{
        val a=JSONArray(prefs.getString(key,"[]") ?: "[]")
        return (0 until a.length()).map{a.getString(it)}
    }
    private fun library(mode:String){
        val all=installed()
        val list=when(mode){
            "games"->all.filter{it.game}
            "pins","recent"->readList(mode).mapNotNull{p->all.find{it.pkg==p}}
            else->all
        }
        val labels=list.map{it.name}.toTypedArray()
        AlertDialog.Builder(this).setTitle(when(mode){"games"->"My Games";"pins"->"My Pins";"recent"->"Recent";else->"My Apps"})
            .setItems(labels){_,i->launch(list[i].pkg)}
            .setNeutralButton("Manage pins"){_,_->pins()}
            .setNegativeButton("Back",null).show()
    }
    private fun pins(){
        val all=installed(); val selected=readList("pins").toMutableSet()
        AlertDialog.Builder(this).setTitle("My Pins")
            .setMultiChoiceItems(all.map{it.name}.toTypedArray(),BooleanArray(all.size){all[it].pkg in selected}){_,i,b->
                if(b) selected.add(all[i].pkg) else selected.remove(all[i].pkg)
            }.setPositiveButton("Save"){_,_->prefs.edit().putString("pins",JSONArray(selected.toList()).toString()).apply()}
            .setNegativeButton("Cancel",null).show()
    }
    private fun search(){
        val edit=EditText(this)
        AlertDialog.Builder(this).setTitle("Search installed apps").setView(edit).setPositiveButton("Search"){_,_->
            val found=installed().filter{it.name.contains(edit.text.toString(),true)}
            AlertDialog.Builder(this).setTitle("Search results").setItems(found.map{it.name}.toTypedArray()){_,i->launch(found[i].pkg)}
                .setNegativeButton("Back",null).show()
        }.setNegativeButton("Cancel",null).show()
    }
    private fun profile(){
        val edit=EditText(this).apply{setText(prefs.getString("gamertag","Player One"));singleLine=true}
        AlertDialog.Builder(this).setTitle("Local profile").setView(edit).setPositiveButton("Save"){_,_->
            prefs.edit().putString("gamertag",edit.text.toString().take(32)).apply();scene.invalidate()
        }.setNegativeButton("Back",null).show()
    }
    private fun guide(){
        AlertDialog.Builder(this).setTitle("DashX360 — Android actions (temporary)")
            .setItems(arrayOf("Local profile","My Games","My Apps","My Pins","Recent","Import original artwork","Android settings","Legacy Blades prototype")){_,i->
                when(i){0->profile();1->library("games");2->library("apps");3->library("pins");4->library("recent");5->chooseZip()
                    6->startActivity(Intent(Settings.ACTION_SETTINGS));7->startActivity(Intent(this,MainActivity::class.java))}
            }.setNegativeButton("Back",null).show()
    }
    private fun action(id:String){
        when {
            id=="home.pins"->library("pins")
            id=="home.recent"->library("recent")
            id=="home.open-tray" || id=="games.mygames" || id.contains("OpenMyGames")->library("games")
            id=="apps.myapps" || id.contains("OpenMyApps")->library("apps")
            id.contains("Profile",true)->profile()
            id.contains("Search",true)->search()
            id.contains("Settings",true)->guide()
            else->Toast.makeText(this,"Original action not yet ported",Toast.LENGTH_SHORT).show()
        }
    }

    private inner class MetroScene(private val data:JSONObject):View(this@UpstreamActivity){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val headers=data.getJSONArray("headers")
        private val tabs=data.getJSONObject("tabs")
        private val cache=android.util.LruCache<String,Bitmap>(24*1024*1024)
        private val bitmaps=object:android.util.LruCache<String,Bitmap>(24*1024*1024){
            override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
        }
        private var tab=1
        private var selected=0
        private var scale=1f;private var ox=0f;private var oy=0f
        private var downX=0f
        private val layoutY=146f
        init{isFocusable=true;isFocusableInTouchMode=true;requestFocus()}
        fun clearArtwork(){bitmaps.evictAll();invalidate()}
        private fun arr(o:JSONObject,key:String):List<JSONObject>{
            val a=o.optJSONArray(key) ?: JSONArray()
            return (0 until a.length()).map{a.getJSONObject(it)}
        }
        private fun JSONObject.f(key:String,default:Float=0f)=optDouble(key,default.toDouble()).toFloat()
        private fun col(s:String,default:Int=Color.WHITE)=runCatching{Color.parseColor(s)}.getOrDefault(default)
        private fun current():JSONObject {
            val k=headers.getJSONObject(tab).getString("text")
            return tabs.getJSONObject(if(k=="video")"media" else k)
        }
        private fun tiles()=arr(current(),"tiles")
        private fun box(t:JSONObject)=RectF(t.f("x"),layoutY+t.f("y"),t.f("x")+t.f("w"),layoutY+t.f("y")+t.f("h"))
        private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int=Color.WHITE){
            paint.shader=null;paint.style=Paint.Style.FILL;paint.color=color;paint.textSize=size
            paint.typeface=Typeface.create("sans-serif-light",Typeface.NORMAL)
            c.drawText(s,x,y,paint)
        }
        private fun bitmap(path:String):Bitmap? {
            bitmaps.get(path)?.let{return it}
            val f=File(artwork,path.removePrefix("Assets/"))
            if(!f.isFile)return null
            val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeFile(f.path,options)
            if(options.outWidth<=0 || options.outHeight<=0)return null
            var sample=1
            while(options.outWidth/sample>2048 || options.outHeight/sample>2048)sample*=2
            val bmp=BitmapFactory.decodeFile(f.path,BitmapFactory.Options().apply{inSampleSize=sample}) ?: return null
            bitmaps.put(path,bmp);return bmp
        }
        private fun drawImage(c:Canvas,path:String,r:RectF,fill:Boolean,crop:JSONArray?=null){
            val bmp=bitmap(path) ?: return
            val src=Rect(0,0,bmp.width,bmp.height)
            if(crop!=null && crop.length()==4){
                val x=crop.getInt(0);val y=crop.getInt(1);val w=crop.getInt(2);val h=crop.getInt(3)
                if(x>=0 && y>=0 && x+w<=bmp.width && y+h<=bmp.height && w>0 && h>0)src.set(x,y,x+w,y+h)
            }
            val k=if(fill)maxOf(r.width()/src.width(),r.height()/src.height()) else min(r.width()/src.width(),r.height()/src.height())
            val w=src.width()*k;val h=src.height()*k
            val dst=RectF(r.centerX()-w/2,r.centerY()-h/2,r.centerX()+w/2,r.centerY()+h/2)
            c.save();c.clipRect(r);paint.shader=null;paint.color=Color.WHITE;c.drawBitmap(bmp,src,dst,paint);c.restore()
        }
        private fun m(o:JSONObject,i:Int)=o.optJSONArray("margin")?.optDouble(i,0.0)?.toFloat() ?: 0f
        private fun place(r:RectF,o:JSONObject):RectF {
            val w=o.f("w",r.width());val h=o.f("h",r.height())
            val x=when(o.optString("horizontal")){"Left"->r.left+m(o,0);"Right"->r.right-w-m(o,2);else->r.centerX()-w/2+(m(o,0)-m(o,2))/2}
            val y=when(o.optString("vertical")){"Top"->r.top+m(o,1);"Bottom"->r.bottom-h-m(o,3);else->r.centerY()-h/2+(m(o,1)-m(o,3))/2}
            return RectF(x,y,x+w,y+h)
        }
        override fun onDraw(c:Canvas){
            super.onDraw(c);c.drawColor(Color.BLACK)
            scale=min(width/1280f,height/720f);ox=(width-1280*scale)/2;oy=(height-720*scale)/2
            c.save();c.translate(ox,oy);c.scale(scale,scale);c.clipRect(0f,0f,1280f,720f)
            val stops=data.getJSONArray("background")
            paint.style=Paint.Style.FILL
            paint.shader=LinearGradient(0f,0f,0f,720f,IntArray(stops.length()){col(stops.getJSONObject(it).getString("color"))},
                FloatArray(stops.length()){stops.getJSONObject(it).f("offset")},Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,1280f,720f,paint);paint.shader=null
            for(i in 0 until headers.length()){
                val h=headers.getJSONObject(i)
                text(c,h.getString("text"),h.f("x"),143f,30f,if(i==tab) Color.WHITE else 0x88FFFFFF.toInt())
            }
            text(c,prefs.getString("gamertag","Player One") ?: "Player One",935f,70f,22f)
            for(a in arr(current(),"art")){
                if(a.has("path"))drawImage(c,a.getString("path"),RectF(a.f("x"),layoutY+a.f("y"),a.f("x")+a.f("w"),layoutY+a.f("y")+a.f("h")),false)
                else text(c,a.optString("text"),a.f("x"),layoutY+a.f("y")+a.f("size"),a.f("size"))
            }
            val list=tiles()
            val order=list.indices.filter{it!=selected}+list.indices.filter{it==selected}
            for(i in order){
                val t=list[i];val r=box(t)
                c.save()
                if(i==selected){c.scale(1.045f,1.045f,r.centerX(),r.centerY());paint.color=0x66000000;c.drawRect(r.left+5,r.top+7,r.right+5,r.bottom+7,paint)}
                c.clipRect(r);paint.color=col(t.optString("bg"),0xFF028D02.toInt());c.drawRect(r,paint)
                for(img in arr(t,"images"))drawImage(c,img.getString("path"),place(r,img),img.optString("stretch")=="UniformToFill",img.optJSONArray("crop"))
                for(label in arr(t,"labels")){
                    val s=label.getString("text");val sz=label.f("size",18f)
                    paint.textSize=sz;paint.typeface=Typeface.create("sans-serif-light",Typeface.NORMAL)
                    val available=(r.width()-m(label,0)-m(label,2)-4).coerceAtLeast(1f)
                    var clipped=s
                    while(clipped.length>1 && paint.measureText(clipped)>available)clipped=clipped.dropLast(1)
                    if(clipped!=s && clipped.length>1)clipped=clipped.dropLast(1)+"…"
                    val lx=when(label.optString("horizontal")){"Center"->r.centerX()-paint.measureText(clipped)/2;"Right"->r.right-paint.measureText(clipped)-m(label,2);else->r.left+m(label,0)}
                    val ly=when(label.optString("vertical")){"Top"->r.top+sz+m(label,1);"Center"->r.centerY()+sz/3;else->r.bottom-m(label,3)-3}
                    if(arr(t,"images").any{it.optString("stretch")=="UniformToFill"} && label.optString("vertical")=="Bottom"){
                        paint.color=0xA8000000.toInt();c.drawRect(r.left,ly-sz,r.right,r.bottom,paint)
                    }
                    text(c,clipped,lx,ly,sz,col(label.optString("color")))
                }
                if(i==selected){paint.color=Color.WHITE;paint.strokeWidth=2f;paint.style=Paint.Style.STROKE;c.drawRect(r,paint);paint.style=Paint.Style.FILL}
                c.restore()
            }
            if(tab==0){paint.color=0x99000000.toInt();c.drawRect(377f,280f,962f,372f,paint);text(c,"Search installed apps",405f,335f,30f)}
            text(c,"A  Select     B  Back     Y  Guide",224f,674f,21f)
            c.restore()
        }
        private fun switchTab(d:Int){tab=(tab+d).coerceIn(0,headers.length()-1);selected=0;invalidate()}
        private fun move(dx:Int,dy:Int){
            val all=tiles();val from=all.getOrNull(selected)?.let{box(it)} ?: return
            val next=all.indices.filter{it!=selected}.mapNotNull{
                val r=box(all[it]);val x=r.centerX()-from.centerX();val y=r.centerY()-from.centerY()
                if(dx*x+dy*y<=0) null else it to (abs(dx*x+dy*y)+2*abs(dy*x+dx*y))
            }.minByOrNull{it.second}
            if(next!=null){selected=next.first;invalidate()}else if(dx!=0)switchTab(dx)
        }
        override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean{
            when(keyCode){
                KeyEvent.KEYCODE_BUTTON_L1->switchTab(-1)
                KeyEvent.KEYCODE_BUTTON_R1->switchTab(1)
                KeyEvent.KEYCODE_DPAD_LEFT->move(-1,0)
                KeyEvent.KEYCODE_DPAD_RIGHT->move(1,0)
                KeyEvent.KEYCODE_DPAD_UP->move(0,-1)
                KeyEvent.KEYCODE_DPAD_DOWN->move(0,1)
                KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->if(tab==0)search() else tiles().getOrNull(selected)?.let{action(it.getString("command"))}
                KeyEvent.KEYCODE_BUTTON_Y,KeyEvent.KEYCODE_BUTTON_MODE->guide()
                KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_ESCAPE,KeyEvent.KEYCODE_BACK->{tab=1;selected=0;invalidate()}
                else->return super.onKeyDown(keyCode,event)
            }
            return true
        }
        override fun onTouchEvent(e:MotionEvent):Boolean{
            val x=(e.x-ox)/scale;val y=(e.y-oy)/scale
            if(e.action==MotionEvent.ACTION_DOWN){downX=x;return true}
            if(e.action==MotionEvent.ACTION_UP){
                if(abs(x-downX)>120){switchTab(if(x<downX)1 else -1);return true}
                if(y in 108f..155f){
                    for(i in 0 until headers.length()){
                        val h=headers.getJSONObject(i);if(x>=h.f("x")-8 && x<=h.f("x")+h.f("w")+8){tab=i;selected=0;invalidate();return true}
                    }
                }
                if(y>640){guide();return true}
                if(y<95 && x>900){profile();return true}
                if(tab==0){search();return true}
                for((i,t) in tiles().withIndex()){if(box(t).contains(x,y)){selected=i;invalidate();action(t.getString("command"));return true}}
                performClick();return true
            }
            return true
        }
        override fun performClick():Boolean{super.performClick();return true}
    }
}
