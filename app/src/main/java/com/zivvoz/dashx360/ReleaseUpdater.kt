package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.FileProvider
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.net.URL
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** In-app system updater. Android still owns installation and signature enforcement. */
class ReleaseUpdater(private val activity:Activity) {
    private val worker=Executors.newSingleThreadExecutor()
    private val busy=AtomicBoolean(false)
    private val prefs=activity.getSharedPreferences("updater",0)
    private val api="https://api.github.com/repos/S1lentIce/DashX360-Mobile/releases?per_page=10"
    private val prefix="https://github.com/S1lentIce/DashX360-Mobile/releases/download/"
    private val directory by lazy{File(activity.cacheDir,"updates").apply{mkdirs()}}
    private val apk by lazy{File(directory,"DashX360.apk")}
    private data class Update(val code:Long,val name:String,val url:String,val hash:String,val signer:String,val preview:Boolean,val notes:String)
    private var selected:Update?=null
    private var pendingPermission=false
    private var restoring=false
    private var restoredOnce=false
    private var foreground=false
    private var pendingNotice:Update?=null
    private var dialog:AlertDialog?=null
    private var detail:TextView?=null
    private var progress:ProgressBar?=null
    private var action:Button?=null
    private var secondary:Button?=null
    private var notes:TextView?=null
    private val cancelled=AtomicBoolean(false)
    private fun ui(block:()->Unit){activity.runOnUiThread{if(!activity.isFinishing&&!activity.isDestroyed)block()}}
    private fun dp(n:Int)=(n*activity.resources.displayMetrics.density).toInt()
    private fun conn(url:String):HttpURLConnection=(URL(url).openConnection() as HttpURLConnection).apply{connectTimeout=15000;readTimeout=30000;setRequestProperty("User-Agent","DashX360-Mobile");setRequestProperty("Accept","application/json, application/octet-stream, */*")}
    private fun jsonText(url:String,limit:Int):String{
        val c=conn(url)
        try{return c.inputStream.use{input->val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192);while(true){val n=input.read(buf);if(n<0)break;require(out.size()+n<=limit);out.write(buf,0,n)};out.toString("UTF-8")}}finally{c.disconnect()}
    }
    @Suppress("DEPRECATION")
    private fun version():Long=activity.packageManager.getPackageInfo(activity.packageName,0).let{if(Build.VERSION.SDK_INT>=28)it.longVersionCode else it.versionCode.toLong()}
    fun autoEnabled()=prefs.getBoolean("auto_check",true)
    fun toggleAuto(){prefs.edit().putBoolean("auto_check",!autoEnabled()).apply()}
    fun certificate():String=runCatching{signatures(null).sorted().joinToString(",")}.getOrDefault("Unavailable")
    private fun versionName()=activity.packageManager.getPackageInfo(activity.packageName,0).versionName?:"Unknown"
    fun close(){cancelled.set(true);worker.shutdownNow();dialog?.dismiss();dialog=null}
    fun setForeground(value:Boolean){
        foreground=value
        if(value)pendingNotice?.let{pendingNotice=null;present(it)}
    }
    private fun present(update:Update){
        if(!autoEnabled())return
        if(!foreground){pendingNotice=update;return}
        if(dialog?.isShowing==true)return
        selected=update;openPanel()
        val installed=runCatching{signatures(null)}.getOrDefault(emptySet())
        if(update.signer !in installed){mismatch(update);return}
        notes?.text=update.notes
        state("Version "+update.name+" is available"+(if(update.preview) " (preview)." else "."),"Download & install",{download(update)},back="Later")
    }
    private fun openPanel(){
        if(dialog?.isShowing==true)return
        val content=LinearLayout(activity).apply{
            orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(14),dp(20),dp(14))
            background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xFF3C4143.toInt(),0xFF666B6D.toInt()))
        }
        fun label(value:String,size:Float)=TextView(activity).apply{text=value;textSize=size;setTextColor(Color.WHITE);typeface=Typeface.create("sans-serif-light",Typeface.NORMAL)}
        content.addView(label("system update",28f))
        content.addView(label("Installed version: "+versionName(),16f))
        detail=label("Checking for updates…",18f).also{content.addView(it,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(12)})}
        progress=ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal).apply{max=100;isIndeterminate=true;visibility=View.GONE}.also{content.addView(it,LinearLayout.LayoutParams(-1,dp(18)).apply{topMargin=dp(8)})}
        notes=label("",13f).apply{maxLines=4}.also{content.addView(it)}
        val row=LinearLayout(activity).apply{orientation=LinearLayout.HORIZONTAL}
        fun button(title:String)=Button(activity).apply{isAllCaps=false;text=title;setTextColor(Color.WHITE);setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF028D02.toInt()))}
        action=button("Check again").also{row.addView(it,LinearLayout.LayoutParams(0,-2,1f))}
        secondary=button("Back").also{row.addView(it,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(8)})}
        content.addView(row,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(12)})
        dialog=AlertDialog.Builder(activity).setView(content).setCancelable(false).create().also{it.show()}
        dialog?.window?.setLayout((activity.resources.displayMetrics.widthPixels*.72f).toInt().coerceAtLeast(dp(300)),-2)
    }
    private fun state(message:String,primary:String?,run:(()->Unit)?=null,showProgress:Boolean=false,percent:Int=-1,back:String="Back",backRun:(()->Unit)?=null){
        openPanel()
        detail?.text=message
        progress?.apply{visibility=if(showProgress)View.VISIBLE else View.GONE;isIndeterminate=percent<0;if(percent>=0)progress=percent.coerceIn(0,100)}
        action?.apply{visibility=if(primary==null)View.GONE else View.VISIBLE;text=primary?:"";setOnClickListener{run?.invoke()}}
        secondary?.apply{text=back;setOnClickListener{if(backRun!=null)backRun()else{pendingPermission=false;dialog?.dismiss()}}}
    }
    private fun checking(){notes?.text="";state("Checking GitHub releases…",null,showProgress=true,back="Cancel",backRun={cancelled.set(true);dialog?.dismiss()})}
    private fun mismatch(update:Update){
        notes?.text=""
        state("Version "+update.name+" uses a different signing certificate. Android blocks replacement. Export and verify a backup before considering migration. Existing apps and saves remain unchanged.","Backup & restore",{dialog?.dismiss();activity.startActivity(Intent(activity,BackupActivity::class.java))},back="Later")
    }
    private fun signingDetails(update:Update){
        notes?.text="Installed: "+certificate().take(64)+"\nRelease: "+update.signer
        state("The existing APK cannot be updated by a differently signed APK. Configure permanent signing in the repository. This app will not bypass Android signature checks.","Copy diagnostic",{
            val cb=activity.getSystemService(android.content.ClipboardManager::class.java)
            cb.setPrimaryClip(android.content.ClipData.newPlainText("DashX360 signing","Installed: "+certificate()+"\nRelease "+update.name+": "+update.signer))
            android.widget.Toast.makeText(activity,"Signing report copied",android.widget.Toast.LENGTH_SHORT).show()
        },back="Back",backRun={mismatch(update)})
    }
    private fun savePending(update:Update,permission:Boolean=false){
        val obj=JSONObject().put("code",update.code).put("name",update.name).put("url",update.url).put("hash",update.hash).put("signer",update.signer).put("preview",update.preview)
        prefs.edit().putString("pending_update",obj.toString()).putBoolean("pending_permission",permission).commit()
    }
    private fun clearPending(){pendingPermission=false;prefs.edit().remove("pending_update").remove("pending_permission").apply()}
    private fun loadPending():Update?=runCatching{
        val m=JSONObject(prefs.getString("pending_update","").orEmpty())
        val v=Update(m.getLong("code"),m.getString("name"),m.getString("url"),m.getString("hash"),m.getString("signer"),m.getBoolean("preview"),"")
        require(v.code>version()&&v.url.startsWith(prefix)&&v.hash.matches(Regex("[0-9a-f]{64}"))&&v.signer.matches(Regex("[0-9a-f]{64}")))
        v
    }.getOrNull()
    private fun candidates():List<Update>{
        val releases=JSONArray(jsonText(api,4*1024*1024))
        val updates=mutableListOf<Update>()
        var attempted=0;var failed=0
        for(i in 0 until releases.length()){
            if(cancelled.get())break
            val r=releases.optJSONObject(i)?:continue;if(r.optBoolean("draft"))continue
            val assets=r.optJSONArray("assets")?:continue
            val list=(0 until assets.length()).mapNotNull{assets.optJSONObject(it)}
            val tag=r.optString("tag_name").removePrefix("v").removeSuffix("-preview")
            val currentName=versionName().split(".").map{it.toIntOrNull()?:0}
            val target=tag.split(".").map{it.toIntOrNull()?:0}
            if(target.size==3&&currentName.size==3&&(target[0]*1000000L+target[1]*1000L+target[2])<(currentName[0]*1000000L+currentName[1]*1000L+currentName[2]))continue
            val meta=list.firstOrNull{it.optString("name")=="update.json"}?:continue
            val url=meta.optString("browser_download_url");if(!url.startsWith(prefix))continue
            attempted++
            runCatching{
                val m=JSONObject(jsonText(url,65536));val download=m.getString("url");val hash=m.getString("sha256").lowercase();val signer=m.optString("signerSha256").replace(":","").lowercase()
                require(download.startsWith(prefix)&&hash.matches(Regex("[0-9a-f]{64}"))&&signer.matches(Regex("[0-9a-f]{64}"))&&list.any{it.optString("browser_download_url")==download&&it.optString("name") in listOf("DashX360.apk","DashX360-preview.apk")})
                Update(m.getLong("versionCode"),m.getString("versionName"),download,hash,signer,r.optBoolean("prerelease"),r.optString("body").take(600))
            }.onFailure{failed++}.getOrNull()?.let{updates.add(it)}
        }
        if(attempted>0&&failed==attempted)error("Update manifests unavailable or invalid")
        return updates.sortedWith(compareByDescending<Update>{it.code}.thenBy{it.preview})
    }
    fun check(manual:Boolean){
        if(!manual&&!autoEnabled())return
        if(activity.packageName.endsWith(".corelab")||activity.packageName.endsWith(".sonalab")){if(manual)state("Laboratory build. Normal releases do not update this separate installation.","Back",{dialog?.dismiss()});return}
        if(worker.isShutdown||!busy.compareAndSet(false,true))return
        val now=System.currentTimeMillis()
        if(!manual&&(dialog?.isShowing==true||pendingPermission||restoring)){busy.set(false);return}
        cancelled.set(false)
        if(manual)checking()
        worker.execute{
            try{
                val all=candidates()
                if(cancelled.get())return@execute
                val current=version()
                val latest=all.firstOrNull{it.code>current}
                if(latest==null){
                    if(manual)ui{state("No newer release with verified update metadata was found.","Check again",{check(true)})}
                    return@execute
                }
                val installed=signatures(null)
                val update=all.firstOrNull{it.code>current&&it.signer in installed}?:latest
                ui{if(!cancelled.get()){
                    if(manual){selected=update;openPanel();if(update.signer !in installed)mismatch(update)else{notes?.text=update.notes;state("Version "+update.name+" is available","Download & install",{download(update)},back="Later")}}
                    else present(update)
                }}
            }catch(e:Exception){android.util.Log.w("DashX360Update","Update check failed",e);if(manual&&!cancelled.get())ui{state("Could not check for updates. Check your connection.","Retry",{check(true)})}}
            finally{if(!cancelled.get())prefs.edit().putLong("last",now).apply();busy.set(false)}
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
    private fun digest(file:File):String{
        val md=MessageDigest.getInstance("SHA-256")
        file.inputStream().use{input->val buf=ByteArray(65536);while(true){if(cancelled.get())error("Cancelled");val n=input.read(buf);if(n<0)break;md.update(buf,0,n)}}
        return md.digest().joinToString(""){"%02x".format(it)}
    }
    @Suppress("DEPRECATION")
    private fun verify(file:File,update:Update){
        require(file.length() in 1..(512L*1024*1024))
        require(digest(file)==update.hash){"Checksum mismatch"}
        val info=activity.packageManager.getPackageArchiveInfo(file.absolutePath,0)?:error("Invalid APK")
        val code=if(Build.VERSION.SDK_INT>=28)info.longVersionCode else info.versionCode.toLong()
        require(info.packageName==activity.packageName&&code==update.code&&code>version()){"Package or version mismatch"}
        val installed=signatures(null)
        require(installed.isNotEmpty()&&update.signer in installed&&installed==signatures(file.absolutePath)){"Signing certificate mismatch"}
    }
    private fun download(update:Update){
        if(worker.isShutdown||!busy.compareAndSet(false,true))return
        selected=update;cancelled.set(false)
        state("Preparing update "+update.name+"…",null,showProgress=true,back="Cancel",backRun={cancelled.set(true);detail?.text="Cancelling…"})
        worker.execute{
            val tmp=File(directory,"download.tmp.apk")
            try{
                // Reuse an already verified private cached APK after permission or installer cancellation.
                val cached=apk.isFile&&runCatching{verify(apk,update)}.isSuccess
                if(!cached){
                    clearPending();apk.delete();tmp.delete()
                    val c=conn(update.url)
                    try{
                        require(c.responseCode==200){"Download failed"}
                        val total=c.contentLengthLong
                        require(total<=512L*1024*1024)
                        if(total>0)require(directory.usableSpace>total+16L*1024*1024){"Insufficient storage"}
                        var downloaded=0L;var last=-1;var lastUnknown=0L
                        c.inputStream.use{input->tmp.outputStream().use{out->val buf=ByteArray(65536);while(true){
                            if(cancelled.get()||Thread.currentThread().isInterrupted)error("Cancelled")
                            val n=input.read(buf);if(n<0)break
                            downloaded+=n;require(downloaded<=512L*1024*1024);out.write(buf,0,n)
                            val pct=if(total>0)(downloaded*100/total).toInt().coerceIn(0,100)else -1
                            if(pct!=last||(total<=0&&downloaded-lastUnknown>=1024*1024)){
                                last=pct;lastUnknown=downloaded;val size=android.text.format.Formatter.formatFileSize(activity,downloaded)
                                ui{if(!cancelled.get()){detail?.text="Downloading "+update.name+" • "+size+(if(pct>=0)" • $pct%" else "");progress?.isIndeterminate=pct<0;if(pct>=0)progress?.progress=pct}}
                            }
                        }}}
                        if(total>0)require(downloaded==total){"Incomplete download"}
                    }finally{c.disconnect()}
                    ui{if(!cancelled.get()){detail?.text="Verifying integrity and signature…";progress?.isIndeterminate=true}}
                    verify(tmp,update)
                    require(!cancelled.get()&&tmp.renameTo(apk))
                }
                if(cancelled.get())error("Cancelled")
                savePending(update)
                ui{if(!cancelled.get()){state("Update downloaded and verified. Ready to install.","Install now",{install()});installVerified()}}
            }catch(e:Exception){
                android.util.Log.w("DashX360Update","Update download failed",e)
                ui{state(if(cancelled.get())"Download cancelled." else "Update not installed: "+(e.message?:"download or verification failed"),"Retry",{download(update)})}
            }finally{tmp.delete();busy.set(false)}
        }
    }
    fun resumeInstaller(){
        if(worker.isShutdown)return
        if(pendingPermission||prefs.getBoolean("pending_permission",false)){
            pendingPermission=false
            prefs.edit().putBoolean("pending_permission",false).apply()
            val update=selected?:loadPending()
            if(update!=null){selected=update;install();return}
        }
        if(restoredOnce||restoring)return
        restoredOnce=true
        val update=loadPending()
        if(update==null){clearPending();return}
        if(!apk.isFile){clearPending();return}
        selected=update;restoring=true
        // Do not interrupt the setup/tutorial: the foreground check presents this on return.
        pendingNotice=update
        restoring=false
    }
    private fun install(){
        val update=selected?:loadPending()
        if(update==null||!apk.isFile){clearPending();state("Update file missing or expired.","Check again",{check(true)});return}
        if(worker.isShutdown||!busy.compareAndSet(false,true))return
        cancelled.set(false)
        state("Rechecking downloaded APK…",null,showProgress=true,back="Cancel",backRun={cancelled.set(true)})
        worker.execute{
            try{
                verify(apk,update);if(cancelled.get())return@execute
                savePending(update)
                ui{if(!cancelled.get())installVerified()}
            }catch(e:Exception){clearPending();ui{state("Update verification failed. Download again.","Download",{download(update)})}}
            finally{busy.set(false)}
        }
    }
    private fun installVerified(){
        val update=selected?:loadPending()?:return
        if(!apk.isFile){clearPending();state("Update file missing.","Check again",{check(true)});return}
        if(!foreground){pendingNotice=update;return}
        if(Build.VERSION.SDK_INT>=26&&!activity.packageManager.canRequestPackageInstalls()){
            state("Allow DashX360 to install apps once in Android settings. Your verified APK stays downloaded.","Allow installation",{
                pendingPermission=true;savePending(update,true)
                runCatching{activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.packageName)))}.onFailure{pendingPermission=false;savePending(update);state("Could not open Android permissions.","Try again",{install()})}
            })
            return
        }
        pendingPermission=false;savePending(update)
        state("Confirm the Android installation. With the same signature, your profile, games and saves remain. Android may close DashX360 to apply the update.","Install again",{install()})
        runCatching{
            val uri=FileProvider.getUriForFile(activity,activity.packageName+".updates",apk)
            activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure{state("Unable to open Android installer.","Try again",{install()})}
    }
}
