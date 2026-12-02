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
import android.media.SoundPool
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.ConcurrentHashMap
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
    private var recoveryMode=false
    private var bootEnd:(()->Unit)?=null
    private var startupHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private var dashboardForeground=false
    private var tutorialRequested=false
    private var resourcePromptOpen=false
    private var setupImport=false
    private var importProgress:android.app.ProgressDialog?=null
    @Volatile private var importCancelled=false
    private val entryUpdate=object:Runnable{
        override fun run(){
            if(!dashboardForeground||isFinishing||isDestroyed||recoveryMode||!::scene.isInitialized)return
            if(bootVideo!=null||scene.isLoading()){startupHandler.postDelayed(this,500);return}
            if(importing||resourcePromptOpen)return
            if(!prefs.getBoolean("setup_resources_v2",false)){
                if(File(artwork,"Boot/Boot Screen.mp4").isFile&&File(artwork,"Misc/disc-tray.png").isFile)prefs.edit().putBoolean("setup_resources_v2",true).apply()
                else{offerResources();return}
            }
            if(!prefs.getBoolean("tutorial_seen_v2",false)&&!tutorialRequested){tutorialRequested=true;startActivity(Intent(this@UpstreamActivity,TutorialActivity::class.java));return}
            updater.setForeground(true)
            runCatching{updater.resumeInstaller()}
            runCatching{updater.check(false)}.onFailure{reportFailure("update check",it)}
        }
    }
    private fun reportFailure(stage:String,error:Throwable){
        android.util.Log.e("DashX360",stage,error)
        runCatching { File(filesDir,"last-startup-error.txt").writeText(stage+"\n"+android.util.Log.getStackTraceString(error)) }
    }
    private fun showRecovery(stage:String,error:Throwable){
        reportFailure(stage,error)
        recoveryMode=true
        runCatching{bootVideo?.stopPlayback()};bootVideo=null;bootEnd=null
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(24,12,24,12);setBackgroundColor(0xFF3C4143.toInt())}
        panel.addView(TextView(this).apply{text="DashX360 recovery";textSize=24f;setTextColor(Color.WHITE)})
        panel.addView(TextView(this).apply{text=stage+": "+(error.message?:error.javaClass.simpleName);setTextColor(Color.WHITE);setMaxLines(5)})
        panel.addView(android.widget.Button(this).apply{text="Copy diagnostic";setOnClickListener{val cb=getSystemService(android.content.ClipboardManager::class.java);cb.setPrimaryClip(android.content.ClipData.newPlainText("DashX360",runCatching{File(filesDir,"last-startup-error.txt").readText()}.getOrDefault(error.toString())))}})
        panel.addView(android.widget.Button(this).apply{text="Retry dashboard (safe mode)";setOnClickListener{prefs.edit().putBoolean("startup_pending",true).apply();recreate()}})
        panel.addView(android.widget.Button(this).apply{text="Android settings";setOnClickListener{startActivity(Intent(Settings.ACTION_SETTINGS))}})
        setContentView(panel)
    }
    private val updater by lazy { ReleaseUpdater(this) }
    private val artwork by lazy { File(filesDir, "upstream-art") }
    private val prefs by lazy { getSharedPreferences("upstream", MODE_PRIVATE) }
    private val pickZip = 360
    private var importing = false
    private var bootVideo:VideoView?=null
    private var sound:MediaPlayer?=null
    private var pool:SoundPool?=null
    private val soundIds=mutableMapOf<String,Int>()
    private val readySounds=mutableSetOf<Int>()
    private val soundFiles=listOf("08. Page Left.mp3","09. Page Right.mp3","10. Select A.mp3","14. Back.mp3","tile-hover.wav","startup-after-loading.wav")
    private fun preloadSounds(){
        pool?.release();soundIds.clear();readySounds.clear()
        pool=SoundPool.Builder().setMaxStreams(3).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build().also{p->
            p.setOnLoadCompleteListener{_,id,status->if(status==0)readySounds.add(id)}
            soundFiles.forEach{n->val f=File(artwork,"Audio/Sounds/"+n);if(f.isFile)soundIds[n]=p.load(f.path,1)}
        }
    }
    private var installedCache:List<Installed>?=null
    private val io=Executors.newSingleThreadExecutor()
    private fun openUrl(url:String){runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show()}}
    private fun cloud(){startActivity(Intent(this,CloudActivity::class.java))}
    private fun marketplace(){startActivity(Intent(this,RecompMarketplaceActivity::class.java))}
    private fun avatars(){startActivity(Intent(this,AvatarActivity::class.java))}
    private fun account(){startActivity(Intent(this,XboxAccountActivity::class.java))}
    private fun xboxNetwork(){scene.openMenu("Xbox Live","official Xbox network / local dashboard",listOf(
        item("Connect Xbox account","Authorize your registered Microsoft app. XSTS/title access remains separate.",{if(XboxSession.authenticated())"Authorized" else "Not connected"}){external{account()}},
        item("Xbox Cloud Gaming","Sign in through the official cloud site."){external{cloud()}},
        item("Xbox profile","Open official Xbox profile in browser."){external{openUrl("https://account.xbox.com/")}},
        item("Local friends","Offline contacts, not Xbox Live presence."){friends()},
        item("3D avatar","Open the 360sona editor."){external{avatars()}},
        item("Service status","Official Xbox network status."){external{openUrl("https://support.xbox.com/xbox-live-status")}}
    ))}
    private fun gamingHub(){
        val entries=listOf(Installed("Xbox Cloud Gaming","dash:cloud",true),Installed("Xbox 360 Games","dash:emulator",true),Installed("Remote Play","dash:remote",true),Installed("My Games","dash:games",true),Installed("Recomp Marketplace","dash:recomp",true))
        scene.openLibrary("gaming",entries)
    }
    private fun emulator(){startActivity(Intent(this,DiscLibraryActivity::class.java))}
    private val awards by lazy{LocalAchievements(this)}
    private fun achievements(){
        awards.refreshLegacy()
        scene.openMenu("Achievements","local games",listOf(
            item("DashX360 Mobile","Local launcher achievements.",{awards.score().toString()+" G"}){achievementGrid()}
        ),"achievementGames")
    }
    private fun achievementGrid(){
        val entries=awards.awards.map{a->item(a.title,a.description,{a.points.toString()+" G"}){scene.invalidate()}}
        if(entries.isNotEmpty())scene.openMenu("Achievements","DashX360 Mobile",entries,"achievementGrid")
    }
    private fun announceUnlocked(items:List<LocalAchievements.Award>){
        if(items.isEmpty())return
        items.lastOrNull()?.let{AchievementNotice.show(this,it.title,it.points)}
    }
    private data class MenuEntry(val label:String,val description:String,val value:()->String={""},val action:()->Unit)
    private data class MetroMenu(val title:String,val subtitle:String,val entries:List<MenuEntry>,var selected:Int=0,val kind:String="standard")
    private fun item(label:String,description:String,value:()->String={""},action:()->Unit)=MenuEntry(label,description,value,action)
    private fun external(action:()->Unit){scene.closeMenus();action()}
    private fun themeMenu(){
        val names=listOf("Original Metro","Dark","Midnight","Xbox green")
        scene.openMenu("Themes","Personalize the dashboard",names.mapIndexed{i,name->item(name,"Apply this dashboard color scheme.",{if(prefs.getInt("theme",0)==i)"Active" else ""}){prefs.edit().putInt("theme",i).apply();scene.invalidate()}})
    }
    private fun displayMenu(){
        scene.openMenu("Display","Console settings",listOf(
            item("Full screen","Extend the background to fill the display without stretching the original layout.",{if(prefs.getBoolean("full",true))"Active" else ""}){prefs.edit().putBoolean("full",true).apply();scene.invalidate()},
            item("Original 16:9","Preserve the original Xbox 360 framing.",{if(!prefs.getBoolean("full",true))"Active" else ""}){prefs.edit().putBoolean("full",false).apply();scene.invalidate()}
        ))
    }
    private fun consoleSettings(){
        scene.openMenu("Console Settings","system settings",listOf(
            item("Getting started","Replay the first-run touch and controller tutorial."){external{startActivity(Intent(this,TutorialActivity::class.java))}},
            item("System information","View hardware, storage and account readiness."){systemInfo()},
            item("Display","Screen framing and full-screen mode.",{if(prefs.getBoolean("full",true))"Full screen" else "16:9"}){displayMenu()},
            item("Themes","Choose the original dashboard or another color scheme."){themeMenu()},
            item("Audio","Enable original dashboard navigation and selection sounds.",{if(prefs.getBoolean("sounds",true))"On" else "Off"}){prefs.edit().putBoolean("sounds",!prefs.getBoolean("sounds",true)).apply();scene.invalidate()},
            item("Profile","Edit your local gamertag, gamer picture and personal information."){profile()},
            item("Avatar Editor","Open the classic 3D avatar editor."){external{avatars()}},
            item("Xbox Live","Open official Xbox network services."){xboxNetwork()},
            item("Controllers","Pair a Bluetooth controller or connect a USB gamepad."){external{startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))}},
            item("Network","Manage Wi-Fi and network connections."){external{startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))}},
            item("Storage & resources","Import the original dashboard artwork, audio and boot video."){artworkDialog()},
            item("Startup","Replay the original Xbox 360 startup sequence."){external{boot()}},
            item("Gaming","Open the cloud gaming and Xbox 360 disc library."){external{gamingHub()}},
            item("Manage My Games","Select apps for the game library."){external{manageGames()}},
            item("Achievements","View your local achievements and Gamerscore."){achievements()},
            item("Backup & restore","Export local profile and saves before signing migration."){external{startActivity(Intent(this,BackupActivity::class.java))}},
            item("System Update","Check, download and install updates inside DashX360.",{packageManager.getPackageInfo(packageName,0).versionName?:""}){external{updater.check(true)}},
            item("Automatic update checks","Notify when a compatible or newer release is available.",{if(updater.autoEnabled())"On" else "Off"}){updater.toggleAuto();scene.invalidate()},
            item("Update signing certificate","Copy installed signing fingerprint for update diagnosis."){getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("DashX360 signing",updater.certificate()));Toast.makeText(this,"Signing fingerprint copied",Toast.LENGTH_SHORT).show()},
            item("Android settings","Open device settings when a system feature requires it."){external{startActivity(Intent(Settings.ACTION_SETTINGS))}}
        ))
    }
    private fun systemInfo(){
        val h=HardwareProbe.inspect(this);val fmt=android.text.format.Formatter.formatFileSize(this,filesDir.usableSpace)
        scene.openMenu("System information","DashX360",listOf(
            item("Version",packageManager.getPackageInfo(packageName,0).versionName.orEmpty()){},
            item("Device",Build.MANUFACTURER+" "+Build.MODEL){},
            item("Processor",h.soc){},item("Graphics",h.gpu+" • Vulkan "+if(h.vulkan)"detected" else "not detected"){},
            item("Memory",h.ramMiB.toString()+" MiB total • "+h.availableMiB+" MiB available"){},
            item("Storage",fmt+" free in app storage"){},
            item("Native core",if(runCatching{Class.forName("xendroid.compose.Emulator");true}.getOrDefault(false))"Included" else "Not detected"){},
            item("Copy system report","Copy non-secret hardware diagnostics."){getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("DashX360 diagnostics",h.json().toString(2)));Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show()},
            item("Back","Return to settings."){scene.backMenu()}
        ))
    }
    private fun findApp(vararg terms:String){
        val list=installed().filter{a->terms.any{a.name.contains(it,true)||a.pkg.contains(it,true)}}
        if(list.isEmpty()){
            val query=terms.firstOrNull().orEmpty()
            scene.openMenu("Find app","No matching installed application",listOf(item("Search Play Store","Find a compatible app in the official store."){external{openUrl("https://play.google.com/store/search?c=apps&q="+Uri.encode(query))}},item("My Apps","Browse installed applications."){external{library("apps")}},item("Back","Return to dashboard."){scene.backMenu()}))
            return
        }
        if(list.size==1)launch(list[0].pkg)else scene.openLibrary("apps",list)
    }
    private var pendingCover:String?=null
    private val coverRequest=361
    private val upstreamZip="https://codeload.github.com/ZivvoZ/dashx360/zip/7d92705cf2131e6159120cfa5ae10736ddfabf68"
    private fun playSound(name:String){
        if(recoveryMode||!runCatching{prefs.getBoolean("sounds",true)}.getOrDefault(true))return
        if(name=="14. Back.mp3"){MetroAudio.back(this);return}
        val id=soundIds[name] ?: return
        if(id in readySounds)runCatching{pool?.play(id,.75f,.75f,1,0,1f)}
    }
    private fun boot(){
        if(recoveryMode){scene.startLoading();return}
        if(bootVideo!=null)return
        val videoFile=File(artwork,"Boot/Boot Screen.mp4")
        if(!videoFile.isFile){scene.startLoading();return}
        val root=FrameLayout(this)
        (scene.parent as? android.view.ViewGroup)?.removeView(scene)
        root.addView(scene,FrameLayout.LayoutParams(-1,-1))
        scene.visibility=View.INVISIBLE
        val video=object:VideoView(this){
            override fun onMeasure(w:Int,h:Int){setMeasuredDimension(View.MeasureSpec.getSize(w),View.MeasureSpec.getSize(h))}
        }
        root.clipChildren=true
        root.addView(video,FrameLayout.LayoutParams(-1,-1,Gravity.CENTER))
        root.setBackgroundColor(Color.WHITE)
        setContentView(root)
        bootVideo=video
        var ended=false
        fun end(){
            if(ended)return
            ended=true;runCatching{video.stopPlayback()};root.removeView(video);scene.visibility=View.VISIBLE;bootVideo=null;bootEnd=null
            scene.requestFocus();scene.startLoading()
        }
        bootEnd={end()}
        video.setOnCompletionListener{end()}
        video.setOnErrorListener{_,_,_->end();true}
        video.setOnPreparedListener{player->
            runCatching{
                val vw=player.videoWidth;val vh=player.videoHeight
                if(root.width>0&&root.height>0&&vw>0&&vh>0){
                    val k=maxOf(root.width/vw.toFloat(),root.height/vh.toFloat())
                    video.layoutParams=FrameLayout.LayoutParams(kotlin.math.ceil(vw*k).toInt(),kotlin.math.ceil(vh*k).toInt(),Gravity.CENTER)
                }
                video.start()
            }.onFailure{e->reportFailure("boot playback",e);end()}
        }
        runCatching{video.setVideoPath(videoFile.path)}.onFailure{reportFailure("boot video",it);end();return}
        video.setOnTouchListener{_,e->if(e.action==MotionEvent.ACTION_UP)end();true}
        video.postDelayed({if(!ended && !video.isPlaying)end()},5000)
        video.postDelayed({if(!ended)end()},30000)
    }
    override fun dispatchKeyEvent(event:KeyEvent):Boolean{
        if(bootVideo!=null && event.action==KeyEvent.ACTION_DOWN){
            bootEnd?.invoke();return true
        }
        return super.dispatchKeyEvent(event)
    }
    private fun continueSetup(){prefs.edit().putBoolean("setup_resources_v2",true).apply();resourcePromptOpen=false;setupImport=false;startupHandler.removeCallbacks(entryUpdate);startupHandler.postDelayed(entryUpdate,250)}
    private fun offerResources(){
        if(resourcePromptOpen||isFinishing||isDestroyed)return
        resourcePromptOpen=true
        val pt=java.util.Locale.getDefault().language=="pt"
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(30,22,30,18);setBackgroundColor(0xff3b4446.toInt())}
        fun text(s:String,size:Float,color:Int=Color.WHITE){root.addView(TextView(this).apply{this.text=s;textSize=size;setTextColor(color);setPadding(0,5,0,12)})}
        text("DashX360  /  "+if(pt)"Configuração inicial" else "Initial setup",25f)
        text(if(pt)"Deseja baixar os recursos visuais e sonoros do dashboard?" else "Download the dashboard artwork and sounds?",22f)
        text(if(pt)"Ícones, imagens, sons de navegação e animação de inicialização. Download opcional do projeto original. Use Wi-Fi; o tamanho final varia." else "Icons, images, navigation sounds and startup animation. Optional download from the original project. Wi-Fi recommended; final size varies.",16f,0xffcbd6d7.toInt())
        val dlg=AlertDialog.Builder(this).setView(root).setCancelable(false).create()
        fun button(label:String,green:Boolean,action:()->Unit){root.addView(android.widget.Button(this).apply{this.text=label;isAllCaps=false;setTextColor(Color.WHITE);setBackgroundTintList(android.content.res.ColorStateList.valueOf(if(green)0xff028d02.toInt()else 0xff596264.toInt()));setOnClickListener{dlg.dismiss();action()}})}
        button(if(pt)"Baixar recursos" else "Download resources",true){setupImport=true;resourcePromptOpen=false;downloadArtwork()}
        button(if(pt)"Continuar sem baixar" else "Continue without download",false){continueSetup()}
        dlg.show()
    }
    private fun artworkDialog(){
        scene.openMenu("Storage & Resources","original dashboard content",listOf(
            item("Download original assets","Download the pinned original artwork, sounds and startup video for local use. Wi-Fi recommended.",{if(File(artwork,"Boot/Boot Screen.mp4").isFile)"Installed" else "Not installed"}){external{downloadArtwork()}},
            item("Import ZIP","Select your own original DashX360 source archive from device storage."){external{chooseZip()}},
            item("Back","Return without changing resources."){scene.backMenu()}
        ))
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
        recoveryMode=runCatching{prefs.getBoolean("startup_pending",false)}.getOrDefault(false)
        prefs.edit().putBoolean("startup_pending",true).commit()
        try {
            runCatching{immersive()}.onFailure{reportFailure("immersive",it)}
            val data=assets.open("upstream/metro.json").bufferedReader().use{JSONObject(it.readText())}
            awards.refreshLegacy()
            scene=MetroScene(data)
            setContentView(scene)
            scene.requestFocus()
            // Let the first dashboard frame complete before optional media or network work.
            scene.postDelayed({
                if(isFinishing||isDestroyed)return@postDelayed
                if(!recoveryMode){
                    runCatching{preloadSounds()}.onFailure{reportFailure("audio initialization",it)}
                    runCatching{boot()}.onFailure{reportFailure("boot initialization",it);scene.startLoading()}
                }
                else Toast.makeText(this,"Safe startup: optional boot media skipped",Toast.LENGTH_LONG).show()
            },400)

            // Original media is opt-in in Settings; do not overlap first-run tutorial.
        }catch(e:Exception){showRecovery("dashboard initialization",e)}
    }
    override fun onDestroy(){importCancelled=true;runCatching{importProgress?.dismiss()};startupHandler.removeCallbacksAndMessages(null);runCatching{updater.close()};runCatching{bootVideo?.stopPlayback()};runCatching{pool?.release()};pool=null;runCatching{sound?.release()};sound=null;io.shutdownNow();super.onDestroy()}
    override fun onBackPressed(){if(::scene.isInitialized)scene.onKeyDown(KeyEvent.KEYCODE_BACK,KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK)) else super.onBackPressed()}
    private fun immersive() {
        if(Build.VERSION.SDK_INT>=28){val lp=window.attributes;lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;window.attributes=lp}
        if(Build.VERSION.SDK_INT>=30){window.setDecorFitsSystemWindows(false);window.insetsController?.apply{hide(WindowInsets.Type.systemBars());systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE}}
        else window.decorView.systemUiVisibility = 5894
    }
    override fun onResume(){super.onResume();dashboardForeground=true;runCatching{immersive()};installedCache=null;if(::scene.isInitialized){awards.refreshLegacy();scene.clearArtwork();scene.requestFocus();startupHandler.removeCallbacks(entryUpdate);startupHandler.postDelayed(entryUpdate,1800)}}
    override fun onPause(){dashboardForeground=false;startupHandler.removeCallbacks(entryUpdate);runCatching{updater.setForeground(false)};super.onPause()}
    override fun onWindowFocusChanged(hasFocus:Boolean){super.onWindowFocusChanged(hasFocus);if(hasFocus)runCatching{immersive()}}
    private fun chooseZip(){
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
            addCategory(Intent.CATEGORY_OPENABLE); type="*/*"
        },pickZip)
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data)
        val uri=data?.data ?: return
        if(result!=RESULT_OK)return
        if(request==362){
            val ok=runCatching{val out=File(filesDir,"profile-picture.img");val tmp=File(filesDir,"profile-picture.tmp");try{contentResolver.openInputStream(uri)!!.use{input->tmp.outputStream().use{dest->val bytes=ByteArray(32768);var total=0L;while(true){val n=input.read(bytes);if(n<0)break;total+=n;require(total<=8L*1024*1024);dest.write(bytes,0,n)}}};val o=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(tmp.path,o);require(o.outWidth>0&&o.outHeight>0);require(tmp.renameTo(out))}finally{tmp.delete()}}.isSuccess
            scene.clearArtwork();if(!ok)Toast.makeText(this,"Invalid image",Toast.LENGTH_SHORT).show();return
        }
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
        importing=true;importCancelled=false
        val initialSetup=setupImport
        val progress=android.app.ProgressDialog(this).apply{setTitle("Dashboard resources");setMessage("Preparing artwork and sounds…");setProgressStyle(android.app.ProgressDialog.STYLE_SPINNER);setCancelable(false);setButton(android.content.DialogInterface.BUTTON_NEGATIVE,"Cancel"){_,_->importCancelled=true};show()}
        importProgress=progress
        Thread {
            val tmp=File(filesDir,"upstream-art-staging")
            val old=File(filesDir,"upstream-art-backup")
            val ok=runCatching {
                require(filesDir.usableSpace>320L*1024*1024){"Insufficient storage"}
                tmp.deleteRecursively(); tmp.mkdirs()
                var total=0L; var count=0
                open().use { input ->
                    ZipInputStream(input).use { zip ->
                        while(true){
                            if(importCancelled)error("Cancelled")
                            val entry=zip.nextEntry ?: break
                            val path=entry.name.substringAfter("Assets/","")
                            if(!entry.isDirectory && path.isNotEmpty() && !path.contains('\\') &&
                                path.split('/').none { it==".." || it=="." } &&
                                path.substringAfterLast('.').lowercase() in setOf("png","jpg","jpeg","webp","bmp","wav","mp3","mp4","ttf","otf")){
                                val out=File(tmp,path)
                                require(out.canonicalPath.startsWith(tmp.canonicalPath+File.separator))
                                require(++count <= 4000)
                                if(count%20==0){val n=count;runOnUiThread{if(!isDestroyed&&progress.isShowing)progress.setMessage("Imported "+n+" resources…")}}
                                out.parentFile?.mkdirs()
                                out.outputStream().use { dest ->
                                    val buffer=ByteArray(32768); var size=0L
                                    while(true){
                                        if(importCancelled)error("Cancelled")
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
                require(!importCancelled)
                require(File(tmp,"Boot/Boot Screen.mp4").isFile && File(tmp,"Misc/disc-tray.png").isFile && count>20)
                old.deleteRecursively()
                if(artwork.exists()) require(artwork.renameTo(old))
                if(!tmp.renameTo(artwork)){old.renameTo(artwork); error("Cannot install artwork")}
                old.deleteRecursively()
            }.isSuccess
            tmp.deleteRecursively()
            runOnUiThread {
                importing=false;importProgress=null
                if(!isFinishing&&!isDestroyed&&progress.isShowing)progress.dismiss()
                if(!isFinishing&&!isDestroyed && ::scene.isInitialized) {
                    scene.clearArtwork()
                    Toast.makeText(this,if(ok)"Original icons, sounds and boot installed" else "Import failed. Check connection or ZIP.",Toast.LENGTH_LONG).show()
                    if(ok){preloadSounds();if(initialSetup){continueSetup();boot()}else boot()}
                    else if(initialSetup){setupImport=false;resourcePromptOpen=true;AlertDialog.Builder(this).setTitle("Resources not installed").setMessage("Download cancelled or failed. Your existing files are unchanged.").setCancelable(false).setPositiveButton("Retry"){_,_->resourcePromptOpen=false;setupImport=true;downloadArtwork()}.setNegativeButton("Continue to tutorial"){_,_->continueSetup()}.show()}
                }
            }
        }.start()
    }
    private fun installed():List<Installed>{
        installedCache?.let{return it}
        val pm=packageManager
        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent,0).filter{it.activityInfo.packageName!=packageName}
            .map{
                val a=it.activityInfo.applicationInfo
                Installed(it.loadLabel(pm).toString(),it.activityInfo.packageName,
                    (a.flags and ApplicationInfo.FLAG_IS_GAME)!=0 ||
                    (android.os.Build.VERSION.SDK_INT>=26 && a.category==ApplicationInfo.CATEGORY_GAME) ||
                    listOf("retroarch","ppsspp","dolphin","aethersx2","nether","citra","drastic","emulator").any{key->a.packageName.contains(key,true)})
            }.distinctBy{it.pkg}.sortedBy{it.name.lowercase()}.also{installedCache=it}
    }
    private fun launch(pkg:String){
        when(pkg){"dash:manage-games"->{manageGames();return};"dash:recomp"->{marketplace();return};"dash:cloud"->{cloud();return};"dash:emulator"->{emulator();return};"dash:remote"->{startActivity(Intent(this,CloudActivity::class.java).putExtra("remote",true));return};"dash:games"->{library("games");return}}
        val i=packageManager.getLaunchIntentForPackage(pkg)
        if(i==null){Toast.makeText(this,"App unavailable",Toast.LENGTH_SHORT).show();return}
        runCatching{startActivity(i)}.onSuccess {
            val recent=readList("recent").filter{it!=pkg}
            prefs.edit().putString("recent",JSONArray(listOf(pkg)+recent.take(39)).toString()).putString("played",JSONArray((readList("played")+pkg).distinct()).toString()).apply()
            announceUnlocked(awards.refreshLegacy())
        }.onFailure{Toast.makeText(this,"Cannot launch app",Toast.LENGTH_SHORT).show()}
    }
    private fun readList(key:String):List<String>{
        return runCatching{val a=JSONArray(prefs.getString(key,"[]") ?: "[]");(0 until a.length()).mapNotNull{a.optString(it,"").takeIf{v->v.isNotBlank()}}}.getOrDefault(emptyList())
    }
    private fun library(mode:String){
        val all=installed()
        val list=when(mode){
            "games"->all.filter{ManualLibrary.contains(this,it.pkg)}.map{it.copy(game=true)}.let{items->when(prefs.getString("game_sort","az")){"za"->items.reversed();"recent"->items.sortedBy{readList("recent").indexOf(it.pkg).let{n->if(n<0)Int.MAX_VALUE else n}};"pinned"->items.sortedBy{it.pkg !in readList("pins")};else->items}}+Installed("Manage My Games","dash:manage-games",true)
            "pins","recent"->readList(mode).mapNotNull{p->all.find{it.pkg==p}}
            else->all
        }
        scene.openLibrary(mode,list)
    }
    private fun manageGames(query:String=""){
        val all=installed().filter{query.isBlank()||it.name.contains(query,true)||it.pkg.contains(query,true)}
        val entries=mutableListOf(item("Search applications","Find a game or app to add."){metroInput("Find game","Name or package",query){q->scene.backMenu();manageGames(q)}},
            item("My Games","Return to your manually selected collection."){external{library("games")}})
        all.forEach{app->entries.add(item(app.name,"Select to add or remove only from My Games. Installed application and data stay intact.",
            {if(ManualLibrary.contains(this,app.pkg))"Added" else "Not added"}){ManualLibrary.toggle(this,app.pkg);scene.invalidate()})}
        scene.openMenu("Manage My Games","choose your installed games",entries)
    }
    private fun pins(){
        val all=installed()
        val entries=all.map{app->item(app.name,"Toggle whether this application appears in My Pins.",{if(app.pkg in readList("pins"))"Pinned" else ""}){
            val current=readList("pins").toMutableSet()
            if(!current.add(app.pkg))current.remove(app.pkg)
            prefs.edit().putString("pins",JSONArray(current.toList()).toString()).apply()
            announceUnlocked(awards.refreshLegacy());scene.invalidate()
        }}
        scene.openMenu("My Pins","select your favorites",entries.ifEmpty{listOf(item("Back","No launchable apps found."){scene.backMenu()})})
    }
    private fun metroInput(title:String,hint:String,initial:String="",onSave:(String)->Unit){
        val field=EditText(this).apply{setSingleLine(true);this.hint=hint;setText(initial);setTextColor(Color.WHITE);setHintTextColor(0xFFCCCCCC.toInt());setPadding(20,12,20,12)}
        val container=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,18,24,18);setBackgroundColor(0xFF3C4143.toInt())}
        val heading=TextView(this).apply{text=title;textSize=25f;setTextColor(Color.WHITE);typeface=Typeface.create("sans-serif-light",Typeface.NORMAL)}
        container.addView(heading);container.addView(field,LinearLayout.LayoutParams(-1,-2))
        val row=LinearLayout(this)
        val dlg=AlertDialog.Builder(this).setView(container).create()
        fun button(label:String,action:()->Unit){row.addView(android.widget.Button(this).apply{text=label;isAllCaps=false;setTextColor(Color.WHITE);backgroundTintList=android.content.res.ColorStateList.valueOf(0xFF028D02.toInt());setOnClickListener{action()}},LinearLayout.LayoutParams(0,-2,1f))}
        button("OK"){val value=field.text.toString().trim();dlg.dismiss();onSave(value)}
        button("Back"){dlg.dismiss()}
        container.addView(row)
        dlg.show()
        field.requestFocus()
    }
    private fun search(){
        metroInput("Search","Search installed apps"){query->
            val found=installed().filter{it.name.contains(query,true)}
            val entries=found.map{app->item(app.name,if(app.game)"Android game" else "Android application"){external{launch(app.pkg)}}}
            scene.openMenu("Search results",query.ifBlank{"all applications"},entries.ifEmpty{listOf(item("Search again","No matching apps were found."){scene.backMenu();search()})})
        }
    }
    private fun profile(){
        scene.openMenu("Profile","local gamer profile",listOf(
            item("View Games","View local achievement progress."){achievements()},
            item("Edit Profile","Change gamertag, motto, name, location, bio and gamer picture."){editProfileMenu()},
            item("View Rep","Xbox network reputation is unavailable offline."){scene.openMenu("Reputation","local profile",listOf(item("Not connected","Xbox network reputation is not available offline."){scene.backMenu()}))},
            item("Game Defaults","Choose local preferences for individual discs."){external{emulator()}},
            item("Xbox Live","Official Xbox account and online services."){xboxNetwork()},
            item("Customize Avatar","Open the 360sona classic 3D avatar editor."){external{avatars()}},
            item("Account Security","Manage Android device security."){external{startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))}},
            item("Manage Exercise Info","Online exercise information is unsupported."){scene.openMenu("Exercise Info","local profile",listOf(item("Unavailable","No exercise service is connected."){scene.backMenu()}))}
        ),"profile")
    }
    private fun editProfileMenu(){
        val fields=listOf("gamertag" to "Gamertag","motto" to "Motto","name" to "Name","location" to "Location","description" to "Bio")
        val entries=fields.map{(key,label)->item(label,"Edit your local "+label.lowercase()+".",{prefs.getString(key,if(key=="gamertag")"Player One" else "")?.take(24)?:""}){
            metroInput(label,label,prefs.getString(key,if(key=="gamertag")"Player One" else "")?:""){value->
                prefs.edit().putString(key,value.take(if(key=="description")240 else 48).ifBlank{if(key=="gamertag")"Player One" else ""}).apply();scene.invalidate()
            }
        }}+listOf(item("Gamer Picture","Choose a picture from your device."){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE)},362)})
        scene.openMenu("Edit Profile","profile",entries)
    }
    private fun gamerScore():Int = awards.score()
    private fun friends(){
        val entries=mutableListOf<MenuEntry>()
        entries.add(item("Add local contact","Save a gamertag in your offline contacts."){
            metroInput("Add contact","Gamertag"){value->
                if(value.isNotBlank()){
                    prefs.edit().putString("localFriends",JSONArray((readList("localFriends")+value.take(48)).distinct()).toString()).apply()
                    scene.backMenu();friends()
                }
            }
        })
        readList("localFriends").forEach{contact->
            entries.add(item(contact,"Local contact. Xbox network presence is not connected.",{"Local"}){
                val remove=item("Remove contact","Remove this gamertag from the local list."){
                    val keep=item("Keep contact","Return without deleting."){scene.backMenu()}
                    val confirm=item("Remove","Delete only this local contact."){
                        prefs.edit().putString("localFriends",JSONArray(readList("localFriends").filter{it!=contact}).toString()).apply()
                        scene.backMenu();scene.backMenu();scene.backMenu();friends()
                    }
                    scene.openMenu("Remove contact?","friends",listOf(keep,confirm))
                }
                scene.openMenu(contact,"friends",listOf(remove))
            })
        }
        scene.openMenu("Friends","local contacts",entries)
    }
    private fun guide(){scene.toggleGuide()}
    private fun guideAction(key:String){
        scene.hideGuide()
        when(key){
            "home"->scene.goHome()
            "profile"->profile()
            "friends"->friends()
            "achievements"->achievements()
            "games"->library("games")
            "apps"->library("apps")
            "pins"->library("pins")
            "recent"->library("recent")
            "gaming"->gamingHub()
            "music"->findApp("music","spotify","audio")
            "video"->findApp("video","youtube","vlc")
            "settings"->consoleSettings()
            "themes"->themeMenu()
            "updates"->updater.check(true)
            "marketplace"->marketplace()
            "avatar"->avatars()
            "signin"->xboxNetwork()
            "messages","party"->scene.openMenu(when(key){"messages"->"Messages";"party"->"Party";else->"Sign In / Out"},"Xbox services",listOf(item("Xbox network","Official account, messages and party are not connected to the local dashboard.",{"Offline"}){external{openUrl("https://www.xbox.com/pt-BR/")}},item("Back","Return to dashboard."){scene.backMenu()}))
        }
    }
    private fun action(id:String){
        playSound("10. Select A.mp3")
        val key=id.lowercase(java.util.Locale.ROOT)
        when {
            key=="home.pins"->library("pins")
            key=="home.recent"||key=="music.recent"||key=="video.recent"->library("recent")
            key=="home.open-tray"->startActivity(Intent(this,DiscLibraryActivity::class.java).putExtra("tray",true))
            key=="games.mygames"||key.contains("openmygames")->library("games")
            key=="apps.myapps"||key.contains("openmyapps")->library("apps")
            key.contains("profile")->profile()
            key.contains("search")->search()
            key.contains("theme")->themeMenu()
            key.contains("settings")->consoleSettings()
            key.contains("friends")->friends()
            key.contains("sign")->xboxNetwork()
            key.contains("shutdown")->finish()
            key=="games.marketplace"->marketplace()
            key=="apps.browse"->openUrl("https://play.google.com/store/apps")
            key=="video.marketplace"->openUrl("https://play.google.com/store/movies")
            key=="music.marketplace"->openUrl("https://play.google.com/store/search?c=apps&q=music")
            key=="home.kinect"->scene.openMenu("Kinect","Not supported by Android hardware",listOf(item("Xbox 360 games","Browse your disc library."){external{emulator()}},item("Back","Return."){scene.backMenu()}))
            key.contains("youtube")->findApp("youtube")
            key.contains("netflix")->findApp("netflix")
            key.contains("hbogo")->findApp("max","hbo")
            key.contains("hulu")->findApp("hulu")
            key.contains("espn")||key.contains("sports")->findApp("espn")
            key.startsWith("music.")||key=="home.maroon5"->findApp("music","spotify","audio")
            key.startsWith("video.")||key=="home.dexter"->findApp("youtube","netflix","video","vlc","max")
            key.contains("minecraft")->findApp("minecraft")
            key.contains("halo")||key.contains("forza")||key.contains("blackops")->gamingHub()
            else->scene.openMenu("Dashboard content","Original service may be unavailable",listOf(item("Xbox Gaming","Browse supported gaming services."){external{gamingHub()}},item("My Apps","Browse your Android apps."){external{library("apps")}},item("Back","Return."){scene.backMenu()}))
        }
    }

    private inner class MetroScene(private val data:JSONObject):View(this@UpstreamActivity){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val headers=data.getJSONArray("headers")
        private val tabs=data.getJSONObject("tabs")
        private val bitmaps=object:android.util.LruCache<String,Bitmap>(minOf(64*1024*1024,(Runtime.getRuntime().maxMemory()/7).toInt().coerceAtLeast(16*1024*1024))){
            override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
        }
        private var tab=1
        private var selected=0
        private var scale=1f;private var ox=0f;private var oy=0f
        private var downX=0f
        private var downY=0f
        private val menus=mutableListOf<MetroMenu>()
        private val menuVisible get()=menus.isNotEmpty()
        fun openMenu(title:String,subtitle:String,entries:List<MenuEntry>,kind:String="standard"){
            if(entries.isEmpty())return
            guideOpen=false
            menus.add(MetroMenu(title,subtitle,entries,kind=kind))
            requestFocus();invalidate()
        }
        fun closeMenus(){menus.clear();invalidate();requestFocus()}
        fun backMenu(){if(menus.isNotEmpty()){menus.removeAt(menus.lastIndex);playSound("14. Back.mp3");invalidate()}}
        private fun menuMove(delta:Int){val m=menus.lastOrNull()?:return;val i=(m.selected+delta).coerceIn(0,m.entries.lastIndex);if(i!=m.selected){m.selected=i;playSound("tile-hover.wav");invalidate()}}
        private fun menuSelect(){val m=menus.lastOrNull()?:return;playSound("10. Select A.mp3");runCatching{m.entries[m.selected].action()}.onFailure{Toast.makeText(this@UpstreamActivity,it.message?:"Action unavailable",Toast.LENGTH_SHORT).show()};invalidate()}
        private fun wrapMenu(c:Canvas,message:String,x:Float,y:Float,size:Float,maxWidth:Float,color:Int){
            paint.textSize=size;paint.typeface=typeface
            var line="";var yy=y
            for(word in message.split(" ")){
                val next=if(line.isEmpty())word else "$line $word"
                if(line.isNotEmpty()&&paint.measureText(next)>maxWidth){text(c,line,x,yy,size,color);yy+=size*1.35f;line=word}else line=next
            }
            if(line.isNotEmpty())text(c,line,x,yy,size,color)
        }
        private fun drawMenu(c:Canvas){
            val m=menus.lastOrNull()?:return
            if(m.kind!="standard"){drawPlayer(c,m);return}
            val start=(m.selected-3).coerceAtLeast(0).coerceAtMost((m.entries.size-7).coerceAtLeast(0))
            paint.style=Paint.Style.FILL
            paint.shader=LinearGradient(0f,0f,0f,720f,intArrayOf(0xFF3C4143.toInt(),0xFF666B6D.toInt(),0xFFC7C9C8.toInt()),floatArrayOf(0f,.45f,1f),Shader.TileMode.CLAMP)
            c.drawRect(-ox/scale,-oy/scale,(width-ox)/scale,(height-oy)/scale,paint);paint.shader=null
            text(c,m.subtitle,172f,88f,25f,0xBFFFFFFF.toInt())
            text(c,m.title,172f,143f,43f)
            val left=172f;val right=724f;val top=181f;val row=60f
            paint.color=0xFFDBE0E0.toInt();c.drawRect(left,top,right,top+7*row,paint)
            paint.color=0xFFE9EDED.toInt();c.drawRect(766f,top,1100f,top+7*row,paint)
            for(i in start until minOf(start+7,m.entries.size)){
                val entry=m.entries[i];val y=top+(i-start)*row
                paint.color=if(i==m.selected)0xFF028D02.toInt() else 0xFFE0E5E5.toInt();c.drawRect(left,y,right,y+row-2,paint)
                val fg=if(i==m.selected)Color.WHITE else 0xFF363C3D.toInt()
                val v=runCatching{entry.value()}.getOrDefault("")
                paint.textSize=19f;paint.typeface=typeface;val valueWidth=if(v.isEmpty())0f else paint.measureText(v)+20f
                paint.textSize=25f;val available=right-left-56f-valueWidth
                val label=if(paint.measureText(entry.label)<=available)entry.label else entry.label.take(paint.breakText(entry.label,true,(available-25f).coerceAtLeast(20f),null))+"…"
                text(c,label,left+20,y+37,25f,fg)
                if(v.isNotEmpty()){paint.textSize=19f;val tw=paint.measureText(v);text(c,v,right-22-tw,y+37,19f,fg)}
            }
            if(m.entries.size>7){
                paint.color=0x55FFFFFF;c.drawRoundRect(739f,top,745f,top+7*row,3f,3f,paint)
                val h=7*row*7/m.entries.size;val pos=(7*row-h)*start/(m.entries.size-7)
                paint.color=0xCCFFFFFF.toInt();c.drawRoundRect(739f,top+pos,745f,top+pos+h,3f,3f,paint)
            }
            val selected=m.entries[m.selected]
            paint.color=0xFF028D02.toInt();c.drawRect(766f,top,1100f,top+4,paint)
            wrapMenu(c,selected.label,780f,top+55,29f,293f,0xFF333638.toInt())
            wrapMenu(c,selected.description,780f,top+132,22f,288f,0xFF505859.toInt())
            text(c,(m.selected+1).toString()+" / "+m.entries.size,780f,top+385,18f,0xFF666D6E.toInt())
            footer(c,listOf(Triple("A","Select",0xFF6CB344.toInt()),Triple("B","Back",0xFFD73A3A.toInt())),172f,674f)
        }
        // MainWindow.xaml ProfileEditorOverlay and GuideWindow.xaml AchievementsOverlay.
        private fun fillRect(c:Canvas,l:Float,t:Float,r:Float,b:Float,color:Int){paint.shader=null;paint.style=Paint.Style.FILL;paint.color=color;c.drawRect(l,t,r,b,paint)}
        private fun rightText(c:Canvas,value:String,x:Float,y:Float,size:Float,color:Int=Color.WHITE){paint.textSize=size;paint.typeface=typeface;text(c,value,x-paint.measureText(value),y,size,color)}
        private fun gamerPicture(c:Canvas,r:RectF){
            fillRect(c,r.left,r.top,r.right,r.bottom,0xFFD7DDDF.toInt())
            val b=bitmap("profile:local")?:bitmap("Assets/Profile/profilepicture.jpg")
            if(b!=null){paint.color=Color.WHITE;c.drawBitmap(b,null,r,paint)}
        }
        private fun playerHeader(c:Canvas,title:String){
            text(c,title,226f,79f,23f)
            gamerPicture(c,RectF(616f,42f,664f,90f))
            rightText(c,java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault()).format(java.util.Date()),1044f,79f,22f)
        }
        private fun playerFooter(c:Canvas){footer(c,listOf(Triple("A","Select",0xFF6CB344.toInt()),Triple("B","Back",0xFFD73A3A.toInt())),138f,674f)}
        private fun drawPlayer(c:Canvas,m:MetroMenu){
            paint.style=Paint.Style.FILL
            paint.shader=LinearGradient(0f,0f,0f,720f,intArrayOf(0xFF171A1B.toInt(),0xFF33383A.toInt()),null,Shader.TileMode.CLAMP)
            c.drawRect(-ox/scale,-oy/scale,(width-ox)/scale,(height-oy)/scale,paint);paint.shader=null
            playerHeader(c,m.title)
            val dark=0xFF252A2E.toInt()
            if(m.kind=="profile"){
                val l=200f;val t=109f;val middle=640f;val bottom=635f
                fillRect(c,l,t,middle,bottom,0xFFF4F6F5.toInt())
                fillRect(c,middle,t,1080f,bottom,0xFF646C70.toInt())
                m.entries.forEachIndexed{i,entry->
                    val y=t+i*60
                    fillRect(c,l,y,middle,y+59,if(i==m.selected)0xFF028D02.toInt() else 0xFFF4F6F5.toInt())
                    text(c,entry.label,l+18,y+37,23f,if(i==m.selected)Color.WHITE else dark)
                    if(i!=m.selected)fillRect(c,l,y+59,middle,y+60,0xFFD4DADA.toInt())
                }
                fillRect(c,654f,123f,1066f,251f,0xFFF8F8F8.toInt())
                fillRect(c,654f,123f,1066f,161f,0xFFFF7A00.toInt())
                val tag=prefs.getString("gamertag","Player One")?:"Player One"
                c.save();c.clipRect(669f,123f,1050f,161f);text(c,tag,670f,150f,24f);c.restore()
                gamerPicture(c,RectF(668f,169f,742f,243f))
                text(c,"Rep",762f,188f,19f,dark);rightText(c,"☆☆☆☆☆",1048f,188f,21f,0xFF8A8F93.toInt())
                text(c,"Gamerscore",762f,215f,19f,dark);rightText(c,gamerScore().toString()+" G",1048f,215f,20f,dark)
                text(c,"Zone",762f,240f,19f,dark);rightText(c,"Local",1048f,240f,20f,dark)
                var y=285f
                for((key,label) in listOf("motto" to "Motto","name" to "Name","location" to "Location","description" to "Bio")){
                    val value=prefs.getString(key,"").orEmpty()
                    c.save();c.clipRect(664f,y-19,1057f,y+46)
                    text(c,label,682f,y,15f,0xFFCBD2D4.toInt())
                    wrapMenu(c,value.ifBlank{"—"},682f,y+28,22f,350f,Color.WHITE)
                    c.restore();y+=67f
                }
                fillRect(c,654f,553f,1066f,621f,0xFF51595C.toInt())
                c.save();c.clipRect(654f,553f,1066f,621f);wrapMenu(c,m.entries[m.selected].description,670f,576f,17f,378f,Color.WHITE);c.restore()
            }else{
                fillRect(c,210f,92f,1070f,618f,0xFFE8ECEE.toInt())
                if(m.kind=="achievementGames"){
                    val unlocked=awards.awards.count{awards.time(it.id)>0}
                    fillRect(c,211f,93f,1069f,151f,0xFF028D02.toInt())
                    gamerPicture(c,RectF(225f,101f,267f,143f))
                    text(c,"DashX360 Mobile",282f,118f,22f)
                    text(c,"$unlocked / "+awards.awards.size+" achievements • "+gamerScore()+" G",282f,140f,15f)
                    text(c,"Local achievements only",228f,602f,17f,dark)
                }else{
                    val a=awards.awards[m.selected]
                    val time=awards.time(a.id)
                    paint.shader=LinearGradient(0f,92f,0f,252f,intArrayOf(0xFFA8B2B5.toInt(),0xFF6E787C.toInt()),null,Shader.TileMode.CLAMP);c.drawRect(210f,92f,1070f,252f,paint);paint.shader=null
                    text(c,"DashX360 Mobile",228f,126f,24f)
                    text(c,a.title,228f,169f,25f)
                    wrapMenu(c,a.description,228f,202f,21f,608f,Color.WHITE)
                    rightText(c,a.points.toString()+" G",1048f,126f,24f)
                    rightText(c,if(time>0)"Unlocked" else "Locked",1048f,164f,22f)
                    if(time>0)rightText(c,java.text.DateFormat.getDateInstance().format(java.util.Date(time)),1048f,198f,18f)
                    awards.awards.forEachIndexed{i,award->
                        val x=272f+(i%7)*97f;val y=270f+(i/7)*104f
                        val selected=i==m.selected
                        if(selected)fillRect(c,x+9,y+13,x+87,y+91,0xFF028D02.toInt())
                        val color=if(selected)Color.WHITE else 0xFF8B9295.toInt()
                        val cx=x+48;val cy=y+52
                        if(awards.time(award.id)>0){
                            val trophy=Path().apply{moveTo(cx-16,cy-19);lineTo(cx+16,cy-19);lineTo(cx+12,cy+1);quadTo(cx+7,cy+13,cx,cy+13);quadTo(cx-7,cy+13,cx-12,cy+1);close()}
                            paint.color=color;c.drawPath(trophy,paint);paint.style=Paint.Style.STROKE;paint.strokeWidth=3f;c.drawArc(cx-23,cy-18,cx-5,cy+7,70f,190f,false,paint);c.drawArc(cx+5,cy-18,cx+23,cy+7,-80f,190f,false,paint);paint.style=Paint.Style.FILL;fillRect(c,cx-3,cy+10,cx+3,cy+22,color);fillRect(c,cx-12,cy+22,cx+12,cy+26,color)
                        }else{
                            paint.color=color;paint.style=Paint.Style.STROKE;paint.strokeWidth=5f;c.drawArc(cx-13,cy-24,cx+13,cy+2,180f,180f,false,paint);paint.style=Paint.Style.FILL;fillRect(c,cx-19,cy-8,cx+19,cy+24,color)
                        }
                    }
                    val count=awards.awards.count{awards.time(it.id)>0}
                    text(c,"$count / "+awards.awards.size+" unlocked",228f,602f,17f,dark);rightText(c,gamerScore().toString()+" G",1048f,602f,17f,dark)
                }
            }
            playerFooter(c)
        }
        private var menuDownY=0f
        private var menuMoved=false
        private var gestureMoved=false
        private var gestureValid=false
        private val footerTargets=mutableListOf<Pair<String,RectF>>()
        private fun menuTouch(e:MotionEvent,x:Float,y:Float):Boolean{
            val m=menus.lastOrNull()?:return false
            if(e.actionMasked==MotionEvent.ACTION_DOWN){menuDownY=y;menuMoved=false;gestureValid=true;return true}
            if(e.actionMasked==MotionEvent.ACTION_CANCEL){gestureValid=false;return true}
            if(e.actionMasked==MotionEvent.ACTION_MOVE&&m.kind=="standard"&&gestureValid){
                val step=((menuDownY-y)/52f).toInt()
                if(step!=0){menuMove(step);menuDownY-=step*52f;menuMoved=true};return true
            }
            if(e.actionMasked==MotionEvent.ACTION_UP&&gestureValid){
                gestureValid=false
                if(menuMoved)return true
                if(touchFooter(x,y))return true
                if(m.kind!="standard"){
                    if(y>=640f)return true
                    if(m.kind=="profile"){
                        if(x in 200f..640f&&y in 109f..635f){val i=((y-109f)/60f).toInt();if(i in m.entries.indices){m.selected=i;menuSelect()}}
                        else if((x in 668f..742f&&y in 169f..243f)||(x in 616f..664f&&y in 42f..90f))startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE)},362)
                    }else if(m.kind=="achievementGames"){if(x in 210f..1070f&&y in 92f..151f)menuSelect()}
                    else if(x in 272f..951f&&y in 270f..478f){val i=((y-270f)/104f).toInt()*7+((x-272f)/97f).toInt();if(i in m.entries.indices){m.selected=i;invalidate()}}
                    return true
                }
                if(abs(y-menuDownY)>45f){menuMove(((menuDownY-y)/60f).toInt().let{if(it==0)if(y<menuDownY)1 else -1 else it});return true}
                if(y>=635f)return true
                if(x in 172f..724f&&y in 181f..601f){
                    val start=(m.selected-3).coerceAtLeast(0).coerceAtMost((m.entries.size-7).coerceAtLeast(0))
                    val i=start+((y-181f)/60f).toInt()
                    if(i in m.entries.indices){m.selected=i;menuSelect()}
                }
            };return true
        }
        private var guideOpen=false
        private var guideTab=1
        private var guideRow=0
        private var guideProgress=1f
        private var guideAnim:ValueAnimator?=null
        private val guideTabs=listOf("Marketplace","Xbox Guide","Media","Settings")
        private val guideMenus=listOf(
            listOf("Xbox Gaming" to "gaming","Recomp Marketplace" to "marketplace","My Games" to "games","My Apps" to "apps"),
            listOf("Xbox Dashboard" to "home","Friends" to "friends","Messages" to "messages","Party" to "party","Achievements" to "achievements","Profile" to "profile","Sign In / Out" to "signin"),
            listOf("Music" to "music","Video" to "video","Recent" to "recent","My Pins" to "pins"),
            listOf("Console Settings" to "settings","Themes" to "themes","System Update" to "updates","Edit Profile" to "profile"))
        fun toggleGuide(){if(guideOpen){hideGuide();return};guideOpen=true;guideTab=1;guideRow=0;guideAnim?.cancel();guideAnim=ValueAnimator.ofFloat(0f,1f).apply{duration=220;interpolator=DecelerateInterpolator();addUpdateListener{guideProgress=it.animatedValue as Float;postInvalidateOnAnimation()};start()};invalidate()}
        fun hideGuide(){if(guideOpen)playSound("14. Back.mp3");guideOpen=false;guideAnim?.cancel();invalidate()}
        fun goHome(){menus.clear();libMode=null;guideOpen=false;if(tab!=1)transition(1)else invalidate()}
        private fun guideMove(dx:Int,dy:Int){if(dx!=0){guideTab=(guideTab+dx).coerceIn(0,guideTabs.lastIndex);guideRow=0};if(dy!=0)guideRow=(guideRow+dy).coerceIn(0,guideMenus[guideTab].lastIndex);playSound("tile-hover.wav");invalidate()}
        private fun drawGuide(c:Canvas){
            paint.color=((225*guideProgress).toInt() shl 24);c.drawRect(-ox/scale,-oy/scale,(width-ox)/scale,(height-oy)/scale,paint)
            c.save();c.translate(0f,-8f*(1-guideProgress));c.scale(.96f+.04f*guideProgress,.96f+.04f*guideProgress,640f,360f)
            text(c,"Xbox Guide",354f,185f,23f,0xFFE8EAEB.toInt())
            val pic=bitmap("profile:local") ?: bitmap("Assets/Profile/profilepicture.jpg")
            if(pic!=null){paint.color=Color.WHITE;c.drawBitmap(pic,null,RectF(607f,146f,655f,194f),paint)}
            text(c,prefs.getString("gamertag","Player One")?:"Player One",670f,167f,20f)
            text(c,gamerScore().toString()+" G • Local",670f,191f,16f)
            val time=java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault()).format(java.util.Date())
            text(c,time,880f,185f,21f)
            val left=314f;val top=204f;val bottom=519f
            paint.color=0xFFBBC6CC.toInt();c.drawRect(left,top,362f,bottom,paint);c.drawRect(963f,top,1008f,bottom,paint)
            paint.color=0xFFE8EEEE.toInt();c.drawRect(362f,top,420f,bottom,paint);c.drawRect(910f,top,963f,bottom,paint)
            paint.color=0xFFE5EAEB.toInt();c.drawRect(420f,top,910f,bottom,paint)
            fun side(label:String,x:Float){c.save();c.rotate(90f,x,361f);paint.textSize=20f;text(c,label,x-paint.measureText(label)/2,368f,20f,0xFF3C4144.toInt());c.restore()}
            side(guideTabs.getOrNull(guideTab-1)?:"",391f);side(guideTabs.getOrNull(guideTab+1)?:"",936f)
            val rows=guideMenus[guideTab]
            rows.forEachIndexed{i,row->val y=top+i*42;paint.color=if(i==guideRow)0xFF028D02.toInt()else 0xFFE5EAEB.toInt();c.drawRect(420f,y,910f,y+42,paint);paint.color=0xFFC0C8CA.toInt();c.drawRect(420f,y+41,910f,y+42,paint);text(c,row.first,438f,y+28,20f,if(i==guideRow)Color.WHITE else 0xFF333638.toInt())}
            footer(c,listOf(Triple("A","Select",0xFF6CB344.toInt()),Triple("B","Back",0xFFD73A3A.toInt()),Triple("L","Previous",0xFF666666.toInt()),Triple("R","Next",0xFF666666.toInt())),420f,550f)
            c.restore()
        }
        private var libMode:String?=null
        private var libItems:List<Installed> = emptyList()
        private var libSelected=0
        private var libScroll=0f
        private var libStartScroll=0f
        private var slide=0f
        private var outgoingTab=-1
        private var direction=1
        private var tabProgress=1f
        private var lastAxis=0
        private var axisAt=0L
        private var repeatAxis=0L
        private var swipe=false
        private val pageStride=960f
        private val typeface=Typeface.create("sans-serif-light",Typeface.NORMAL)
        private val lists=java.util.IdentityHashMap<JSONObject,MutableMap<String,List<JSONObject>>>()
        private val missing=ConcurrentHashMap.newKeySet<String>()
        private val queued=ConcurrentHashMap.newKeySet<String>()
        private val dimensions=ConcurrentHashMap<String,Pair<Int,Int>>()
        private val bitmapGeneration=java.util.concurrent.atomic.AtomicInteger(0)
        private var bg:LinearGradient?=null
        private var bgKey=""
        private var scrollAnim:ValueAnimator?=null
        private val held=object:Runnable{
            override fun run(){if(lastAxis==0)return;axisMove(lastAxis);postDelayed(this,115)}
        }
        private fun axisMove(axis:Int){if(menuVisible){if(menus.lastOrNull()?.kind=="achievementGrid")menuMove(if(abs(axis)==2)axis/2*7 else axis)else if(abs(axis)==2)menuMove(axis/2);return};if(guideOpen){if(abs(axis)==1)guideMove(axis,0)else guideMove(0,axis/2);return};if(libMode!=null){if(abs(axis)==1)selectLibrary(libSelected+axis)}else if(abs(axis)==1)move(axis,0)else move(0,axis/2)}
        override fun onGenericMotionEvent(e:MotionEvent):Boolean{
            if(e.action!=MotionEvent.ACTION_MOVE || (e.source and InputDevice.SOURCE_JOYSTICK)!=InputDevice.SOURCE_JOYSTICK)return super.onGenericMotionEvent(e)
            val hx=e.getAxisValue(MotionEvent.AXIS_HAT_X);val hy=e.getAxisValue(MotionEvent.AXIS_HAT_Y)
            val x=if(abs(hx)>.5f)hx else e.getAxisValue(MotionEvent.AXIS_X)
            val y=if(abs(hy)>.5f)hy else e.getAxisValue(MotionEvent.AXIS_Y)
            val threshold=if(lastAxis==0).62f else .42f
            val next=if(maxOf(abs(x),abs(y))<threshold)0 else if(abs(x)>=abs(y)){if(x>0)1 else -1}else{if(y>0)2 else -2}
            if(next!=lastAxis){removeCallbacks(held);lastAxis=next;if(next!=0){axisMove(next);postDelayed(held,320)}}
            return true
        }
        override fun onWindowFocusChanged(hasWindowFocus:Boolean){super.onWindowFocusChanged(hasWindowFocus);if(!hasWindowFocus){lastAxis=0;removeCallbacks(held)}}
        override fun onDetachedFromWindow(){removeCallbacks(held);lastAxis=0;animation?.cancel();focusAnimation?.cancel();scrollAnim?.cancel();super.onDetachedFromWindow()}
        private fun transition(to:Int,initial:Float=0f){
            if(to==tab)return
            slide=0f;swipe=false;animation?.cancel();outgoingTab=tab;direction=if(to>tab)1 else -1;tab=to;selected=0
            tabProgress=initial.coerceIn(0f,.85f)
            animation=ValueAnimator.ofFloat(tabProgress,1f).apply{duration=(310*(1-tabProgress)).toLong().coerceAtLeast(90);interpolator=DecelerateInterpolator(1.5f);addUpdateListener{tabProgress=it.animatedValue as Float;if(tabProgress>=.999f)outgoingTab=-1;postInvalidateOnAnimation()};start()}
            animateFocus();playSound(if(direction<0)"08. Page Left.mp3" else "09. Page Right.mp3")
        }
        private fun previewDrag(delta:Float){
            val dir=if(delta<0)1 else -1
            if(tab+dir !in 0 until headers.length()){slide=delta*.18f;invalidate();return}
            slide=delta.coerceIn(-400f,400f);swipe=true;invalidate()
        }
        private var focusScale=1.07f
        private var animation:ValueAnimator?=null
        private var focusAnimation:ValueAnimator?=null
        private var loadingAt=0L
        private val iconCache=android.util.LruCache<String,Bitmap>(64)
        private fun ease(t:Float)=1f-(1f-t)*(1f-t)*(1f-t)
        fun isLoading()=loadingAt!=0L&&SystemClock.uptimeMillis()-loadingAt<1830L
        fun startLoading(){loadingAt=SystemClock.uptimeMillis();invalidate();postDelayed({playSound("startup-after-loading.wav")},1310)}
        private fun animateSlide(from:Float){animation?.cancel();outgoingTab=-1;tabProgress=1f;animation=ValueAnimator.ofFloat(from,0f).apply{duration=260;interpolator=DecelerateInterpolator();addUpdateListener{slide=it.animatedValue as Float;invalidate()};start()}}
        private fun animateFocus(){focusAnimation?.cancel();focusAnimation=ValueAnimator.ofFloat(1f,1.07f).apply{duration=160;interpolator=DecelerateInterpolator();addUpdateListener{focusScale=it.animatedValue as Float;invalidate()};start()}}
        fun openLibrary(mode:String,items:List<Installed>){libMode=mode;libItems=items;libSelected=0;libScroll=0f;animateSlide(180f);animateFocus()}
        private fun closeLibrary(){libMode=null;animateSlide(-120f);playSound("14. Back.mp3")}
        private fun selectLibrary(i:Int){if(libItems.isEmpty())return;val next=i.coerceIn(0,libItems.lastIndex);if(next==libSelected)return;libSelected=next;val target=(libSelected*196f-392f).coerceAtLeast(0f).coerceAtMost(maxOf(0f,libItems.size*196f-1120f));scrollAnim?.cancel();scrollAnim=ValueAnimator.ofFloat(libScroll,target).apply{duration=210;interpolator=DecelerateInterpolator();addUpdateListener{libScroll=it.animatedValue as Float;postInvalidateOnAnimation()};start()};animateFocus();playSound("tile-hover.wav")}
        private fun libraryRect(i:Int)=RectF(75f+i*196f-libScroll,196f,263f+i*196f-libScroll,523f)
        private fun appIcon(pkg:String):Bitmap?{iconCache.get(pkg)?.let{return it};val key="icon:"+pkg;if(key in missing||!queued.add(key)||io.isShutdown)return null;val generation=bitmapGeneration.get();io.execute{val b=runCatching{val d=packageManager.getApplicationIcon(pkg);val v=Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888);d.setBounds(0,0,192,192);d.draw(Canvas(v));v}.getOrNull();if(generation==bitmapGeneration.get()){if(b!=null)iconCache.put(pkg,b)else missing.add(key);queued.remove(key);postInvalidateOnAnimation()}};return null}
        private fun cover(pkg:String):Bitmap?=if(pkg.startsWith("dash:"))null else bitmap("cover:"+pkg)
        private fun drawLibrary(c:Canvas){
            val mode=libMode ?: return
            text(c,"⌄ show me",80f,68f,18f);text(c,when(mode){"games"->"all games";"pins"->"my pins";"recent"->"recent";else->"all apps"},80f,96f,21f)
            text(c,"⌄ sort",286f,68f,18f);text(c,when(prefs.getString("game_sort","az")){"za"->"Z-A";"recent"->"recent";"pinned"->"pinned";else->"A-Z"},286f,96f,21f)
            val title=when(mode){"games"->"My Games";"pins"->"My Pins";"recent"->"Recent";"gaming"->"Xbox Gaming";else->"My Apps"}
            paint.textSize=30f;text(c,title,1202f-paint.measureText(title),96f,30f)
            text(c,"${libItems.count{it.pkg!="dash:manage-games"}} items",1065f,122f,18f)
            libItems.getOrNull(libSelected)?.let{text(c,it.name.take(25),950f,150f,17f)}
            c.save();c.clipRect(60f,160f,1280f,570f);c.translate(slide,0f)
            val visible=libItems.indices.filter{libraryRect(it).right>=55 && libraryRect(it).left<=1280}
            for(i in visible.filter{it!=libSelected}+visible.filter{it==libSelected}){
                val item=libItems[i];val r=libraryRect(i);c.save();if(i==libSelected)c.scale(focusScale,focusScale,r.centerX(),r.centerY())
                paint.color=0x55000000;c.drawRect(r.left+5,r.top+8,r.right+5,r.bottom+8,paint);paint.color=0xFFF4F4F4.toInt();c.drawRect(r,paint)
                val art=cover(item.pkg);val dst=RectF(r.left+6,r.top+5,r.right-6,r.top+243)
                if(art!=null){val k=maxOf(dst.width()/art.width,dst.height()/art.height);val w=art.width*k;val h=art.height*k;c.save();c.clipRect(dst);paint.color=Color.WHITE;c.drawBitmap(art,null,RectF(dst.centerX()-w/2,dst.centerY()-h/2,dst.centerX()+w/2,dst.centerY()+h/2),paint);c.restore()}
                else{paint.color=0xFF3C4143.toInt();c.drawRect(dst,paint);if(item.pkg.startsWith("dash:"))fallback(c,dst,item.name)else appIcon(item.pkg)?.let{paint.color=Color.WHITE;c.drawBitmap(it,null,RectF(dst.centerX()-60,dst.centerY()-60,dst.centerX()+60,dst.centerY()+60),paint)}}
                val words=item.name.chunked(20);text(c,words.firstOrNull()?:"",r.left+14,r.top+275,17f,0xFF555555.toInt());if(words.size>1)text(c,words[1],r.left+14,r.top+295,17f,0xFF555555.toInt())
                text(c,if(item.pkg.startsWith("dash:"))"Xbox service" else if(item.game)"Android game" else "Android app",r.left+14,r.bottom-10,14f,0xFF777777.toInt());c.restore()
            }
            c.restore()
            if(libItems.isEmpty())text(c,"No selected items",80f,360f,28f)
            footer(c,listOf(Triple("A","Launch",0xFF6CB344.toInt()),Triple("B","Back",0xFFD73A3A.toInt()),Triple("X","Game actions",0xFF277DB8.toInt()),Triple("Y","Filters / pins",0xFFE0C33C.toInt())),75f,677f)
        }
        private fun footer(c:Canvas,items:List<Triple<String,String,Int>>,left:Float,y:Float){
            footerTargets.clear();var x=left
            for((key,label,color) in items){
                paint.color=color;c.drawCircle(x+9,y-6,9f,paint);text(c,key,x+5,y-2,12f);text(c,label,x+24,y,15f)
                val next=x+32+paint.measureText(label)+22
                footerTargets.add(key to RectF(x-8,y-35,next-8,y+24));x=next
            }
        }
        private fun touchFooter(x:Float,y:Float):Boolean{
            val key=footerTargets.firstOrNull{it.second.contains(x,y)}?.first?:return false
            val code=when(key){"A"->KeyEvent.KEYCODE_BUTTON_A;"B"->KeyEvent.KEYCODE_BUTTON_B;"X"->KeyEvent.KEYCODE_BUTTON_X;"Y"->KeyEvent.KEYCODE_BUTTON_Y;"L"->KeyEvent.KEYCODE_BUTTON_L1;"R"->KeyEvent.KEYCODE_BUTTON_R1;else->return false}
            return onKeyDown(code,KeyEvent(KeyEvent.ACTION_DOWN,code))
        }
        private fun sortGames(){openMenu("Sort","My Games",listOf("az" to "Title A-Z","za" to "Title Z-A","recent" to "Recently played","pinned" to "Pinned first").map{(id,label)->item(label,"Change the order of your selected games.",{if(prefs.getString("game_sort","az")==id)"Active" else ""}){prefs.edit().putString("game_sort",id).apply();external{library("games")}}})}
        private fun libraryActions(){val game=libItems.getOrNull(libSelected)?:return;if(game.pkg.startsWith("dash:")){filterLibrary();return};openMenu(game.name,"game actions",listOf(item("Launch","Open the selected app."){external{launch(game.pkg)}},item("Change cover","Choose an image."){external{chooseCover(game.pkg)}},item("Reset cover","Use the installed app icon."){coverFor(game.pkg).delete();clearArtwork();backMenu()},item("Pin / unpin","Change My Pins membership.",{if(game.pkg in readList("pins"))"Pinned" else ""}){val pins=readList("pins").toMutableSet();if(!pins.add(game.pkg))pins.remove(game.pkg);prefs.edit().putString("pins",JSONArray(pins.toList()).toString()).apply();invalidate()},item("My Games membership","Add or remove without uninstalling.",{if(ManualLibrary.contains(this@UpstreamActivity,game.pkg))"Added" else "Not added"}){ManualLibrary.toggle(this@UpstreamActivity,game.pkg);external{library(libMode?:"games")}},item("App information","Open Android app storage and permissions."){external{startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+game.pkg)))}},item("Back","Return to library."){backMenu()}))}
        private fun filterLibrary(){
            openMenu("Show Me","library",listOf(
                item("My Games","Browse manually selected games."){external{library("games")}},
                item("Manage My Games","Select which installed apps appear in My Games."){external{manageGames()}},
                item("Xbox 360 discs","Open your local virtual disc collection."){external{emulator()}},
                item("All apps","Browse installed applications."){external{library("apps")}},
                item("My Pins","View pinned items."){external{library("pins")}},
                item("Recent","Return to recently opened applications."){external{library("recent")}},
                item("Manage pins","Choose which applications appear in My Pins."){external{pins()}},
                item("Sort My Games","Title, recent or pinned order."){sortGames()}
            ))
        }
        private fun fallback(c:Canvas,r:RectF,label:String){paint.color=Color.WHITE;paint.strokeWidth=4f;paint.style=Paint.Style.STROKE;val x=r.centerX();val y=r.centerY()-12;when{label.contains("recent",true)->{c.drawCircle(x,y,18f,paint);c.drawLine(x,y,x,y-11,paint);c.drawLine(x,y,x+9,y,paint)};label.contains("pins",true)->{c.drawRect(x-12,y-20,x+12,y+3,paint);c.drawLine(x,y+3,x,y+20,paint)};else->{c.drawRoundRect(x-22,y-13,x+22,y+13,5f,5f,paint);c.drawLine(x-12,y-6,x-12,y+6,paint);c.drawLine(x-18,y,x-6,y,paint);c.drawCircle(x+12,y,3f,paint)}};paint.style=Paint.Style.FILL}
        private val layoutY=146f
        init{isFocusable=true;isFocusableInTouchMode=true;requestFocus()}
        fun clearArtwork(){bitmapGeneration.incrementAndGet();bitmaps.evictAll();missing.clear();queued.clear();dimensions.clear();invalidate()}
        private fun arr(o:JSONObject,key:String):List<JSONObject>{
            return lists.getOrPut(o){mutableMapOf()}.getOrPut(key){val a=o.optJSONArray(key) ?: JSONArray();(0 until a.length()).map{a.getJSONObject(it)}}
        }
        private fun JSONObject.f(key:String,default:Float=0f)=optDouble(key,default.toDouble()).toFloat()
        private fun col(s:String,default:Int=Color.WHITE)=runCatching{Color.parseColor(s)}.getOrDefault(default)
        private fun current(index:Int=tab):JSONObject {
            val k=headers.getJSONObject(index).getString("text")
            return tabs.getJSONObject(if(k=="video")"media" else k)
        }
        private fun tiles(index:Int=tab)=arr(current(index),"tiles")
        private fun box(t:JSONObject)=RectF(t.f("x"),layoutY+t.f("y"),t.f("x")+t.f("w"),layoutY+t.f("y")+t.f("h"))
        private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int=Color.WHITE){
            paint.shader=null;paint.style=Paint.Style.FILL;paint.color=color;paint.textSize=size
            paint.typeface=typeface
            c.drawText(s,x,y,paint)
        }
        private fun bitmap(path:String):Bitmap? {
            if(recoveryMode)return null
            bitmaps.get(path)?.let{return it}
            if(path in missing||!queued.add(path))return null
            val generation=bitmapGeneration.get()
            if(io.isShutdown){queued.remove(path);return null}
            try{io.execute{
                val f=if(path=="profile:local")File(filesDir,"profile-picture.img") else if(path.startsWith("cover:"))coverFor(path.removePrefix("cover:"))else File(artwork,path.removePrefix("Assets/"))
                val bmp=runCatching{
                    if(!f.isFile)return@runCatching null
                    val o=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(f.path,o)
                    if(o.outWidth<=0||o.outHeight<=0)return@runCatching null
                    if(generation==bitmapGeneration.get())dimensions[path]=o.outWidth to o.outHeight
                    var n=1;while(o.outWidth/n>1536||o.outHeight/n>1536)n*=2
                    BitmapFactory.decodeFile(f.path,BitmapFactory.Options().apply{inSampleSize=n})
                }.getOrNull()
                if(generation==bitmapGeneration.get()){
                    if(bmp!=null)bitmaps.put(path,bmp)else missing.add(path)
                    queued.remove(path);postInvalidateOnAnimation()
                }
            }}catch(e:java.util.concurrent.RejectedExecutionException){queued.remove(path)}
            return null
        }
        private fun drawImage(c:Canvas,path:String,r:RectF,fill:Boolean,crop:JSONArray?=null){
            val bmp=bitmap(path) ?: return
            val src=Rect(0,0,bmp.width,bmp.height)
            if(crop!=null && crop.length()==4){
                val bounds=dimensions[path] ?: (bmp.width to bmp.height)
                val sx=bmp.width.toFloat()/bounds.first.coerceAtLeast(1);val sy=bmp.height.toFloat()/bounds.second.coerceAtLeast(1)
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
        private var firstFrame=false
        private var drawFailed=false
        override fun onDraw(c:Canvas){
            super.onDraw(c)
            if(drawFailed)return
            val saved=c.saveCount
            try{render(c);if(!firstFrame&&width>0&&height>0){firstFrame=true;prefs.edit().putBoolean("startup_pending",false).apply();android.util.Log.i("DashX360","Dashboard first frame OK")}}
            catch(e:Exception){drawFailed=true;reportFailure("dashboard rendering",e);post{if(!isFinishing&&!isDestroyed)showRecovery("dashboard rendering",e)}}
            finally{c.restoreToCount(saved)}
        }
        private fun render(c:Canvas){
            if(width<=0||height<=0)return
            scale=min(width/1280f,height/720f);ox=(width-1280*scale)/2;oy=(height-720*scale)/2
            val full=runCatching{prefs.getBoolean("full",true)}.getOrDefault(true)
            val theme=runCatching{prefs.getInt("theme",0)}.getOrDefault(0)
            val key="$width:$height:$theme"
            if(bg==null||bgKey!=key){
                val stops=data.getJSONArray("background")
                val colors=when(theme){1->intArrayOf(0xFF171B1D.toInt(),0xFF34393D.toInt(),0xFF626669.toInt());2->intArrayOf(0xFF101A30.toInt(),0xFF263956.toInt(),0xFF6B849A.toInt());3->intArrayOf(0xFF174121.toInt(),0xFF4E754C.toInt(),0xFFB9CAB5.toInt());else->IntArray(stops.length()){col(stops.getJSONObject(it).getString("color"))}}
                val offsets=if(theme==0)FloatArray(stops.length()){stops.getJSONObject(it).f("offset")}else floatArrayOf(0f,.42f,1f)
                bg=LinearGradient(0f,0f,0f,height.toFloat(),colors,offsets,Shader.TileMode.CLAMP);bgKey=key
            }
            paint.style=Paint.Style.FILL;paint.shader=bg
            if(full)c.drawRect(0f,0f,width.toFloat(),height.toFloat(),paint)else{c.drawColor(Color.BLACK);c.drawRect(ox,oy,ox+1280*scale,oy+720*scale,paint)}
            paint.shader=null
            c.save();c.translate(ox,oy);c.scale(scale,scale)
            footerTargets.clear()
            if(loadingAt!=0L){
                val elapsed=SystemClock.uptimeMillis()-loadingAt
                if(elapsed<1310){
                    paint.shader=LinearGradient(0f,0f,0f,720f,intArrayOf(0xFF384141.toInt(),0xFF65706E.toInt(),0xFF9A9F9C.toInt()),floatArrayOf(0f,.44f,1f),Shader.TileMode.CLAMP);c.drawRect(-ox/scale,-oy/scale,(width-ox)/scale,(height-oy)/scale,paint);paint.shader=null
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=3.7f;paint.strokeCap=Paint.Cap.ROUND;paint.color=0xF4FFFFFF.toInt()
                    c.drawArc(615f,335f,665f,385f,elapsed%850/850f*360f,220f,false,paint);paint.style=Paint.Style.FILL;c.restore();postInvalidateOnAnimation();return
                }
                if(elapsed<1830){val t=ease((elapsed-1310)/520f);val k=.965f+.035f*t;c.translate(0f,18f*(1-t));c.scale(k,k,640f,360f);postInvalidateOnAnimation()}else loadingAt=0
            }
            if(!full&&!menuVisible)c.clipRect(0f,0f,1280f,720f)
            if(menuVisible){drawMenu(c);c.restore();return}
            if(libMode!=null){drawLibrary(c);if(guideOpen)drawGuide(c);c.restore();return}
            for(i in 0 until headers.length()){
                val h=headers.getJSONObject(i)
                text(c,h.getString("text"),h.f("x"),143f,30f,if(i==tab) Color.WHITE else 0x88FFFFFF.toInt())
            }
            text(c,runCatching{prefs.getString("gamertag","Player One")}.getOrNull() ?: "Player One",935f,70f,22f)
            text(c,gamerScore().toString()+" G",935f,94f,16f)
            (bitmap("profile:local")?:bitmap("Assets/Profile/profilepicture.jpg"))?.let{paint.color=Color.WHITE;c.drawBitmap(it,null,RectF(875f,47f,925f,97f),paint)}
            if(outgoingTab>=0 && tabProgress<1f){
                drawPage(c,outgoingTab,-direction*pageStride*tabProgress,false)
                drawPage(c,tab,direction*pageStride*(1-tabProgress),true)
            }else if(swipe && slide!=0f){
                val dir=if(slide<0)1 else -1
                drawPage(c,tab,slide,true)
                if(tab+dir in 0 until headers.length())drawPage(c,tab+dir,slide+dir*pageStride,false)
            }else drawPage(c,tab,slide,true)
            if(tab==4){text(c,"Xbox Gaming  >",1050f,605f,19f)}
            footer(c,listOf(Triple("A","Select",0xFF6CB344.toInt()),Triple("B","Back",0xFFD73A3A.toInt()),Triple("X","Gaming",0xFF277DB8.toInt()),Triple("Y","Guide",0xFFE0C33C.toInt())),224f,674f)
            if(guideOpen)drawGuide(c)
            c.restore()
        }
        private fun drawPage(c:Canvas,index:Int,offset:Float,active:Boolean){
            c.save();c.clipRect(-ox/scale,155f,(width-ox)/scale,630f);c.translate(offset,0f)
            for(a in arr(current(index),"art")){
                if(a.has("path"))drawImage(c,a.getString("path"),RectF(a.f("x"),layoutY+a.f("y"),a.f("x")+a.f("w"),layoutY+a.f("y")+a.f("h")),false)
                else text(c,a.optString("text"),a.f("x"),layoutY+a.f("y")+a.f("size"),a.f("size"))
            }
            val list=tiles(index)
            val order=list.indices.filter{it!=selected}+list.indices.filter{it==selected}
            for(i in order){
                val t=list[i];val r=box(t)
                c.save()
                if(active && i==selected){c.scale(focusScale,focusScale,r.centerX(),r.centerY());paint.color=0x66000000;c.drawRect(r.left+5,r.top+7,r.right+5,r.bottom+7,paint)}
                c.clipRect(r);paint.color=col(t.optString("bg"),0xFF028D02.toInt());c.drawRect(r,paint)
                val imgs=arr(t,"images")
                for(img in imgs)drawImage(c,img.getString("path"),place(r,img),img.optString("stretch")=="UniformToFill",img.optJSONArray("crop"))
                if(imgs.none{bitmap(it.getString("path"))!=null})fallback(c,r,arr(t,"labels").firstOrNull()?.optString("text")?:"")
                for(label in arr(t,"labels")){
                    val s=label.getString("text");val sz=label.f("size",18f)
                    paint.textSize=sz;paint.typeface=typeface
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
                if(active && i==selected){paint.color=Color.WHITE;paint.strokeWidth=2f;paint.style=Paint.Style.STROKE;c.drawRect(r,paint);paint.style=Paint.Style.FILL}
                c.restore()
            }
            if(index==0){paint.color=0x99000000.toInt();c.drawRect(377f,280f,962f,372f,paint);text(c,"Search installed apps",405f,335f,30f)}
            c.restore()
        }
        private fun switchTab(d:Int){val next=(tab+d).coerceIn(0,headers.length()-1);if(next!=tab){slide=0f;swipe=false;transition(next)}}
        private fun move(dx:Int,dy:Int){
            val all=tiles();val from=all.getOrNull(selected)?.let{box(it)} ?: return
            val next=all.indices.filter{it!=selected}.mapNotNull{
                val r=box(all[it]);val x=r.centerX()-from.centerX();val y=r.centerY()-from.centerY()
                if(dx*x+dy*y<=0) null else it to (abs(dx*x+dy*y)+2*abs(dy*x+dx*y))
            }.minByOrNull{it.second}
            if(next!=null){selected=next.first;animateFocus();playSound("tile-hover.wav")}else if(dx!=0)switchTab(dx)
        }
        override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean{
            if(menuVisible){
                when(keyCode){
                    KeyEvent.KEYCODE_DPAD_UP->menuMove(if(menus.lastOrNull()?.kind=="achievementGrid")-7 else -1)
                    KeyEvent.KEYCODE_DPAD_DOWN->menuMove(if(menus.lastOrNull()?.kind=="achievementGrid")7 else 1)
                    KeyEvent.KEYCODE_DPAD_LEFT->if(menus.lastOrNull()?.kind=="achievementGrid")menuMove(-1)
                    KeyEvent.KEYCODE_DPAD_RIGHT->if(menus.lastOrNull()?.kind=="achievementGrid")menuMove(1)
                    KeyEvent.KEYCODE_BUTTON_L1->menuMove(-7)
                    KeyEvent.KEYCODE_BUTTON_R1->menuMove(7)
                    KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->if(event.repeatCount==0)menuSelect()
                    KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BACK,KeyEvent.KEYCODE_ESCAPE->if(event.repeatCount==0)backMenu()
                    KeyEvent.KEYCODE_BUTTON_MODE,KeyEvent.KEYCODE_BUTTON_START,KeyEvent.KEYCODE_BUTTON_Y->{closeMenus();toggleGuide()}
                    else->return true
                };return true
            }
            if(guideOpen){
                when(keyCode){
                    KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_BUTTON_L1->guideMove(-1,0)
                    KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_BUTTON_R1->guideMove(1,0)
                    KeyEvent.KEYCODE_DPAD_UP->guideMove(0,-1)
                    KeyEvent.KEYCODE_DPAD_DOWN->guideMove(0,1)
                    KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->guideAction(guideMenus[guideTab][guideRow].second)
                    KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BACK,KeyEvent.KEYCODE_ESCAPE,KeyEvent.KEYCODE_BUTTON_MODE,KeyEvent.KEYCODE_BUTTON_START,KeyEvent.KEYCODE_BUTTON_Y->hideGuide()
                    else->return true
                };return true
            }
            if(libMode!=null){
                when(keyCode){
                    KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_BUTTON_L1->selectLibrary(libSelected-1)
                    KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_BUTTON_R1->selectLibrary(libSelected+1)
                    KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->libItems.getOrNull(libSelected)?.let{launch(it.pkg)}
                    KeyEvent.KEYCODE_BUTTON_X->libraryActions()
                    KeyEvent.KEYCODE_BUTTON_Y->filterLibrary()
                    KeyEvent.KEYCODE_BUTTON_MODE,KeyEvent.KEYCODE_BUTTON_START->toggleGuide()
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
                KeyEvent.KEYCODE_BUTTON_X->gamingHub()
                KeyEvent.KEYCODE_BUTTON_Y,KeyEvent.KEYCODE_BUTTON_MODE,KeyEvent.KEYCODE_BUTTON_START->guide()
                KeyEvent.KEYCODE_BUTTON_SELECT->achievements()
                KeyEvent.KEYCODE_BUTTON_L2->switchTab(-1)
                KeyEvent.KEYCODE_BUTTON_R2->switchTab(1)
                KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_ESCAPE,KeyEvent.KEYCODE_BACK->{playSound("14. Back.mp3");if(tab!=1)transition(1)else{selected=0;animateFocus()}}
                else->return super.onKeyDown(keyCode,event)
            }
            return true
        }
        override fun onTouchEvent(e:MotionEvent):Boolean{
            val x=(e.x-ox)/scale;val y=(e.y-oy)/scale
            if(menuVisible)return menuTouch(e,x,y)
            if(guideOpen){
                if(e.actionMasked==MotionEvent.ACTION_DOWN){downX=x;downY=y;gestureValid=true;return true}
                if(e.actionMasked==MotionEvent.ACTION_CANCEL){gestureValid=false;return true}
                if(e.actionMasked==MotionEvent.ACTION_UP&&gestureValid){
                    gestureValid=false
                    if(abs(x-downX)>70f){guideMove(if(x<downX)1 else -1,0);return true}
                    if(touchFooter(x,y))return true
                    when{y in 204f..519f&&x in 314f..420f->guideMove(-1,0)
                        y in 204f..519f&&x in 910f..1008f->guideMove(1,0)
                        y in 204f..519f&&x in 420f..910f->{val i=((y-204f)/42f).toInt();guideMenus[guideTab].getOrNull(i)?.let{guideRow=i;guideAction(it.second)}}
                        x<314f||x>1008f||y<146f||y>600f->hideGuide()}
                };return true
            }
            if(e.actionMasked==MotionEvent.ACTION_DOWN){gestureValid=true;gestureMoved=false;downX=x;downY=y;libStartScroll=libScroll;scrollAnim?.cancel();if(libMode==null&&outgoingTab>=0){animation?.cancel();outgoingTab=-1;tabProgress=1f};return true}
            if(libMode!=null){
                if(e.actionMasked==MotionEvent.ACTION_CANCEL){gestureValid=false;return true}
                if(e.actionMasked==MotionEvent.ACTION_MOVE&&gestureValid){
                    if(abs(x-downX)>24f)gestureMoved=true
                    if(gestureMoved&&downY in 145f..570f){libScroll=(libStartScroll+downX-x).coerceIn(0f,maxOf(0f,libItems.size*196f-1120f));invalidate()}
                    return true
                }
                if(e.actionMasked==MotionEvent.ACTION_UP&&gestureValid){
                    gestureValid=false
                    if(gestureMoved||abs(x-downX)>24f){if(libItems.isNotEmpty()){libSelected=((libScroll+392f)/196f).toInt().coerceIn(0,libItems.lastIndex);invalidate()};return true}
                    if(touchFooter(x,y))return true
                    if(y<135){if(x in 270f..450f&&libMode=="games")sortGames()else if(x<270f)filterLibrary();return true}
                    if(y>630)return true
                    for(i in libItems.indices){if(libraryRect(i).contains(x,y)){libSelected=i;animateFocus();launch(libItems[i].pkg);return true}}
                };return true
            }
            if(e.action==MotionEvent.ACTION_MOVE && abs(x-downX)>22 && abs(x-downX)>abs(y-downY)){previewDrag(x-downX);return true}
            if(e.action==MotionEvent.ACTION_CANCEL){gestureValid=false;swipe=false;animateSlide(slide);return true}
            if(e.action==MotionEvent.ACTION_UP&&gestureValid){
                gestureValid=false
                if(swipe||abs(x-downX)>120){val d=if(x<downX)1 else -1;val target=tab+d;val initial=abs(slide)/pageStride;swipe=false;val old=slide;slide=0f;if(abs(x-downX)>90 && target in 0 until headers.length())transition(target,initial)else animateSlide(old);return true}
                if(tab==4 && y in 575f..630f && x>1000){gamingHub();return true}
                if(y in 108f..155f){
                    for(i in 0 until headers.length()){
                        val h=headers.getJSONObject(i);if(x>=h.f("x")-8 && x<=h.f("x")+h.f("w")+8){switchTab(i-tab);return true}
                    }
                }
                if(y>640){touchFooter(x,y);return true}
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
