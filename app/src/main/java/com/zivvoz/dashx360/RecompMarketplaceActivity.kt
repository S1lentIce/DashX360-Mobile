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
    @Volatile private var cancelled=false
    private var view:MetroOverlay?=null
    private var returnAction:()->Unit={finish()}
    private var currentFilter:List<RecompCatalog.Entry> = emptyList()
    private var currentTitle="All ports"
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;root=FrameLayout(this);setContentView(root);catalog()}
    private fun panel(title:String,rows:List<Pair<String,String>>,back:()->Unit,select:(Int)->Unit){
        returnAction=back
        view?.let{root.removeView(it)}
        val v=MetroOverlay(this,title,rows,select,back);view=v;root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun installed(e:RecompCatalog.Entry):Boolean{
        val pkg=prefs.getString(e.repo,"").orEmpty()
        return pkg.isNotBlank()&&packageManager.getLaunchIntentForPackage(pkg)!=null
    }
    private fun catalog(){
        val rows=listOf("star" to "Featured • Need for Speed: Most Wanted","gamepad" to ("All ports • "+RecompCatalog.entries.size),
            "filter" to "Browse by original platform","filter" to "Browse by genre","play" to "Installed via Marketplace",
            "info" to "Experimental / alpha / beta","info" to "About & sources","back" to "Back")
        panel("Recomp Marketplace",rows,{finish()}){i->when(i){
            0->{currentFilter=RecompCatalog.entries;currentTitle="All ports";details(RecompCatalog.entries.first())}
            1->listPorts("All ports",RecompCatalog.entries)
            2->categories(true)
            3->categories(false)
            4->listPorts("Installed",RecompCatalog.entries.filter{installed(it)})
            5->listPorts("Experimental",RecompCatalog.entries.filter{it.stage!="Release"})
            6->panel("About",listOf("info" to "Publisher APKs; no game files included","info" to "SHA-256 checks bytes, not malware or compatibility","info" to "Catalog research: Recompa, recomp.gg, developer GitHub","back" to "Back"),{catalog()}){catalog()}
            7->finish()
        }}
    }
    private fun categories(byPlatform:Boolean){
        val values=RecompCatalog.entries.map{if(byPlatform)it.platform else it.genre}.distinct().sorted()
        panel(if(byPlatform)"Original platform" else "Genre",values.map{"filter" to it}+listOf("back" to "Back"),{catalog()}){i->
            if(i in values.indices)listPorts(values[i],if(byPlatform)RecompCatalog.filter(platform=values[i])else RecompCatalog.filter(genre=values[i]))else catalog()
        }
    }
    private fun listPorts(title:String,entries:List<RecompCatalog.Entry>){
        currentTitle=title;currentFilter=entries
        val rows=entries.map{e->(if(installed(e))"play" else "gamepad") to (e.title+" • "+e.tag+if(e.stage!="Release")" ["+e.stage+"]" else "")}.toMutableList()
        if(rows.isEmpty())rows.add("info" to "No matching ports")
        rows.add("back" to "Back")
        panel(title,rows,{catalog()}){i->if(i in entries.indices)details(entries[i])else catalog()}
    }
    private fun returnToList(){listPorts(currentTitle,currentFilter)}
    private fun details(e:RecompCatalog.Entry){
        val pkg=prefs.getString(e.repo,"").orEmpty()
        val launch=if(pkg.isNotBlank())packageManager.getLaunchIntentForPackage(pkg)else null
        val rows=listOf("info" to (e.platform+" • "+e.genre+" • "+e.stage),
            "info" to ("Version "+e.tag+" • "+android.text.format.Formatter.formatFileSize(this,e.bytes)),
            "info" to ("Game files: "+e.assets),"info" to e.graphics,
            "info" to ("ARM64 / Android API "+e.minApi+"+ (market policy)"),
            "insert" to "Download publisher APK (SHA-256 checked)",
            "play" to if(launch!=null)"Launch installed port" else "Install port first",
            "info" to "Open developer release / setup guide","back" to "Back")
        panel(e.title,rows,{returnToList()}){i->
            when(i){5->confirm(e);6->if(launch!=null)startActivity(launch)else details(e);7->runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(e.page)))};8->returnToList()}
        }
    }
    private fun confirm(e:RecompCatalog.Entry){
        panel("Download "+e.title,listOf("info" to "Third-party native app; review developer and permissions",
            "info" to ("Stage: "+e.stage+" • own game files; confirm Android install"),"insert" to "Download "+e.tag,"back" to "Cancel"),{details(e)}){i->if(i==2)download(e)else if(i==3)details(e)}
    }
    private fun download(e:RecompCatalog.Entry){
        if(downloading)return
        if(!Build.SUPPORTED_ABIS.contains("arm64-v8a")||Build.VERSION.SDK_INT<e.minApi){notice(e,"Android ARM64 / API "+e.minApi+" required");return}
        downloading=true;cancelled=false
        panel(e.title,listOf("info" to "Downloading and verifying SHA-256…","back" to "Cancel"),{cancelled=true}){i->if(i==1)cancelled=true}
        io.execute{
            val dir=File(cacheDir,"recomp-downloads/"+e.repo.replace("/","_")+"/"+e.tag).apply{mkdirs()};val target=File(dir,e.apk);val tmp=File(dir,e.apk+".tmp")
            val result=runCatching{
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
                    }}}
                    require(count==e.bytes&&digest.digest().joinToString(""){"%02x".format(it)}==e.sha){"Release SHA-256 mismatch"}
                    require(tmp.renameTo(target)){"Unable to store APK"}
                }finally{c.disconnect();tmp.delete()}
                val archive=packageManager.getPackageArchiveInfo(target.absolutePath,0)?:error("Invalid APK")
                require(archive.packageName!=packageName){"Unexpected dashboard package"}
                prefs.edit().putString(e.repo,archive.packageName).commit()
                target
            }
            runOnUiThread{downloading=false;if(!isDestroyed&&!isFinishing){val f=result.getOrNull();if(f==null||cancelled)notice(e,result.exceptionOrNull()?.message?:"Cancelled")else ready(e,f)}}
        }
    }
    private fun ready(e:RecompCatalog.Entry,f:File){
        panel("Verified download",listOf("info" to "SHA-256 matches pinned publisher release","insert" to "Open Android installer","back" to "Back"),{details(e)}){i->
            if(i==1){
                if(Build.VERSION.SDK_INT>=26&&!packageManager.canRequestPackageInstalls()){
                    runCatching{startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+packageName)))}
                }else runCatching{val uri=FileProvider.getUriForFile(this,packageName+".updates",f);startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}.onFailure{notice(e,"Android installer unavailable")}
            }else if(i==2)details(e)
        }
    }
    private fun notice(e:RecompCatalog.Entry,s:String){panel(e.title,listOf("info" to s,"back" to "Back"),{details(e)}){details(e)}}
    override fun onBackPressed(){MetroAudio.back(this);if(downloading)cancelled=true else returnAction()}
    override fun onDestroy(){cancelled=true;io.shutdownNow();super.onDestroy()}
}
