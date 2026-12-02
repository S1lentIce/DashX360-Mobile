package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.Context
import android.os.Bundle
import android.net.Uri
import android.widget.FrameLayout
import android.widget.Toast
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONObject
import org.json.JSONArray

/** Local, opt-in migration. No credentials, application binaries, licensed SDK or asset caches. */
object BackupPolicy {
    const val MAX_ENTRIES=25000
    const val MAX_META=8*1024*1024
    const val MAX_TOTAL=64L*1024*1024*1024
    val stores=setOf("upstream","virtual_discs","emu_settings","local_achievements_v1","recomp_market")
    private val upstreamStrings=setOf("gamertag","motto","name","location","description","pins","recent","played","localFriends","game_sort")
    private val upstreamBools=setOf("full","sounds")
    private val emuBools=setOf("touch","fps","async","vsync","shaders","quietLogging","dynamicPipeline","avoidGeometry","dedicatedAudio")
    private val emuInts=setOf("scale","limit","display","pipelineThreads","audioFrames","splitDraws","smartUndo","opacity")
    fun discId(name:String)=name.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.(iso|xex|zar)",RegexOption.IGNORE_CASE))
    fun typeFor(store:String,key:String):String?=when(store){
        "upstream"->when(key){in upstreamStrings->"s";in upstreamBools->"b";"theme"->"i";"manual_game_packages_v1"->"set";else->null}
        "virtual_discs"->if(key in setOf("items","inserted"))"s" else null
        "emu_settings"->if(discId(key.substringBeforeLast('.')))when(key.substringAfterLast('.')){in emuBools->"b";in emuInts->"i";"preset"->"s";else->null}else null
        "local_achievements_v1"->if(key.matches(Regex("[A-Za-z0-9_]{1,80}")))"l" else null
        "recomp_market"->if(key.matches(Regex("[A-Za-z0-9_.-]{1,100}/[A-Za-z0-9_.-]{1,100}")))"s" else null
        else->null
    }
    fun allowedKey(store:String,key:String)=typeFor(store,key)!=null
    fun allowedPath(path:String):Boolean{
        if(path.length>768||path.startsWith("/")||path.contains('\\')||path.contains(':')||path.any{it.code<32})return false
        val parts=path.split("/")
        if(parts.any{it.isEmpty()||it=="."||it==".."})return false
        if(parts[0]=="local"){
            if(parts.size==2)return parts[1] in setOf("profile-picture.img","sona-avatar.manifest","avatar-model.glb")
            return parts.size>=3&&parts[1] in setOf("covers","disc-covers","performance")
        }
        if(parts[0]!="external"||parts.size<3)return false
        if(parts[1]=="virtual-discs")return parts.size==3&&discId(parts[2])
        // Xenia content tree is the save/content store. Never migrate absolute-path config, logs or shader caches.
        return parts[1]=="compose"&&parts.size>=4&&parts[2]=="content"
    }
}
class BackupActivity:Activity(){
    private lateinit var root:FrameLayout
    private val io=Executors.newSingleThreadExecutor()
    private val cancelled=AtomicBoolean(false)
    private var busy=false
    private var includeDiscs=false
    private var generation=0
    private val store by lazy{MigrationStore(this)}
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;includeDiscs=state?.getBoolean("discs")?:false;root=FrameLayout(this);setContentView(root);menu()}
    override fun onSaveInstanceState(out:Bundle){out.putBoolean("discs",includeDiscs);super.onSaveInstanceState(out)}
    private fun page(title:String,rows:List<Pair<String,String>>,select:(Int)->Unit){
        root.removeAllViews()
        val v=MarketView(this,title,"Storage & migration",rows.map{MarketView.Card(it.second,it.first)},"list",{null},select,{onBackPressed()})
        root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun menu(){
        page("Backup & restore",listOf("insert" to "Export backup to a ZIP file","disc" to ("Include imported disc images: "+if(includeDiscs)"Yes (large)" else "No"),
            "play" to "Restore a DashX360 backup","info" to "What is included?","back" to "Back")){i->when(i){
            0->AlertDialog.Builder(this).setTitle("Export private backup?").setMessage("Close all games first. The archive contains your local profile and saves. Keep it private and choose storage outside DashX360. Verify it before uninstalling.").setPositiveButton("Choose location"){_,_->startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{type="application/zip";addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_TITLE,"DashX360-backup-"+System.currentTimeMillis()+".zip")},501)}.setNegativeButton("Cancel",null).show()
            1->{includeDiscs=!includeDiscs;menu()}
            2->AlertDialog.Builder(this).setTitle("Restore backup?").setMessage("Close all games. Settings from the backup replace matching settings; different existing save files will never be overwritten. Ideally restore on a fresh install.").setPositiveButton("Choose ZIP"){_,_->startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},502)}.setNegativeButton("Cancel",null).show()
            3->page("Backup contents",listOf("info" to "Local profile, achievements, pins, selected Android apps, covers","info" to "Disc library metadata and per-game settings","info" to "Xenia compose/content files, when present","info" to "Local GLB / 360sona appearance only","info" to "Optional imported disc images; external apps and their saves are excluded","info" to "No credentials, licensed SDK, original artwork, shader caches or APKs","back" to "Back")){menu()}
            4->finish()
        }}
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data)
        val uri=data?.data?:return;if(result!=RESULT_OK||busy||request !in listOf(501,502))return
        val exporting=request==501;val discs=includeDiscs;busy=true;cancelled.set(false);val g=++generation
        page(if(exporting)"Exporting" else "Checking backup",listOf("info" to "Please keep this screen open. Large backups take time.","back" to "Cancel")){if(it==1)cancelled.set(true)}
        io.execute{
            val resultText=runCatching{
                if(exporting){
                    contentResolver.openOutputStream(uri,"wt")!!.use{store.export(it,discs,cancelled)}
                    // Reopen and validate the completed archive from the selected provider.
                    val count=contentResolver.openInputStream(uri)!!.use{store.verify(it,cancelled)}
                    "Backup verified: "+count+" files. Keep this ZIP safe. Missing disc images must be reimported."
                }else{
                    val count=contentResolver.openInputStream(uri)!!.use{store.restore(it,cancelled)}
                    "Restored "+count+" files and selected settings. Reopen DashX360 to refresh your library."
                }
            }
            runOnUiThread{if(!isDestroyed&&!isFinishing&&g==generation){busy=false
                val message=resultText.getOrElse{(if(cancelled.get())"Cancelled. " else "Backup operation failed. ")+(it.message?.take(180)?: "Check storage and ZIP file.")}
                page(if(resultText.isSuccess)"Complete" else "Not completed",listOf("info" to message,"back" to "Back")){menu()}
            }}
        }
    }
    override fun onBackPressed(){MetroAudio.back(this);if(busy)cancelled.set(true)else finish()}
    override fun onDestroy(){cancelled.set(true);generation++;io.shutdownNow();super.onDestroy()}
}
private class MigrationStore(private val c:Context){
    private data class Record(val path:String,val size:Long,val sha:String)
    private val local=c.filesDir
    private fun external():File=c.getExternalFilesDir(null)?:error("External app storage unavailable")
    private fun target(path:String):File{
        require(BackupPolicy.allowedPath(path)){"Unexpected backup path"}
        val root=if(path.startsWith("local/"))local else external()
        val f=File(root,path.substringAfter('/')).canonicalFile
        require(f.path.startsWith(root.canonicalPath+File.separator)){"Invalid destination"}
        return f
    }
    private fun check(cancel:AtomicBoolean){if(cancel.get()||Thread.currentThread().isInterrupted)error("Cancelled")}
    private fun hex(b:ByteArray)=b.joinToString(""){"%02x".format(it)}
    private fun copy(input:InputStream,out:OutputStream?,cap:Long,cancel:AtomicBoolean):Pair<Long,String>{
        val md=MessageDigest.getInstance("SHA-256");val buf=ByteArray(65536);var size=0L
        while(true){check(cancel);val n=input.read(buf);if(n<0)break;size+=n;require(size<=cap){"File exceeds backup limit"};md.update(buf,0,n);out?.write(buf,0,n)}
        return size to hex(md.digest())
    }
    private fun fileHash(f:File,cancel:AtomicBoolean)=f.inputStream().use{copy(it,null,BackupPolicy.MAX_TOTAL,cancel)}
    private fun preferences():JSONObject{
        val all=JSONObject()
        for(name in BackupPolicy.stores){
            val group=JSONObject()
            for((key,value) in c.getSharedPreferences(name,0).all){
                if(!BackupPolicy.allowedKey(name,key)||value==null)continue
                val typed=JSONObject()
                when(value){
                    is String->typed.put("type","s").put("value",value)
                    is Boolean->typed.put("type","b").put("value",value)
                    is Int->typed.put("type","i").put("value",value)
                    is Long->typed.put("type","l").put("value",value.toString())
                    is Float->typed.put("type","f").put("value",value.toDouble())
                    is Set<*>->{require(value.all{it is String});typed.put("type","set").put("value",JSONArray(value.toList()))}
                    else->continue
                }
                if(typed.optString("type")==BackupPolicy.typeFor(name,key))group.put(key,typed)
            }
            all.put(name,group)
        }
        return all
    }
    private fun files(discs:Boolean):List<Pair<String,File>>{
        val result=mutableListOf<Pair<String,File>>()
        fun add(path:String,f:File){
            if(f.isFile&&BackupPolicy.allowedPath(path)&&target(path)==f.canonicalFile){result.add(path to f);require(result.size<=BackupPolicy.MAX_ENTRIES)}
        }
        fun tree(prefix:String,dir:File){
            if(!dir.isDirectory)return
            dir.walkTopDown().maxDepth(18).onEnter{it.absoluteFile==it.canonicalFile}.forEach{f->if(f.isFile)add(prefix+"/"+f.relativeTo(dir).invariantSeparatorsPath,f)}
        }
        for(name in listOf("profile-picture.img","sona-avatar.manifest","avatar-model.glb"))add("local/"+name,File(local,name))
        for(name in listOf("covers","disc-covers","performance"))tree("local/"+name,File(local,name))
        tree("external/compose/content",File(external(),"compose/content"))
        if(discs)tree("external/virtual-discs",File(external(),"virtual-discs"))
        return result.sortedBy{it.first}
    }
    fun export(out:OutputStream,discs:Boolean,cancel:AtomicBoolean){
        val list=files(discs);require(list.sumOf{it.second.length()}<=BackupPolicy.MAX_TOTAL){"Backup exceeds 64 GiB"}
        val prefs=preferences()
        ZipOutputStream(out).use{zip->
            val entries=JSONArray()
            // Stream large disc images; the manifest comes last and lists each digest.
            zip.setLevel(1)
            var total=0L
            for((path,file) in list){
                check(cancel);val expected=file.length()
                zip.putNextEntry(ZipEntry(path))
                val (size,sha)=file.inputStream().use{copy(it,zip,minOf(expected,BackupPolicy.MAX_TOTAL-total),cancel)}
                zip.closeEntry();require(size==expected&&file.length()==expected){"File changed during backup; close games and retry"}
                total+=size
                entries.put(JSONObject().put("path",path).put("size",size).put("sha256",sha))
            }
            val manifest=JSONObject().put("format","dashx360-backup").put("schema",1).put("includesDiscs",discs).put("preferences",prefs).put("files",entries)
            val data=manifest.toString().toByteArray(Charsets.UTF_8);require(data.size<=BackupPolicy.MAX_META)
            zip.putNextEntry(ZipEntry("manifest.json"));zip.write(data);zip.closeEntry()
        }
    }
    private fun readArchive(input:InputStream,stage:File?,cancel:AtomicBoolean):Pair<List<Record>,JSONObject>{
        val records=linkedMapOf<String,Record>();var total=0L;var meta:JSONObject?=null
        ZipInputStream(input).use{zip->
            while(true){
                check(cancel);val e=zip.nextEntry?:break
                require(!e.isDirectory&&meta==null){"Unexpected ZIP entry or data after manifest"}
                if(e.name=="manifest.json"){
                    val out=java.io.ByteArrayOutputStream();copy(zip,out,BackupPolicy.MAX_META.toLong(),cancel)
                    meta=JSONObject(out.toString("UTF-8"))
                }else{
                    require(BackupPolicy.allowedPath(e.name)&&!records.containsKey(e.name)&&records.size<BackupPolicy.MAX_ENTRIES){"Unsafe or duplicate ZIP path"}
                    val cap=minOf(BackupPolicy.MAX_TOTAL-total,if(stage==null)BackupPolicy.MAX_TOTAL else (stage.usableSpace-64L*1024*1024).coerceAtLeast(0))
                    val (size,sha)=if(stage==null)copy(zip,null,cap,cancel)else{
                        val dest=File(stage,e.name);dest.parentFile!!.mkdirs()
                        require(dest.canonicalPath.startsWith(stage.canonicalPath+File.separator))
                        dest.outputStream().use{copy(zip,it,cap,cancel)}
                    }
                    total+=size;records[e.name]=Record(e.name,size,sha)
                };zip.closeEntry()
            }
        }
        val m=meta?:error("Missing backup manifest")
        require(m.getString("format")=="dashx360-backup"&&m.getInt("schema")==1){"Unsupported backup format"}
        val a=m.getJSONArray("files");require(a.length()==records.size)
        val seen=HashSet<String>()
        for(i in 0 until a.length()){
            val o=a.getJSONObject(i);val path=o.getString("path");val rec=records[path]?:error("Missing archived file")
            require(seen.add(path)&&rec.size==o.getLong("size")&&rec.sha==o.getString("sha256")){"Backup integrity check failed"}
        }
        val prefs=m.getJSONObject("preferences");validatePreferences(prefs)
        return records.values.toList() to prefs
    }
    private fun validatePreferences(prefs:JSONObject){
        for(name in prefs.keys()){
            require(name in BackupPolicy.stores){"Unknown settings group"}
            val group=prefs.getJSONObject(name);require(group.length()<=25000)
            for(key in group.keys()){
                require(BackupPolicy.allowedKey(name,key)){"Unexpected settings key"}
                val item=group.getJSONObject(key)
                require(item.getString("type")==BackupPolicy.typeFor(name,key)){"Unexpected settings type"}
                when(item.getString("type")){
                    "s"->{require(item.get("value") is String);validateString(name,key,item.getString("value"))}
                    "b"->require(item.get("value") is Boolean)
                    "i"->item.getInt("value")
                    "l"->item.getString("value").toLong()
                    "f"->require(item.getDouble("value").isFinite())
                    "set"->{val a=item.getJSONArray("value");require(a.length()<=25000);for(i in 0 until a.length())require(a.get(i) is String)}
                    else->error("Invalid settings type")
                }
            }
        }
    }
    private fun validateString(store:String,key:String,value:String){
        if(store=="virtual_discs"){
            if(key=="inserted"){require(value.isEmpty()||BackupPolicy.discId(value)){"Invalid disc identifier"};return}
            val a=JSONArray(value);require(a.length()<=25000);val ids=HashSet<String>()
            for(i in 0 until a.length()){val id=a.getJSONObject(i).getString("file");require(BackupPolicy.discId(id)&&ids.add(id)){"Unsafe or duplicate disc identifier"}}
        }
        if(store=="upstream"&&key in setOf("pins","recent","played","localFriends")){
            val a=JSONArray(value);require(a.length()<=25000);for(i in 0 until a.length())require(a.get(i) is String)
        }
    }
    private fun applyPrefs(prefs:JSONObject){
        for(name in prefs.keys()){
            val group=prefs.getJSONObject(name);val editor=c.getSharedPreferences(name,0).edit()
            for(key in group.keys()){
                val o=group.getJSONObject(key)
                when(o.getString("type")){
                    "s"->editor.putString(key,o.getString("value"))
                    "b"->editor.putBoolean(key,o.getBoolean("value"))
                    "i"->editor.putInt(key,o.getInt("value"))
                    "l"->editor.putLong(key,o.getString("value").toLong())
                    "f"->editor.putFloat(key,o.getDouble("value").toFloat())
                    "set"->{val a=o.getJSONArray("value");editor.putStringSet(key,(0 until a.length()).map{a.getString(it)}.toSet())}
                }
            }
            require(editor.commit()){"Could not save settings"}
        }
    }
    fun verify(input:InputStream,cancel:AtomicBoolean)=readArchive(input,null,cancel).first.size
    fun restore(input:InputStream,cancel:AtomicBoolean):Int{
        val stage=File(c.cacheDir,"migration-"+java.util.UUID.randomUUID());require(stage.mkdir())
        val added=mutableListOf<File>()
        try{
            val (records,prefs)=readArchive(input,stage,cancel)
            // Refuse all differing existing files before writing any destination.
            val missing=records.filter{r->check(cancel);val dest=target(r.path)
                if(dest.exists()){require(dest.isFile&&fileHash(dest,cancel)==(r.size to r.sha)){"Existing data differs. Restore to a clean installation."};false}else true}
            require(missing.sumOf{it.size}<=minOf(local.usableSpace,external().usableSpace)-64L*1024*1024){"Not enough space to restore"}
            for(r in missing){
                check(cancel);val dest=target(r.path);dest.parentFile!!.mkdirs()
                val tmp=File(dest.parentFile,".dashx360-restore-"+java.util.UUID.randomUUID())
                try{
                    val actual=File(stage,r.path).inputStream().use{source->tmp.outputStream().use{copy(source,it,r.size,cancel)}}
                    require(actual==(r.size to r.sha)&&!dest.exists()){"File changed while restoring"}
                    require(tmp.renameTo(dest)){"Unable to restore file"};added.add(dest)
                }finally{tmp.delete()}
            }
            // Only selected preferences are merged. Capture old values for exception rollback.
            check(cancel);val old=BackupPolicy.stores.associateWith{c.getSharedPreferences(it,0).all.toMap()}
            try{applyPrefs(prefs)}catch(e:Exception){
                for((name,values) in old){val ed=c.getSharedPreferences(name,0).edit().clear()
                    for((key,v) in values){when(v){is String->ed.putString(key,v);is Int->ed.putInt(key,v);is Long->ed.putLong(key,v);is Boolean->ed.putBoolean(key,v);is Float->ed.putFloat(key,v);is Set<*>->ed.putStringSet(key,v.filterIsInstance<String>().toSet())}}
                    ed.commit()
                };throw e
            }
            return records.size
        }catch(e:Exception){added.asReversed().forEach{it.delete()};throw e}finally{stage.deleteRecursively()}
    }
}
