package com.zivvoz.dashx360
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class ReleaseUpdater(private val activity:Activity) {
    private val worker=Executors.newSingleThreadExecutor()
    private val busy=AtomicBoolean(false)
    private val prefs=activity.getSharedPreferences("updater",0)
    private val api="https://api.github.com/repos/S1lentIce/DashX360-Mobile/releases?per_page=30"
    private var pendingInstall:File?=null
    private data class Update(val code:Long,val name:String,val url:String,val hash:String,val signer:String,val preview:Boolean)
    private val prefix="https://github.com/S1lentIce/DashX360-Mobile/releases/download/"
    private fun ui(block:()->Unit){activity.runOnUiThread{if(!activity.isFinishing&&!activity.isDestroyed)block()}}
    private fun toast(s:String)=ui{Toast.makeText(activity,s,Toast.LENGTH_LONG).show()}
    private fun conn(url:String)=URL(url).openConnection().apply{connectTimeout=15000;readTimeout=30000;setRequestProperty("User-Agent","DashX360-Mobile")}
    private fun json(url:String):JSONObject=conn(url).getInputStream().bufferedReader().use{JSONObject(it.readText())}
    @Suppress("DEPRECATION")
    private fun version():Long=activity.packageManager.getPackageInfo(activity.packageName,0).let{if(Build.VERSION.SDK_INT>=28)it.longVersionCode else it.versionCode.toLong()}
    fun close(){worker.shutdownNow()}
    private fun migration(name:String){
        ui{AlertDialog.Builder(activity).setTitle("System Update • "+name).setMessage("A newer release is available, but its signing certificate differs. Android cannot install it over this copy. Back up your data before migrating to a permanently signed APK.").setPositiveButton("Releases"){_,_->activity.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/S1lentIce/DashX360-Mobile/releases")))}.setNegativeButton("Later",null).show()}
    }
    fun resumeInstaller(){
        val file=pendingInstall?:return
        if(Build.VERSION.SDK_INT<26||activity.packageManager.canRequestPackageInstalls()){pendingInstall=null;install(file)}
    }
    private fun install(file:File){
        if(!file.isFile){toast("Update file missing");return}
        if(Build.VERSION.SDK_INT>=26&&!activity.packageManager.canRequestPackageInstalls()){
            pendingInstall=file
            AlertDialog.Builder(activity).setTitle("System Update").setMessage("Allow installation from DashX360. Android will still ask for confirmation.").setPositiveButton("Settings"){_,_->activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.packageName)))}.setNegativeButton("Cancel"){_,_->pendingInstall=null}.show()
        }else{
            val uri=FileProvider.getUriForFile(activity,activity.packageName+".updates",file)
            runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}.onFailure{toast("Unable to open Android installer")}
        }
    }
    private fun candidates():List<Update>{
        val releases=JSONArray(conn(api).getInputStream().bufferedReader().use{it.readText()})
        val updates=mutableListOf<Update>()
        for(i in 0 until releases.length()){
            val r=releases.getJSONObject(i);if(r.optBoolean("draft"))continue
            val assets=r.optJSONArray("assets")?:continue
            val list=(0 until assets.length()).map{assets.getJSONObject(it)}
            val meta=list.firstOrNull{it.optString("name")=="update.json"}?:continue
            val url=meta.optString("browser_download_url");if(!url.startsWith(prefix))continue
            runCatching{
                val m=json(url);val apk=m.getString("url");val hash=m.getString("sha256").lowercase();val signer=m.optString("signerSha256").replace(":","").lowercase()
                require(apk.startsWith(prefix)&&hash.matches(Regex("[0-9a-f]{64}"))&&list.any{it.optString("browser_download_url")==apk&&it.optString("name") in listOf("DashX360.apk","DashX360-preview.apk")})
                Update(m.getLong("versionCode"),m.getString("versionName"),apk,hash,signer,r.optBoolean("prerelease"))
            }.getOrNull()?.let{updates.add(it)}
        }
        return updates.sortedWith(compareByDescending<Update>{it.code}.thenBy{it.preview})
    }
    fun check(manual:Boolean){
        if(worker.isShutdown||!busy.compareAndSet(false,true))return
        val now=System.currentTimeMillis()
        if(!manual&&(pendingInstall!=null||now-prefs.getLong("last",0)<900000L)){busy.set(false);return}
        prefs.edit().putLong("last",now).apply()
        worker.execute{
            try{
                val all=candidates()
                val current=version()
                val latest=all.firstOrNull{it.code>current}
                if(latest==null){if(manual)toast(if(all.isEmpty())"No release with update metadata yet" else "You are up to date");return@execute}
                val installed=signatures(null)
                val update=all.firstOrNull{it.code>current&&it.signer.isNotBlank()&&it.signer in installed}?:latest
                if(!manual&&prefs.getLong("notified_code",-1)==update.code)return@execute
                prefs.edit().putLong("notified_code",update.code).apply()
                if(update.signer.isNotBlank()&&update.signer !in installed){migration(update.name);return@execute}
                ui{AlertDialog.Builder(activity).setTitle("System Update • "+update.name).setMessage("A new "+(if(update.preview)"preview" else "release")+" is available. Download and install?").setPositiveButton("Download"){_,_->download(update.url,update.hash,update.code)}.setNegativeButton("Later",null).show()}
            }catch(e:Exception){android.util.Log.w("DashX360Update","Update check failed",e);if(manual)toast("Unable to check for updates. Check connection.")}
            finally{busy.set(false)}
        }
    }
    @Suppress("DEPRECATION")
    private fun signatures(path:String?):Set<String>{
        val pm=activity.packageManager
        val flag=if(Build.VERSION.SDK_INT>=28)PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info=if(path==null)pm.getPackageInfo(activity.packageName,flag)else pm.getPackageArchiveInfo(path,flag)?:error("Invalid APK")
        require(info.packageName==activity.packageName)
        val sig=if(Build.VERSION.SDK_INT>=28)info.signingInfo?.apkContentsSigners else info.signatures
        return sig?.map{MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString(""){b->"%02x".format(b)}}?.toSet()?:emptySet()
    }
    @Suppress("DEPRECATION")
    private fun download(url:String,hash:String,code:Long){
        if(worker.isShutdown||!busy.compareAndSet(false,true))return
        toast("Downloading update…")
        worker.execute{
            val dir=File(activity.cacheDir,"updates").apply{mkdirs()}
            val file=File(dir,"DashX360.apk");val tmp=File(dir,"download.tmp.apk")
            try{
                val md=MessageDigest.getInstance("SHA-256")
                conn(url).getInputStream().use{input->tmp.outputStream().use{out->val buf=ByteArray(65536);var count=0L;while(true){val n=input.read(buf);if(n<0)break;count+=n;require(count<=250L*1024*1024);md.update(buf,0,n);out.write(buf,0,n)}}}
                require(md.digest().joinToString(""){"%02x".format(it)}==hash)
                val pm=activity.packageManager;val info=pm.getPackageArchiveInfo(tmp.path,0)?:error("Invalid package")
                val apkVersion=if(Build.VERSION.SDK_INT>=28)info.longVersionCode else info.versionCode.toLong()
                require(info.packageName==activity.packageName&&apkVersion==code&&code>version())
                val installed=signatures(null);if(installed.isEmpty()||installed!=signatures(tmp.path)){migration(code.toString());return@execute}
                file.delete();require(tmp.renameTo(file))
                ui{install(file)}
            }catch(e:Exception){toast("Update rejected: checksum, package, version or signing certificate did not match. Debug previews cannot migrate in place to a different signing key.")}
            finally{tmp.delete();busy.set(false)}
        }
    }
}
