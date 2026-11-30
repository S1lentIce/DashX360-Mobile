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
import android.widget.VideoView
import android.widget.FrameLayout
import android.media.MediaPlayer
import android.os.SystemClock
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import java.io.InputStream
import java.net.URL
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
    private var bootVideo:VideoView?=null
    private var sound:MediaPlayer?=null
    private var pendingCover:String?=null
    private val coverRequest=361
    private val upstreamZip="https://codeload.github.com/ZivvoZ/dashx360/zip/7d92705cf2131e6159120cfa5ae10736ddfabf68"
    private fun playSound(name:String){
        val f=File(artwork,"Audio/Sounds/"+name)
        if(!f.isFile)return
        runCatching {
            sound?.release();sound=MediaPlayer().apply{
                setDataSource(f.path);setOnCompletionListener{it.release();if(sound===it)sound=null};prepare();start()
            }
        }
    }
    private fun boot(){
        val videoFile=File(artwork,"Boot/Boot Screen.mp4")
        if(!videoFile.isFile){scene.startLoading();return}
        val root=FrameLayout(this)
        (scene.parent as? android.view.ViewGroup)?.removeView(scene)
        root.addView(scene,FrameLayout.LayoutParams(-1,-1))
        val video=VideoView(this)
        root.addView(video,FrameLayout.LayoutParams(-1,-1,Gravity.CENTER))
        root.setBackgroundColor(Color.WHITE)
        setContentView(root)
        bootVideo=video
        var ended=false
        fun end(){
            if(ended)return
            ended=true;video.stopPlayback();root.removeView(video);bootVideo=null
            scene.requestFocus();scene.startLoading()
        }
        video.setVideoPath(videoFile.path)
        video.setOnCompletionListener{end()}
        video.setOnErrorListener{_,_,_->end();true}
        video.setOnPreparedListener{it.start()}
        video.setOnTouchListener{_,e->if(e.action==MotionEvent.ACTION_UP)end();true}
        video.postDelayed({if(!ended && !video.isPlaying)end()},5000)
        video.postDelayed({if(!ended)end()},30000)
    }
    override fun dispatchKeyEvent(event:KeyEvent):Boolean{
        if(bootVideo!=null && event.action==KeyEvent.ACTION_DOWN){
            val v=bootVideo!!;v.stopPlayback();(v.parent as? android.view.ViewGroup)?.removeView(v)
            bootVideo=null;scene.requestFocus();scene.startLoading();return true
        }
        return super.dispatchKeyEvent(event)
    }
    private fun artworkDialog(){
        AlertDialog.Builder(this).setTitle("Original DashX360 assets")
            .setMessage("Download the pinned upstream source ZIP directly from GitHub for private local use (artwork, sounds and boot video), or import your own ZIP. Wi-Fi recommended.")
            .setPositiveButton("Download original"){_,_->downloadArtwork()}
            .setNeutralButton("Import ZIP"){_,_->chooseZip()}
            .setNegativeButton("Later",null).show()
    }
    private fun downloadArtwork(){
        importArtwork {
            val conn=URL(upstreamZip).openConnection()
            conn.connectTimeout=20000;conn.readTimeout=30000
            conn.getInputStream()
        }
    }
    private fun coverFor(pkg:String):File=File(filesDir,"covers/"+pkg+".img")
    private fun chooseCover(pkg:String){
        pendingCover=pkg
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE)},coverRequest)
    }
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
        boot()
        if(!File(artwork,"Boot/Boot Screen.mp4").isFile) scene.postDelayed({if(!isFinishing)artworkDialog()},1900)
    }
    override fun onDestroy(){bootVideo?.stopPlayback();sound?.release();sound=null;super.onDestroy()}
    override fun onBackPressed(){if(::scene.isInitialized)scene.onKeyDown(KeyEvent.KEYCODE_BACK,KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK)) else super.onBackPressed()}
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
        if(result!=RESULT_OK)return
        if(request==coverRequest){
            val pkg=pendingCover ?: return;pendingCover=null
            val ok=runCatching{
                val out=coverFor(pkg);out.parentFile?.mkdirs()
                val tmp=File(out.parentFile,out.name+".tmp")
                try {
                    contentResolver.openInputStream(uri)!!.use{input->tmp.outputStream().use{dest->
                        val b=ByteArray(32768);var total=0L
                        while(true){val n=input.read(b);if(n<0)break;total+=n;require(total<=16L*1024*1024);dest.write(b,0,n)}
                    }}
                    val o=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(tmp.path,o)
                    require(o.outWidth>0 && o.outHeight>0);require(tmp.renameTo(out))
                } finally {tmp.delete()}
            }.isSuccess
            scene.clearArtwork();if(!ok)Toast.makeText(this,"Invalid cover",Toast.LENGTH_SHORT).show()
            return
        }
        if(request!=pickZip)return
        importArtwork { contentResolver.openInputStream(uri) ?: error("Cannot open ZIP") }
    }
    private fun importArtwork(open:()->InputStream){
        if(importing)return
        importing=true
        Toast.makeText(this,"Importing original artwork…",Toast.LENGTH_SHORT).show()
        Thread {
            val tmp=File(filesDir,"upstream-art-staging")
            val old=File(filesDir,"upstream-art-backup")
            val ok=runCatching {
                tmp.deleteRecursively(); tmp.mkdirs()
                var total=0L; var count=0
                open().use { input ->
                    ZipInputStream(input).use { zip ->
                        while(true){
                            val entry=zip.nextEntry ?: break
                            val path=entry.name.substringAfter("Assets/","")
                            if(!entry.isDirectory && path.isNotEmpty() && !path.contains('\\') &&
                                path.split('/').none { it==".." || it=="." } &&
                                path.substringAfterLast('.').lowercase() in setOf("png","jpg","jpeg","webp","bmp","wav","mp3","mp4","ttf","otf")){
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
                require(File(tmp,"Boot/Boot Screen.mp4").isFile && File(tmp,"Misc/disc-tray.png").isFile && count>20)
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
                    Toast.makeText(this,if(ok)"Original icons, sounds and boot installed" else "Import failed. Check connection or ZIP.",Toast.LENGTH_LONG).show()
                    if(ok)boot()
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
        scene.openLibrary(mode,list)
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
        val edit=EditText(this).apply{setText(prefs.getString("gamertag","Player One"));setSingleLine(true)}
        AlertDialog.Builder(this).setTitle("Local profile").setView(edit).setPositiveButton("Save"){_,_->
            prefs.edit().putString("gamertag",edit.text.toString().take(32)).apply();scene.invalidate()
        }.setNegativeButton("Back",null).show()
    }
    private fun guide(){
        AlertDialog.Builder(this).setTitle("DashX360 — Android actions (temporary)")
            .setItems(arrayOf("Local profile","My Games","My Apps","My Pins","Recent","Import original artwork","Android settings","Legacy Blades prototype")){_,i->
                when(i){0->profile();1->library("games");2->library("apps");3->library("pins");4->library("recent");5->artworkDialog()
                    6->startActivity(Intent(Settings.ACTION_SETTINGS));7->startActivity(Intent(this,MainActivity::class.java))}
            }.setNegativeButton("Back",null).show()
    }
    private fun action(id:String){
        playSound("10. Select A.mp3")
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
        private val bitmaps=object:android.util.LruCache<String,Bitmap>(24*1024*1024){
            override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
        }
        private var tab=1
        private var selected=0
        private var scale=1f;private var ox=0f;private var oy=0f
        private var downX=0f
        private var downY=0f
        private var libMode:String?=null
        private var libItems:List<Installed> = emptyList()
        private var libSelected=0
        private var libScroll=0f
        private var libStartScroll=0f
        private var slide=0f
        private var focusScale=1.07f
        private var animation:ValueAnimator?=null
        private var focusAnimation:ValueAnimator?=null
        private var loadingAt=0L
        private val iconCache=android.util.LruCache<String,Bitmap>(64)
        private fun ease(t:Float)=1f-(1f-t)*(1f-t)*(1f-t)
        fun startLoading(){loadingAt=SystemClock.uptimeMillis();invalidate();postDelayed({playSound("startup-after-loading.wav")},1310)}
        private fun animateSlide(from:Float){animation?.cancel();animation=ValueAnimator.ofFloat(from,0f).apply{duration=260;interpolator=DecelerateInterpolator();addUpdateListener{slide=it.animatedValue as Float;invalidate()};start()}}
        private fun animateFocus(){focusAnimation?.cancel();focusAnimation=ValueAnimator.ofFloat(1f,1.07f).apply{duration=160;interpolator=DecelerateInterpolator();addUpdateListener{focusScale=it.animatedValue as Float;invalidate()};start()}}
        fun openLibrary(mode:String,items:List<Installed>){libMode=mode;libItems=items;libSelected=0;libScroll=0f;animateSlide(180f);animateFocus()}
        private fun closeLibrary(){libMode=null;animateSlide(-120f);playSound("14. Back.mp3")}
        private fun selectLibrary(i:Int){if(libItems.isEmpty())return;libSelected=i.coerceIn(0,libItems.lastIndex);libScroll=(libSelected*196f-392f).coerceAtLeast(0f).coerceAtMost(maxOf(0f,libItems.size*196f-1120f));animateFocus();playSound("tile-hover.wav")}
        private fun libraryRect(i:Int)=RectF(75f+i*196f-libScroll,196f,263f+i*196f-libScroll,523f)
        private fun appIcon(pkg:String):Bitmap?{iconCache.get(pkg)?.let{return it};return runCatching{val d=packageManager.getApplicationIcon(pkg);val b=Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888);d.setBounds(0,0,192,192);d.draw(Canvas(b));iconCache.put(pkg,b);b}.getOrNull()}
        private fun cover(pkg:String):Bitmap?{val key="cover:"+pkg;bitmaps.get(key)?.let{return it};val f=coverFor(pkg);if(!f.isFile)return null;val o=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(f.path,o);var n=1;while(o.outWidth/n>1024||o.outHeight/n>1024)n*=2;return BitmapFactory.decodeFile(f.path,BitmapFactory.Options().apply{inSampleSize=n})?.also{bitmaps.put(key,it)}}
        private fun drawLibrary(c:Canvas){
            val mode=libMode ?: return
            text(c,"⌄ show me",80f,68f,18f);text(c,when(mode){"games"->"all games";"pins"->"my pins";"recent"->"recent";else->"all apps"},80f,96f,21f)
            text(c,"⌄ sort",286f,68f,18f);text(c,"titles",286f,96f,21f)
            val title=when(mode){"games"->"My Games";"pins"->"My Pins";"recent"->"Recent";else->"My Apps"}
            paint.textSize=30f;text(c,title,1202f-paint.measureText(title),96f,30f)
            text(c,"${libItems.size} items",1065f,122f,18f)
            libItems.getOrNull(libSelected)?.let{text(c,it.name.take(25),950f,150f,17f)}
            c.save();c.clipRect(60f,160f,1280f,570f);c.translate(slide,0f)
            val visible=libItems.indices.filter{libraryRect(it).right>=55 && libraryRect(it).left<=1280}
            for(i in visible.filter{it!=libSelected}+visible.filter{it==libSelected}){
                val item=libItems[i];val r=libraryRect(i);c.save();if(i==libSelected)c.scale(focusScale,focusScale,r.centerX(),r.centerY())
                paint.color=0x55000000;c.drawRect(r.left+5,r.top+8,r.right+5,r.bottom+8,paint);paint.color=0xFFF4F4F4.toInt();c.drawRect(r,paint)
                val art=cover(item.pkg);val dst=RectF(r.left+6,r.top+5,r.right-6,r.top+243)
                if(art!=null){val k=maxOf(dst.width()/art.width,dst.height()/art.height);val w=art.width*k;val h=art.height*k;c.save();c.clipRect(dst);paint.color=Color.WHITE;c.drawBitmap(art,null,RectF(dst.centerX()-w/2,dst.centerY()-h/2,dst.centerX()+w/2,dst.centerY()+h/2),paint);c.restore()}
                else{paint.color=0xFF3C4143.toInt();c.drawRect(dst,paint);appIcon(item.pkg)?.let{paint.color=Color.WHITE;c.drawBitmap(it,null,RectF(dst.centerX()-60,dst.centerY()-60,dst.centerX()+60,dst.centerY()+60),paint)}}
                val words=item.name.chunked(20);text(c,words.firstOrNull()?:"",r.left+14,r.top+275,17f,0xFF555555.toInt());if(words.size>1)text(c,words[1],r.left+14,r.top+295,17f,0xFF555555.toInt())
                text(c,if(item.game)"Android game" else "Android app",r.left+14,r.bottom-10,14f,0xFF777777.toInt());c.restore()
            }
            c.restore()
            if(libItems.isEmpty())text(c,"No installed items found",80f,360f,28f)
            footer(c,listOf(Triple("A","Launch",0xFF6CB344.toInt()),Triple("B","Back",0xFFD73A3A.toInt()),Triple("X","Change cover",0xFF277DB8.toInt()),Triple("Y","Filters / pins",0xFFE0C33C.toInt())),75f,677f)
        }
        private fun footer(c:Canvas,items:List<Triple<String,String,Int>>,left:Float,y:Float){var x=left;for((key,label,color) in items){paint.color=color;c.drawCircle(x+9,y-6,9f,paint);text(c,key,x+5,y-2,12f);text(c,label,x+24,y,15f);x+=32+paint.measureText(label)+22}}
        private fun filterLibrary(){AlertDialog.Builder(this@UpstreamActivity).setTitle("show me").setItems(arrayOf("All games","All apps","My Pins","Recent","Manage pins")){_,i->when(i){0->library("games");1->library("apps");2->library("pins");3->library("recent");4->pins()}}.setNegativeButton("Back",null).show()}
        private fun fallback(c:Canvas,r:RectF,label:String){paint.color=Color.WHITE;paint.strokeWidth=4f;paint.style=Paint.Style.STROKE;val x=r.centerX();val y=r.centerY()-12;when{label.contains("recent",true)->{c.drawCircle(x,y,18f,paint);c.drawLine(x,y,x,y-11,paint);c.drawLine(x,y,x+9,y,paint)};label.contains("pins",true)->{c.drawRect(x-12,y-20,x+12,y+3,paint);c.drawLine(x,y+3,x,y+20,paint)};else->{c.drawRoundRect(x-22,y-13,x+22,y+13,5f,5f,paint);c.drawLine(x-12,y-6,x-12,y+6,paint);c.drawLine(x-18,y,x-6,y,paint);c.drawCircle(x+12,y,3f,paint)}};paint.style=Paint.Style.FILL}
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
                val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                BitmapFactory.decodeFile(File(artwork,path.removePrefix("Assets/")).path,bounds)
                val sx=bmp.width.toFloat()/bounds.outWidth.coerceAtLeast(1);val sy=bmp.height.toFloat()/bounds.outHeight.coerceAtLeast(1)
                val x=(crop.getInt(0)*sx).toInt();val y=(crop.getInt(1)*sy).toInt();val w=(crop.getInt(2)*sx).toInt();val h=(crop.getInt(3)*sy).toInt()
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
            if(loadingAt!=0L){
                val elapsed=SystemClock.uptimeMillis()-loadingAt
                if(elapsed<1310){
                    paint.shader=LinearGradient(0f,0f,0f,720f,intArrayOf(0xFF384141.toInt(),0xFF65706E.toInt(),0xFF9A9F9C.toInt()),floatArrayOf(0f,.44f,1f),Shader.TileMode.CLAMP);c.drawRect(0f,0f,1280f,720f,paint);paint.shader=null
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=3.7f;paint.strokeCap=Paint.Cap.ROUND;paint.color=0xF4FFFFFF.toInt()
                    c.drawArc(615f,335f,665f,385f,elapsed%850/850f*360f,220f,false,paint);paint.style=Paint.Style.FILL;c.restore();postInvalidateOnAnimation();return
                }
                if(elapsed<1830){val t=ease((elapsed-1310)/520f);val k=.965f+.035f*t;c.translate(0f,18f*(1-t));c.scale(k,k,640f,360f);postInvalidateOnAnimation()}else loadingAt=0
            }
            if(libMode!=null){drawLibrary(c);c.restore();return}
            for(i in 0 until headers.length()){
                val h=headers.getJSONObject(i)
                text(c,h.getString("text"),h.f("x"),143f,30f,if(i==tab) Color.WHITE else 0x88FFFFFF.toInt())
            }
            text(c,prefs.getString("gamertag","Player One") ?: "Player One",935f,70f,22f)
            for(a in arr(current(),"art")){
                if(a.has("path"))drawImage(c,a.getString("path"),RectF(a.f("x"),layoutY+a.f("y"),a.f("x")+a.f("w"),layoutY+a.f("y")+a.f("h")),false)
                else text(c,a.optString("text"),a.f("x"),layoutY+a.f("y")+a.f("size"),a.f("size"))
            }
            c.save();c.translate(slide,0f)
            val list=tiles()
            val order=list.indices.filter{it!=selected}+list.indices.filter{it==selected}
            for(i in order){
                val t=list[i];val r=box(t)
                c.save()
                if(i==selected){c.scale(focusScale,focusScale,r.centerX(),r.centerY());paint.color=0x66000000;c.drawRect(r.left+5,r.top+7,r.right+5,r.bottom+7,paint)}
                c.clipRect(r);paint.color=col(t.optString("bg"),0xFF028D02.toInt());c.drawRect(r,paint)
                val imgs=arr(t,"images")
                for(img in imgs)drawImage(c,img.getString("path"),place(r,img),img.optString("stretch")=="UniformToFill",img.optJSONArray("crop"))
                if(imgs.none{bitmap(it.getString("path"))!=null})fallback(c,r,arr(t,"labels").firstOrNull()?.optString("text")?:"")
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
            c.restore()
            footer(c,listOf(Triple("A","Select",0xFF6CB344.toInt()),Triple("B","Back",0xFFD73A3A.toInt()),Triple("Y","Guide",0xFFE0C33C.toInt())),224f,674f)
            c.restore()
        }
        private fun switchTab(d:Int){val next=(tab+d).coerceIn(0,headers.length()-1);if(next==tab)return;tab=next;selected=0;animateSlide(95f*d);animateFocus();playSound(if(d<0)"08. Page Left.mp3" else "09. Page Right.mp3")}
        private fun move(dx:Int,dy:Int){
            val all=tiles();val from=all.getOrNull(selected)?.let{box(it)} ?: return
            val next=all.indices.filter{it!=selected}.mapNotNull{
                val r=box(all[it]);val x=r.centerX()-from.centerX();val y=r.centerY()-from.centerY()
                if(dx*x+dy*y<=0) null else it to (abs(dx*x+dy*y)+2*abs(dy*x+dx*y))
            }.minByOrNull{it.second}
            if(next!=null){selected=next.first;animateFocus();playSound("tile-hover.wav")}else if(dx!=0)switchTab(dx)
        }
        override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean{
            if(libMode!=null){
                when(keyCode){
                    KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_BUTTON_L1->selectLibrary(libSelected-1)
                    KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_BUTTON_R1->selectLibrary(libSelected+1)
                    KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->libItems.getOrNull(libSelected)?.let{launch(it.pkg)}
                    KeyEvent.KEYCODE_BUTTON_X->libItems.getOrNull(libSelected)?.let{chooseCover(it.pkg)}
                    KeyEvent.KEYCODE_BUTTON_Y->filterLibrary()
                    KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BACK,KeyEvent.KEYCODE_ESCAPE->closeLibrary()
                    else->return super.onKeyDown(keyCode,event)
                };return true
            }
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
            if(e.action==MotionEvent.ACTION_DOWN){downX=x;downY=y;libStartScroll=libScroll;return true}
            if(libMode!=null){
                if(e.action==MotionEvent.ACTION_MOVE){libScroll=(libStartScroll+downX-x).coerceIn(0f,maxOf(0f,libItems.size*196f-1120f));invalidate();return true}
                if(e.action==MotionEvent.ACTION_UP){
                    if(abs(x-downX)>20)return true
                    if(y<135){filterLibrary();return true}
                    if(y>630){when{ x<170->libItems.getOrNull(libSelected)?.let{launch(it.pkg)};x<265->closeLibrary();x<430->libItems.getOrNull(libSelected)?.let{chooseCover(it.pkg)};else->filterLibrary()};return true}
                    for(i in libItems.indices){if(libraryRect(i).contains(x,y)){if(i==libSelected)launch(libItems[i].pkg)else{libSelected=i;animateFocus()};return true}}
                };return true
            }
            if(e.action==MotionEvent.ACTION_UP){
                if(abs(x-downX)>120){switchTab(if(x<downX)1 else -1);return true}
                if(y in 108f..155f){
                    for(i in 0 until headers.length()){
                        val h=headers.getJSONObject(i);if(x>=h.f("x")-8 && x<=h.f("x")+h.f("w")+8){switchTab(i-tab);return true}
                    }
                }
                if(y>640){guide();return true}
                if(y<95 && x>900){profile();return true}
                if(tab==0){search();return true}
                for((i,t) in tiles().withIndex()){if(box(t).contains(x,y)){selected=i;animateFocus();action(t.getString("command"));return true}}
                performClick();return true
            }
            return true
        }
        override fun performClick():Boolean{super.performClick();return true}
    }
}
