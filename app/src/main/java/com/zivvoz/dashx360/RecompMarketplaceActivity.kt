package com.zivvoz.dashx360
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.view.*
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

class RecompMarketplaceActivity:Activity(){
    private lateinit var root:FrameLayout
    private val io=Executors.newSingleThreadExecutor()
    private val prefs by lazy{getSharedPreferences("recomp_market",0)}
    private var downloading=false
    private var downloadProgress=0
    @Volatile private var cancelled=false
    private var view:MarketView?=null
    private val artworkIo=Executors.newSingleThreadExecutor()
    private val coverCatalog by lazy{CoverCatalog(this)}
    private val covers=object:android.util.LruCache<String,android.graphics.Bitmap>(16*1024*1024){override fun sizeOf(key:String,value:android.graphics.Bitmap)=value.allocationByteCount}
    private val requested=mutableSetOf<String>()
    private fun art(e:RecompCatalog.Entry):android.graphics.Bitmap?{
        covers.get(e.repo)?.let{return it}
        val publisherArt=when(e.repo){
            "RanggaCasper/MostWanted-Android","RanggaCasper/ShaolinMonks-Android","RanggaCasper/Black-Android"->"app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
            "dfdx047/Tenkaichi3DecompAndroid"->"android/art/banner.png"
            else->null
        }
        if((e.platform!="Xbox 360"&&publisherArt==null)||!requested.add(e.repo)||artworkIo.isShutdown)return null
        artworkIo.execute{
            val result=runCatching{
                val dir=File(cacheDir,"market-covers").apply{mkdirs()}
                val f=File(dir,e.repo.replace('/','_')+"_"+e.tag+if(publisherArt!=null)".png" else ".jpg")
                if(!f.isFile&&publisherArt!=null){
                    val conn=URL("https://raw.githubusercontent.com/"+e.repo+"/"+e.tag+"/"+publisherArt).openConnection() as java.net.HttpURLConnection
                    conn.connectTimeout=12000;conn.readTimeout=20000;conn.instanceFollowRedirects=false
                    try{
                        require(conn.responseCode==200)
                        val bytes=conn.inputStream.use{input->val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192);while(true){val n=input.read(buf);if(n<0)break;require(out.size()+n<=2*1024*1024);out.write(buf,0,n)};out.toByteArray()}
                        val opts=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true}
                        android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                        require(opts.outWidth in 1..4096&&opts.outHeight in 1..4096)
                        val tmp=File(dir,f.name+".tmp");tmp.writeBytes(bytes);require(tmp.renameTo(f))
                    }finally{conn.disconnect()}
                }else if(!f.isFile){
                    val alias=when(e.repo){"SansNope/MarathonRecomp-Android"->"Sonic the Hedgehog";"Masterllgod/naruto-storm-2-port-nativo"->"Naruto Shippuden: Ultimate Ninja Storm 2";else->e.title}
                    val id=if(e.repo=="dfdx047/Zandatsu")"4B4E080A" else ""
                    val match=coverCatalog.exact(alias,id)?:return@runCatching null
                    if(!coverCatalog.download(match,f))return@runCatching null
                }
                val bounds=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true}
                android.graphics.BitmapFactory.decodeFile(f.path,bounds)
                require(bounds.outWidth in 1..4096&&bounds.outHeight in 1..4096)
                var sample=1;while(bounds.outWidth/sample>1024||bounds.outHeight/sample>1024)sample*=2
                android.graphics.BitmapFactory.decodeFile(f.path,android.graphics.BitmapFactory.Options().apply{inSampleSize=sample})
            }.getOrNull()
            runOnUiThread{if(!isDestroyed&&!isFinishing&&result!=null){covers.put(e.repo,result);view?.invalidate()}}
        }
        return null
    }
    private var returnAction:()->Unit={finish()}
    private var currentFilter:List<RecompCatalog.Entry> = emptyList()
    private var currentTitle="All ports"
    private var currentEntry:RecompCatalog.Entry?=null
    private var readyFile:File?=null
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;root=FrameLayout(this);setContentView(root);catalog()}
    private fun panel(title:String,rows:List<Pair<String,String>>,back:()->Unit,select:(Int)->Unit){
        returnAction=back
        view?.let{root.removeView(it)}
        val v=MarketView(this,title,"information and actions",rows.map{MarketView.Card(it.second,it.first)},"list",::art,select,back);view=v;root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun installed(e:RecompCatalog.Entry):Boolean{
        val pkg=prefs.getString(e.repo,"").orEmpty()
        return pkg.isNotBlank()&&packageManager.getLaunchIntentForPackage(pkg)!=null
    }
    private fun showCards(title:String,subtitle:String,cards:List<MarketView.Card>,mode:String,back:()->Unit,select:(Int)->Unit){
        returnAction=back;view?.let{root.removeView(it)}
        val v=MarketView(this,title,subtitle,cards,mode,::art,select,back);view=v;root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun catalog(){
        val featured=RecompCatalog.entries.first()
        val tiles=listOf(MarketView.Card(featured.title,"star",featured,"Featured • Xbox original • native Vulkan"),
            MarketView.Card("All ports ("+RecompCatalog.entries.size+")","gamepad"),
            MarketView.Card("Search","filter"),MarketView.Card("Platforms","disc"),
            MarketView.Card("Genres","filter"),MarketView.Card("Installed","play"),MarketView.Card("Downloads","insert"))
        showCards("featured","featured     games     platforms     downloads",tiles,"home",{finish()}){i->when(i){
            0->{currentFilter=RecompCatalog.entries;currentTitle="All ports";details(featured)}
            1->listPorts("All ports",RecompCatalog.entries)
            2->searchPorts()
            3->categories(true)
            4->categories(false)
            5->listPorts("Installed",RecompCatalog.entries.filter{installed(it)})
            6->downloadCenter()
        }}
    }
    private fun cached(e:RecompCatalog.Entry)=File(cacheDir,"recomp-downloads/"+e.repo.replace("/","_")+"/"+e.tag+"/"+e.apk)
    private fun downloadCenter(){
        val entries=RecompCatalog.entries.filter{cached(it).isFile}
        val rows=entries.map{"insert" to (it.title+" • cached APK")}.toMutableList()
        rows.add("filter" to "Experimental ports");rows.add("back" to "Back")
        panel("Downloads",rows,{catalog()}){i->when{ i<entries.size->cachedActions(entries[i]);i==entries.size->listPorts("Experimental",RecompCatalog.entries.filter{it.stage!="Release"});else->catalog()}}
    }
    private fun cachedActions(e:RecompCatalog.Entry){
        panel(e.title,listOf("insert" to "Verify and install cached APK","trash" to "Delete cached APK only","info" to "Open game details","back" to "Back"),{downloadCenter()}){i->when(i){
            0->download(e);1->panel("Delete downloaded APK?",listOf("trash" to "Confirm delete","back" to "Cancel"),{cachedActions(e)}){j->if(j==0)cached(e).delete();downloadCenter()}
            2->details(e);3->downloadCenter()}}
    }
    private fun searchPorts(){
        val field=android.widget.EditText(this).apply{setSingleLine(true);hint="Title or developer"}
        android.app.AlertDialog.Builder(this).setTitle("Search Marketplace").setView(field).setPositiveButton("Search"){_,_->listPorts("Search results",RecompCatalog.filter(query=field.text.toString().trim()))}.setNegativeButton("Back"){_,_->MetroAudio.back(this)}.show()
    }
    private fun categories(byPlatform:Boolean){
        val values=RecompCatalog.entries.map{if(byPlatform)it.platform else it.genre}.distinct().sorted()
        panel(if(byPlatform)"Original platform" else "Genre",values.map{"filter" to it}+listOf("back" to "Back"),{catalog()}){i->
            if(i in values.indices)listPorts(values[i],if(byPlatform)RecompCatalog.filter(platform=values[i])else RecompCatalog.filter(genre=values[i]))else catalog()
        }
    }
    private fun listPorts(title:String,entries:List<RecompCatalog.Entry>){
        currentTitle=title;currentFilter=entries
        if(entries.isEmpty()){panel(title,listOf("info" to "No matching ports","back" to "Back"),{catalog()}){catalog()};return}
        showCards(title,"browse games • "+entries.size+" ports",entries.map{e->MarketView.Card(e.title,if(installed(e))"play" else "gamepad",e,e.tag)},"grid",{catalog()}){i->if(i in entries.indices)details(entries[i])}
    }
    private fun returnToList(){listPorts(currentTitle,currentFilter)}
    private fun details(e:RecompCatalog.Entry){
        currentEntry=e;readyFile=null
        val pkg=prefs.getString(e.repo,"").orEmpty()
        val launch=if(pkg.isNotBlank())packageManager.getLaunchIntentForPackage(pkg)else null
        val guide=RecompRequirements.forEntry(e)
        val rows=mutableListOf("info" to (e.platform+" • "+e.genre+" • "+RecompRequirements.stage(e)),
            "info" to ("Version "+e.tag+" • "+android.text.format.Formatter.formatFileSize(this,e.bytes)),
            "insert" to "Download publisher APK (SHA-256 checked)",
            "info" to "Installation checklist / required files",
            "play" to if(launch!=null)"Launch installed port" else "Install port first",
            "gamepad" to if(pkg.isNotBlank()&&ManualLibrary.contains(this,pkg))"Remove from My Games" else "Add installed port to My Games",
            "info" to "Open developer release / setup guide","back" to "Back")
        panel(e.title,rows,{returnToList()}){i->
            when(i){2->confirm(e);3->requirements(e,guide);4->if(launch!=null)startActivity(launch)else details(e)
                5->if(launch!=null&&pkg.isNotBlank()){ManualLibrary.toggle(this,pkg);details(e)}else notice(e,"Install port before adding it to My Games")
                6->runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(e.page)))};7->returnToList()}
        }
    }
    private fun requirements(e:RecompCatalog.Entry,g:RecompRequirements.Guide){
        val compatible=Build.SUPPORTED_ABIS.contains("arm64-v8a")&&Build.VERSION.SDK_INT>=e.minApi&&packageManager.hasSystemFeature("android.hardware.vulkan.version")
        val rows=listOf("info" to ("Status: "+RecompRequirements.stage(e)),
            "info" to ("Device: "+if(compatible)"basic requirements detected; gameplay untested" else "basic hardware check failed"),
            "info" to ("ARM64 • API "+e.minApi+"+ (market policy) • "+e.graphics),
            "info" to ("RAM: "+g.ram),"info" to ("APK: "+android.text.format.Formatter.formatFileSize(this,e.bytes)),
            "info" to ("Game storage: "+g.storage),"info" to ("Required original files: "+g.files),
            "info" to ("Setup: "+g.setup),"info" to ("Optional: "+g.optional),
            "info" to "Other public dependencies: no separate verified downloads in this catalog",
            "info" to "Open full publisher instructions","back" to "Back")
        panel("Installation • "+e.title,rows,{details(e)}){i->when(i){10->runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(e.page)))};11->details(e);else->fullRequirement(e,rows[i].second)}}
    }
    private fun fullRequirement(e:RecompCatalog.Entry,value:String){
        // Split longer instructions across multiple rows rather than clipping the original.
        val chunks=mutableListOf<String>();var line=""
        for(word in value.split(" ")){if(line.length+word.length>105&&line.isNotBlank()){chunks.add(line);line=word}else line=if(line.isEmpty())word else "$line $word"}
        if(line.isNotBlank())chunks.add(line)
        panel("Requirement",chunks.map{"info" to it}+listOf("back" to "Back"),{requirements(e,RecompRequirements.forEntry(e))}){requirements(e,RecompRequirements.forEntry(e))}
    }
    private fun confirm(e:RecompCatalog.Entry){
        panel("Download "+e.title,listOf("info" to "Third-party native app; review developer and permissions",
            "info" to ("Stage: "+e.stage+" • own game files; confirm Android install"),"insert" to "Download "+e.tag,"back" to "Cancel"),{details(e)}){i->if(i==2)download(e)else if(i==3)details(e)}
    }
    private fun download(e:RecompCatalog.Entry){
        if(downloading)return
        if(!Build.SUPPORTED_ABIS.contains("arm64-v8a")||Build.VERSION.SDK_INT<e.minApi){notice(e,"Android ARM64 / API "+e.minApi+" required");return}
        downloading=true;cancelled=false;downloadProgress=0
        fun progress(pct:Int){panel(e.title,listOf("info" to ("Downloading APK • "+pct+"%"),"info" to "Checking publisher SHA-256 before installation","back" to "Cancel"),{cancelled=true}){i->if(i==2)cancelled=true}}
        progress(0)
        io.execute{
            val dir=File(cacheDir,"recomp-downloads/"+e.repo.replace("/","_")+"/"+e.tag).apply{mkdirs()};val target=File(dir,e.apk);val tmp=File(dir,e.apk+".tmp")
            val result=runCatching{
                val cachedOk=target.isFile&&target.length()==e.bytes&&hashApk(target)==e.sha
                if(!cachedOk){
                require(dir.usableSpace>e.bytes+32L*1024*1024){"Not enough free storage"}
                require(packageManager.hasSystemFeature("android.hardware.vulkan.version")){"Vulkan support required"}
                val c=URL(e.url).openConnection() as java.net.HttpURLConnection
                c.connectTimeout=20000;c.readTimeout=30000;c.instanceFollowRedirects=true
                try{
                    require(c.responseCode==200&&c.url.protocol=="https"){"Download unavailable"}
                    val digest=MessageDigest.getInstance("SHA-256");var count=0L
                    c.inputStream.use{input->tmp.outputStream().use{out->val b=ByteArray(65536);while(true){
                        if(cancelled||Thread.currentThread().isInterrupted)error("Cancelled")
                        val n=input.read(b);if(n<0)break;count+=n;require(count<=e.bytes){"Unexpected APK size"};digest.update(b,0,n);out.write(b,0,n)
                        val pct=(count*100/e.bytes).toInt();if(pct>=downloadProgress+5){downloadProgress=pct;runOnUiThread{if(downloading&&!isFinishing&&!isDestroyed&&!cancelled)progress(pct)}}
                    }}}
                    require(count==e.bytes&&digest.digest().joinToString(""){"%02x".format(it)}==e.sha){"Release SHA-256 mismatch"}
                    require(tmp.renameTo(target)){"Unable to store APK"}
                }finally{c.disconnect();tmp.delete()}
                }
                require(!cancelled){"Cancelled"}
                val archive=packageManager.getPackageArchiveInfo(target.absolutePath,0)?:error("Invalid APK")
                require(archive.packageName!=packageName){"Unexpected dashboard package"}
                prefs.edit().putString(e.repo,archive.packageName).commit()
                target
            }
            runOnUiThread{downloading=false;if(!isDestroyed&&!isFinishing){val f=result.getOrNull();if(f==null||cancelled)notice(e,result.exceptionOrNull()?.message?:"Cancelled")else ready(e,f)}}
        }
    }
    private fun hashApk(f:File):String{val digest=MessageDigest.getInstance("SHA-256");f.inputStream().use{input->val b=ByteArray(65536);while(true){if(cancelled||Thread.currentThread().isInterrupted)error("Cancelled");val n=input.read(b);if(n<0)break;digest.update(b,0,n)}};return digest.digest().joinToString(""){"%02x".format(it)}}
    private fun ready(e:RecompCatalog.Entry,f:File){
        currentEntry=e;readyFile=f
        panel("Verified download",listOf("info" to "SHA-256 matches pinned publisher release","insert" to "Open Android installer","back" to "Back"),{details(e)}){i->
            if(i==1){
                if(Build.VERSION.SDK_INT>=26&&!packageManager.canRequestPackageInstalls()){
                    runCatching{startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+packageName)))}
                }else runCatching{val uri=FileProvider.getUriForFile(this,packageName+".updates",f);startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}.onFailure{notice(e,"Android installer unavailable")}
            }else if(i==2)details(e)
        }
    }
    private fun notice(e:RecompCatalog.Entry,s:String){panel(e.title,listOf("info" to s,"back" to "Back"),{details(e)}){details(e)}}
    override fun onResume(){super.onResume();val e=currentEntry;val f=readyFile;if(!downloading&&e!=null&&f!=null&&installed(e)){readyFile=null;details(e)}}
    override fun onBackPressed(){MetroAudio.back(this);if(downloading)cancelled=true else returnAction()}
    override fun onDestroy(){cancelled=true;io.shutdownNow();artworkIo.shutdownNow();super.onDestroy()}
}
