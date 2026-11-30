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
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class ReleaseUpdater(private val activity:Activity) {
    private val worker=Executors.newSingleThreadExecutor()
    private val busy=AtomicBoolean(false)
    private val prefs=activity.getSharedPreferences("updater",0)
    private val api="https://api.github.com/repos/S1lentIce/DashX360-Mobile/releases/latest"
    private val prefix="https://github.com/S1lentIce/DashX360-Mobile/releases/download/"
    private fun ui(block:()->Unit){activity.runOnUiThread{if(!activity.isFinishing&&!activity.isDestroyed)block()}}
    private fun toast(s:String)=ui{Toast.makeText(activity,s,Toast.LENGTH_LONG).show()}
    private fun conn(url:String)=URL(url).openConnection().apply{connectTimeout=15000;readTimeout=30000;setRequestProperty("User-Agent","DashX360-Mobile")}
    private fun json(url:String):JSONObject=conn(url).getInputStream().bufferedReader().use{JSONObject(it.readText())}
    @Suppress("DEPRECATION")
    private fun version():Long=activity.packageManager.getPackageInfo(activity.packageName,0).let{if(Build.VERSION.SDK_INT>=28)it.longVersionCode else it.versionCode.toLong()}
    fun close(){worker.shutdownNow()}
    fun check(manual:Boolean){
        if(worker.isShutdown||!busy.compareAndSet(false,true))return
        val now=System.currentTimeMillis()
        if(!manual && now-prefs.getLong("last",0)<86400000L){busy.set(false);return}
        worker.execute{
            try{
                val release=json(api)
                require(!release.optBoolean("draft")&&!release.optBoolean("prerelease"))
                val assets=release.getJSONArray("assets")
                val metadata=(0 until assets.length()).map{assets.getJSONObject(it)}.firstOrNull{it.optString("name")=="update.json"}?:error("No signed update")
                val url=metadata.getString("browser_download_url");require(url.startsWith(prefix))
                val m=json(url);val code=m.getLong("versionCode")
                prefs.edit().putLong("last",now).apply()
                if(code<=version()){if(manual)toast("You are up to date");return@execute}
                val apk=m.getString("url");val digest=m.getString("sha256").lowercase();require(apk.startsWith(prefix)&&digest.matches(Regex("[0-9a-f]{64}")))
                require((0 until assets.length()).map{assets.getJSONObject(it)}.any{it.optString("browser_download_url")==apk&&it.optString("name")=="DashX360.apk"})
                ui{AlertDialog.Builder(activity).setTitle("DashX360 update "+m.getString("versionName")).setMessage("Download and install the new signed release?").setPositiveButton("Download"){_,_->download(apk,digest,code)}.setNegativeButton("Later",null).show()}
            }catch(e:Exception){if(manual)toast("No stable signed update available, or connection failed.")}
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
                val installed=signatures(null);require(installed.isNotEmpty()&&installed==signatures(tmp.path))
                file.delete();require(tmp.renameTo(file))
                ui{
                    if(Build.VERSION.SDK_INT>=26&&!pm.canRequestPackageInstalls()){
                        AlertDialog.Builder(activity).setTitle("Allow APK installation").setMessage("Enable installation from DashX360, then check for updates again. Android confirms installation.").setPositiveButton("Settings"){_,_->activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.packageName)))}.setNegativeButton("Cancel",null).show()
                    }else{
                        val uri=FileProvider.getUriForFile(activity,activity.packageName+".updates",file)
                        runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}.onFailure{toast("Unable to open Android installer")}
                    }
                }
            }catch(e:Exception){toast("Update rejected: checksum, package, version or signing certificate did not match. Debug previews cannot migrate in place to a different signing key.")}
            finally{tmp.delete();busy.set(false)}
        }
    }
}
