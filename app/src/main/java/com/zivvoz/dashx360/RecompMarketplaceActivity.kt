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

/** Pinned third-party release assets, no game data or arbitrary repository downloads. */
object RecompCatalog {
    data class Entry(val title:String,val repo:String,val tag:String,val apk:String,val sha:String,val bytes:Long){
        val page get()="https://github.com/$repo/releases/tag/$tag"
        val url get()="https://github.com/$repo/releases/download/$tag/$apk"
    }
    val entries=listOf(
        Entry("Sonic Unleashed","SansNope/UnleashedRecomp-Android","v0.6.1","UnleashedRecomp_0.6.1.apk","05717f167db907ca0d0f8e45112613c7e24ef0737ecdc5e192a430a047f74c34",70169911),
        Entry("Sonic the Hedgehog (2006)","SansNope/MarathonRecomp-Android","v0.3.7","MarathonRecomp-Android-v0.3.7-arm64-v8a.apk","37d51fcb051806ff0d97a36867ab5cd36e49c1350146f10af96d91b972f2754d",46301543),
        Entry("Burnout Revenge","shipa-2/Xerenge","v0.4.19","Burnout_Revenge-android-arm64.apk","ca6867a4ba14cda3f3e23c288d2e30c3332a1dd68a246d956ed9326fa8a1431d",24676316)
    )
}
class RecompMarketplaceActivity:Activity(){
    private lateinit var root:FrameLayout
    private val io=Executors.newSingleThreadExecutor()
    private val prefs by lazy{getSharedPreferences("recomp_market",0)}
    private var downloading=false
    @Volatile private var cancelled=false
    private var view:MetroOverlay?=null
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;root=FrameLayout(this);setContentView(root);catalog()}
    private fun panel(title:String,rows:List<Pair<String,String>>,back:()->Unit,select:(Int)->Unit){
        view?.let{root.removeView(it)}
        val v=MetroOverlay(this,title,rows,select,back);view=v;root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun catalog(){
        val entries=RecompCatalog.entries
        panel("Recomp Marketplace",entries.map{"gamepad" to (it.title+" • "+it.tag)}+listOf("info" to "Android ARM64 • own game files required","back" to "Back"),{finish()}){i->if(i in entries.indices)details(entries[i])else if(i==entries.size+1)finish()}
    }
    private fun details(e:RecompCatalog.Entry){
        val pkg=prefs.getString(e.repo,"").orEmpty()
        val launch=if(pkg.isNotBlank())packageManager.getLaunchIntentForPackage(pkg)else null
        val rows=listOf("info" to ("Version "+e.tag+" • "+android.text.format.Formatter.formatFileSize(this,e.bytes)),
            "info" to "Unofficial port; requires your own original game files",
            "insert" to "Download verified release APK",
            "play" to if(launch!=null)"Launch installed port" else "Install port first",
            "info" to "Open developer release / setup guide","back" to "Back")
        panel(e.title,rows,{catalog()}){i->
            when(i){2->confirm(e);3->if(launch!=null)startActivity(launch)else details(e);4->runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(e.page)))};5->catalog()}
        }
    }
    private fun confirm(e:RecompCatalog.Entry){
        panel("Download "+e.title,listOf("info" to "Third-party native app; review developer and permissions",
            "info" to "Only APK, no game files; Android confirms installation","insert" to "Download "+e.tag,"back" to "Cancel"),{details(e)}){i->if(i==2)download(e)else if(i==3)details(e)}
    }
    private fun download(e:RecompCatalog.Entry){
        if(downloading)return
        if(!Build.SUPPORTED_ABIS.contains("arm64-v8a")||Build.VERSION.SDK_INT<29){notice(e,"Android ARM64 / API 29 required");return}
        downloading=true;cancelled=false
        panel(e.title,listOf("info" to "Downloading and verifying SHA-256…","back" to "Cancel"),{cancelled=true}){i->if(i==1)cancelled=true}
        io.execute{
            val dir=File(cacheDir,"recomp-downloads").apply{mkdirs()};val target=File(dir,e.apk);val tmp=File(dir,e.apk+".tmp")
            val result=runCatching{
                require(dir.usableSpace>e.bytes+32L*1024*1024){"Not enough free storage"}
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
    override fun onBackPressed(){if(downloading)cancelled=true else{MetroAudio.back(this);catalog()}}
    override fun onDestroy(){cancelled=true;io.shutdownNow();super.onDestroy()}
}
