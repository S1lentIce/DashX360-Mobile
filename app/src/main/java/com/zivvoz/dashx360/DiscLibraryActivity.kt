package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.*
import android.view.MotionEvent
import android.view.WindowManager
import android.util.LruCache
import android.graphics.Typeface
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.app.ProgressDialog
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/** Local virtual disc collection. Only user-provided game files are imported. */
class DiscLibraryActivity:Activity(){
    private val io=Executors.newSingleThreadExecutor()
    private val prefs by lazy{getSharedPreferences("virtual_discs",0)}
    private val folder by lazy{File(getExternalFilesDir(null)?:filesDir,"virtual-discs").apply{mkdirs()}}
    private lateinit var root:FrameLayout
    private lateinit var libraryView:LibraryView
    private var overlay:MetroOverlay?=null
    private var focusedId=""
    private var coverStatus=""
    private var importPercent=-1
    private val imageWorker=Executors.newSingleThreadExecutor()
    private val images=object:LruCache<String,Bitmap>(12*1024*1024){override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount}
    private val queued=mutableSetOf<String>()
    private fun image(id:String):Bitmap?{
        val file=coverFile(id);if(!file.isFile)return null
        val key=id+":"+file.lastModified()
        images.get(key)?.let{return it}
        if(!queued.add(key)||imageWorker.isShutdown)return null
        imageWorker.execute{
            val b=runCatching{BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=2})}.getOrNull()
            runOnUiThread{queued.remove(key);if(b!=null&&!isDestroyed){images.put(key,b);if(::libraryView.isInitialized)libraryView.invalidate()}}
        };return null
    }
    private fun choose(title:String,items:List<Pair<String,String>>,action:(Int)->Unit){
        closeOverlay()
        val view=MetroOverlay(this,title,items,{i->closeOverlay();action(i)},{closeOverlay()})
        overlay=view;root.addView(view,FrameLayout.LayoutParams(-1,-1));view.requestFocus()
    }
    private fun closeOverlay(){overlay?.let{root.removeView(it)};overlay=null;if(::libraryView.isInitialized)libraryView.requestFocus()}
    private fun message(title:String,body:String){choose(title,listOf("info" to body,"back" to "Back")){}}
    override fun onBackPressed(){if(overlay!=null)closeOverlay()else if(!working)finish()}
    override fun dispatchKeyEvent(event:KeyEvent):Boolean{
        if(event.action==KeyEvent.ACTION_DOWN&&overlay!=null){return overlay!!.key(event.keyCode)||super.dispatchKeyEvent(event)}
        return super.dispatchKeyEvent(event)
    }
    private var working=false
    private val catalog by lazy{CoverCatalog(this)}
    private var coverAttempted=false
    private var sortMode=0
    private var favoritesOnly=false
    private var filter=""
    private var activeProgress:ProgressDialog?=null
    private var pendingCover:String?=null
    private var pendingDriverGame:String?=null
    private val drivers by lazy{DriverStore(this)}
    private val awards by lazy{LocalAchievements(this)}
    private val covers by lazy{File(filesDir,"disc-covers").apply{mkdirs()}}
    private fun coverFile(id:String)=File(covers,id+".jpg")
    private fun notifyAward(id:String){awards.unlock(id)?.let{AchievementNotice.show(this,it.title,it.points)}}
    private fun downloadCovers(manual:Boolean){
        if(working)return
        val missing=discs().filter{!coverFile(it.optString("file")).isFile}
        if(missing.isEmpty()){if(manual)Toast.makeText(this,"All covers are present",Toast.LENGTH_SHORT).show();return}
        working=true;coverStatus="Downloading missing covers…";if(::libraryView.isInitialized)libraryView.invalidate()
        io.execute{
            var count=0
            val ok=runCatching{
                for(item in missing){
                    if(Thread.currentThread().isInterrupted)break
                    val actualId=item.optString("titleId").ifBlank{catalog.xexTitleId(File(folder,item.optString("file")))?:""}
                    val match=catalog.exact(item.optString("name"),actualId)?:continue
                    if(runCatching{catalog.download(match,coverFile(item.optString("file")))}.getOrDefault(false)){
                        item.put("titleId",match.optString("id"));item.put("catalogTitle",match.optString("title"));item.put("publisher",match.optString("publisher"));item.put("developer",match.optString("developer"));item.put("releaseDate",match.optString("release_date"));count++
                    }
                }
                val updated=missing.associateBy{it.optString("file")}
                save(discs().map{updated[it.optString("file")]?:it})
            }.isSuccess
            runOnUiThread{working=false;coverStatus="";if(!isFinishing&&!isDestroyed){render();if(manual)Toast.makeText(this,if(ok)"$count covers downloaded. Use Search cover for unmatched titles." else "Cover catalog unavailable",Toast.LENGTH_LONG).show()}}
        }
    }
    private fun searchCover(item:JSONObject){
        if(working)return
        val field=EditText(this).apply{setText(item.optString("name"));setSingleLine(true)}
        AlertDialog.Builder(this).setTitle("Search Xbox 360 artwork").setView(field).setPositiveButton("Search"){_,_->
            val q=field.text.toString().trim();if(q.length<2)return@setPositiveButton
            working=true
            io.execute{
                val results=runCatching{catalog.search(q)}.getOrDefault(emptyList())
                runOnUiThread{working=false;if(isFinishing||isDestroyed)return@runOnUiThread
                    if(results.isEmpty()){Toast.makeText(this,"No matching titles",Toast.LENGTH_LONG).show();return@runOnUiThread}
                    AlertDialog.Builder(this).setTitle("Choose correct game").setItems(results.map{it.optString("title")+" • "+it.optString("id")}.toTypedArray()){_,i->
                        working=true
                        io.execute{val chosen=results[i];val ok=runCatching{catalog.download(chosen,coverFile(item.optString("file")))}.getOrDefault(false)
                            if(ok)save(discs().map{if(it.optString("file")==item.optString("file"))it.put("titleId",chosen.optString("id")).put("catalogTitle",chosen.optString("title"))else it})
                            runOnUiThread{working=false;if(!isFinishing&&!isDestroyed){render();Toast.makeText(this,if(ok)"Cover downloaded" else "Artwork unavailable",Toast.LENGTH_SHORT).show()}}
                        }
                    }.setNegativeButton("Cancel",null).show()
                }
            }
        }.setNegativeButton("Cancel",null).show()
    }
    private fun requestCover(id:String){pendingCover=id;startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE)},502)}
    private fun showOptions(item:JSONObject){
        if(working){Toast.makeText(this,"Please finish the current library operation",Toast.LENGTH_SHORT).show();return}
        val id=item.optString("file");val name=item.optString("name");val file=File(folder,id)
        choose(name,listOf("play" to "Play disc","insert" to "Insert without playing","image" to "Change cover","edit" to "Rename","info" to "Game details","trash" to "Remove imported copy","image" to "Search cover online","star" to "Toggle favorite","settings" to "Game settings","info" to "Inspect XEX executable","play" to "Execution center")){i->
            when(i){
                0->play(item)
                1->{prefs.edit().putString("inserted",id).apply();render()}
                2->requestCover(id)
                3->{val field=EditText(this).apply{setText(name)};AlertDialog.Builder(this).setTitle("Rename").setView(field).setPositiveButton("Save"){_,_->val n=field.text.toString().trim().take(100);if(n.isNotBlank()){save(discs().map{if(it.optString("file")==id)it.put("name",n)else it});render()}}.setNegativeButton("Cancel",null).show()}
                4->AlertDialog.Builder(this).setTitle(name).setMessage("Title ID: "+item.optString("titleId","Unknown")+"\nPublisher: "+item.optString("publisher","Unknown")+"\nDeveloper: "+item.optString("developer","Unknown")+"\nRelease: "+item.optString("releaseDate","Unknown")+"\nFormat: "+file.extension.uppercase()+"\nSize: "+android.text.format.Formatter.formatFileSize(this,file.length())+"\n"+(if(file.exists())"Local copy available" else "File missing")+"\n"+(if(coreReady())"Experimental core available" else "Native core not included")).setPositiveButton("Back",null).show()
                6->searchCover(item)
                8->gameSettings(id,name)
                9->inspectXex(item)
                10->executionCenter(item)
                7->{save(discs().map{if(it.optString("file")==id)it.put("favorite",!it.optBoolean("favorite"))else it});render()}
                5->AlertDialog.Builder(this).setTitle("Remove imported copy?").setMessage("Your original file is not deleted.").setPositiveButton("Remove"){_,_->if(file.exists()&&!file.delete()){Toast.makeText(this,"Unable to delete local copy",Toast.LENGTH_SHORT).show();return@setPositiveButton};coverFile(id).delete();save(discs().filter{it.optString("file")!=id});if(tray==id)prefs.edit().remove("inserted").apply();render()}.setNegativeButton("Cancel",null).show()
            }
        }
    }
    private fun inspectXex(item:JSONObject){
        val file=File(folder,item.optString("file"))
        if(!file.extension.equals("xex",true)){message("XEX analyzer","Standalone XEX2 only; ISO/ZAR extraction is not implemented.");return}
        val result=runCatching{XexAnalyzer.inspect(file)}
        val x=result.getOrNull()
        if(x==null){message("XEX analyzer",result.exceptionOrNull()?.message?:"Invalid header");return}
        fun enc(n:Int?)=when(n){0->"None";1->"Normal";else->"Unknown"}
        fun comp(n:Int?)=when(n){0->"None";1->"Basic";2->"Normal";3->"Delta";else->"Unknown"}
        val rows=listOf("info" to ("Title ID: "+XexAnalyzer.hex(x.titleId)),"info" to ("Media ID: "+XexAnalyzer.hex(x.mediaId)),
            "info" to ("Entry point: "+XexAnalyzer.hex(x.entryPoint)),"info" to ("Image base: "+XexAnalyzer.hex(x.imageBase)),
            "info" to ("Header: "+x.headerBytes+" bytes / "+x.optionalCount+" entries"),"info" to ("Encryption: "+enc(x.encryption)),
            "info" to ("Compression: "+comp(x.compression)),"info" to ("Import header: "+(x.importBytes?.toString()?:"Unknown")+" bytes"),
            "info" to ("Import name count: "+(x.importNames?.toString()?:"Unknown")),
            "info" to "Read-only metadata; not a validated executable","back" to "Back")
        choose("XEX2 • Executable analyzer",rows){i->if(i==rows.lastIndex)showOptions(item)else inspectXex(item)}
    }
    private fun executionCenter(item:JSONObject?=null){
        val local=coreReady()&&item!=null
        val demo=RecompDemo.available()
        val rows=listOf("disc" to ("Local Xbox 360 JIT: "+if(local)"Available" else "Unavailable / select disc"),
            "gamepad" to ("Native AOT Grid Runner: "+if(demo)"Experimental" else "Unavailable"),
            "play" to "Xbox Cloud Gaming catalog (experimental)","info" to "No commercial native game ports registered","back" to "Back")
        choose("Hybrid Gaming System",rows){i->
            when(i){
                0->if(ExecutionPolicy.available(ExecutionPolicy.Backend.LOCAL_JIT,local,demo)&&item!=null)play(item)else showCoreStatus()
                1->if(ExecutionPolicy.available(ExecutionPolicy.Backend.ORIGINAL_AOT_DEMO,local,demo))startActivity(Intent(this,RecompDemoActivity::class.java))else message("Native demo unavailable","ARM64 integrated release required")
                2->startActivity(Intent(this,CloudActivity::class.java))
                3->executionCenter(item)
                else->if(item!=null)showOptions(item)
            }
        }
    }
    private fun gameSettings(id:String,name:String){
        val config=getSharedPreferences("emu_settings",0)
        choose(name+" • Settings",listOf("settings" to "Graphics and performance","gamepad" to ("Touch controls: "+if(config.getBoolean(id+".touch",true))"On" else "Off"),"speed" to ("FPS overlay: "+if(config.getBoolean(id+".fps",false))"On" else "Off"),"settings" to ("Control opacity: "+config.getInt(id+".opacity",65)+"%"),"speed" to "Last performance report","info" to "Hardware & compatibility","speed" to "Performance lab","settings" to "Vulkan driver manager","speed" to "Smart performance","settings" to "Game cache manager","back" to "Return to library")){i->
            when(i){
                0->graphicsSettings(id,name)
                1->{config.edit().putBoolean(id+".touch",!config.getBoolean(id+".touch",true)).apply();gameSettings(id,name)}
                2->{config.edit().putBoolean(id+".fps",!config.getBoolean(id+".fps",false)).apply();gameSettings(id,name)}
                3->{val opacity=config.getInt(id+".opacity",65);config.edit().putInt(id+".opacity",if(opacity>=100)25 else minOf(100,opacity+25)).apply();gameSettings(id,name)}
                4->performanceReport(id,name)
                5->hardwareMenu{gameSettings(id,name)}
                6->trialMenu(id,name)
                7->driverMenu(id,name)
                8->smartMenu(id,name)
                9->cacheMenu(id,name)
            }
        }
    }
    private fun cacheMenu(id:String,name:String){
        if(working)return
        val cache=GameCache(this,id)
        working=true;coverStatus="Reading cache information…";render()
        io.execute{
            val status=runCatching{
                GameCache.acquire(this).use{
                    listOf(cache.size(cache.active()),cache.size(cache.backup()))
                }
            }
            runOnUiThread{working=false;coverStatus="";if(isFinishing||isDestroyed)return@runOnUiThread
                render()
                val sizes=status.getOrNull()
                if(sizes==null){message("Cache unavailable",status.exceptionOrNull()?.message?:"Close the running game");return@runOnUiThread}
                fun fmt(bytes:Long)=android.text.format.Formatter.formatFileSize(this,bytes)
                val rows=listOf("settings" to ("Cache mode: "+if(cache.enabled)"Isolated" else "Original / shared"),
                    "info" to ("Managed system cache: "+fmt(sizes[0])),
                    "info" to ("Backup: "+fmt(sizes[1])),
                    "settings" to "Reset isolated cache (keep backup)",
                    "back" to "Restore previous cache",
                    "trash" to "Delete inactive cache backups",
                    "info" to "Original cache and saves are not modified",
                    "back" to "Back")
                choose(name+" • Cache manager",rows){i->
                    when(i){
                        0->choose("Cache mode",listOf("info" to "Isolated mode starts cold. Original cache stays intact.","settings" to "Switch mode for next launch","back" to "Cancel")){j->if(j==1)cache.toggle();cacheMenu(id,name)}
                        3,4,5->{
                            val title=when(i){3->"Reset managed cache?";4->"Restore backup?";else->"Delete inactive cache backups?"}
                            choose(title,listOf("info" to "Only managed caches are affected; never saves.","settings" to "Confirm","back" to "Cancel")) confirm@{j->
                                if(j!=1){cacheMenu(id,name);return@confirm}
                                working=true;io.execute{
                                    val result=runCatching{when(i){3->cache.reset();4->cache.restore();else->cache.purgeBackup()}}
                                    runOnUiThread{working=false;if(!isFinishing&&!isDestroyed){Toast.makeText(this,result.exceptionOrNull()?.message?:"Cache operation complete",Toast.LENGTH_LONG).show();cacheMenu(id,name)}}
                                }
                            }
                        }
                        7->gameSettings(id,name)
                        else->cacheMenu(id,name)
                    }
                }
            }
        }
    }
    private fun smartMenu(id:String,name:String){
        val graphics=GameGraphics(getSharedPreferences("emu_settings",0),id)
        val history=TrialHistory(this,id)
        val reports=history.reports()
        val hw=HardwareProbe.inspect(this)
        val base=File(getExternalFilesDir("compose")?:filesDir,"xenia-canary.config.toml")
        val version=packageManager.getPackageInfo(packageName,0).versionName.orEmpty()
        val backend=if(packageName.endsWith(".corelab"))"Xendroid+ lab" else "XenDroid"
        val cohort=runCatching{
            val tmp=File.createTempFile("smart-baseline",".toml",cacheDir)
            try{
                graphics.writeSession(base,tmp,hw.profile,0,cachePath=GameCache(this,id).selected()?.absolutePath)
                TrialHistory.cohort(SessionPerformance.hash(tmp),version,backend,hw.gpu,Build.MANUFACTURER+" "+Build.MODEL,Build.VERSION.SDK_INT)
            }finally{tmp.delete()}
        }.getOrDefault("")
        val current=runCatching{graphics.effectiveSplit(base)}.getOrNull()
        val samples=history.samples()
        val choices=SmartPerformance.choices(samples,cohort)
        val rec=current?.let{SmartPerformance.recommend(samples,cohort,it)}
        val rows=mutableListOf<Pair<String,String>>()
        val actions=mutableListOf<()->Unit>()
        fun add(icon:String,text:String,action:()->Unit={smartMenu(id,name)}){rows.add(icon to text);actions.add(action)}
        add("info","Current draw split: "+(current?.toString()?:"Unknown"))
        add("speed","Run controlled performance test"){trialMenu(id,name)}
        add("info","Review trial history ("+reports.size+")"){reviewTrials(id,name,0)}
        for(split in PerformanceTrial.splits){
            val count=samples.count{it.split==split&&SmartPerformance.eligible(it,cohort)}
            val choice=choices.firstOrNull{it.split==split}
            add("speed",if(choice==null)"$split draws: $count reviewed / 3 needed" else String.format(java.util.Locale.US,"%d draws: %.1f FPS median (3 runs)",split,choice.median))
        }
        if(rec!=null){
            add("settings",String.format(java.util.Locale.US,"Recommend %d draws (+%.1f%% sampled FPS)",rec.winner.split,rec.improvement)){
                choose("Apply measured setting?",listOf("info" to "Only draw split changes; undo is available.","settings" to "Apply "+rec.winner.split+" draws","back" to "Cancel")){i->
                    if(i==1)graphics.applyMeasuredSplit(rec.winner.split)
                    smartMenu(id,name)
                }
            }
        }else add("info","No reliable improvement yet (minimum 10% gain).")
        if(graphics.canUndoSplit())add("back","Undo measured setting"){graphics.undoMeasuredSplit();smartMenu(id,name)}
        add("back","Back"){gameSettings(id,name)}
        choose(name+" • Smart Performance",rows){actions[it]()}
    }
    private fun reviewTrials(id:String,name:String,page:Int){
        val history=TrialHistory(this,id)
        val all=history.reports()
        val start=(page*5).coerceIn(0,(all.size-1).coerceAtLeast(0))
        val visible=all.drop(start).take(5)
        val rows=visible.map{r->
            val fps=r.optDouble("averageSampleFps")
            "speed" to String.format(java.util.Locale.US,"%d draws • %.1f FPS • %s",r.optInt("trialSplit"),fps,if(history.approved(r))"Reviewed" else "Unreviewed")
        }.toMutableList()
        rows.add("left" to "Previous page");rows.add("right" to "Next page");rows.add("back" to "Back")
        choose("Review trials • "+(start+1).coerceAtMost(all.size)+" / "+all.size,rows){i->
            when{
                i<visible.size->{
                    val report=visible[i]
                    choose("Review session",listOf("info" to ("Samples: "+report.optInt("samples")+" • Thermal: "+report.optInt("thermalStatus")),"info" to "Same scene, warm cache, no visual or audio issues?","settings" to "Confirm valid trial","trash" to "Exclude / revoke approval","back" to "Back")){j->
                        if(j==2)history.review(report,true)
                        if(j==3)history.review(report,false)
                        reviewTrials(id,name,page)
                    }
                }
                i==visible.size->reviewTrials(id,name,(page-1).coerceAtLeast(0))
                i==visible.size+1->reviewTrials(id,name,if(start+5<all.size)page+1 else page)
                else->smartMenu(id,name)
            }
        }
    }
    private fun driverMenu(id:String,name:String){
        val item=discs().firstOrNull{it.optString("file")==id}?:return
        val hw=HardwareProbe.inspect(this)
        val installed=drivers.list()
        val compatible=hw.profile.family==HardwarePolicy.Family.ADRENO&&hw.arm64&&hw.vulkan&&Build.VERSION.SDK_INT>=29
        val rows=mutableListOf("play" to "Play with system driver (default)","insert" to "Import trusted AdrenoTools ZIP")
        installed.forEach{rows.add("settings" to (it.name+" • "+it.version))}
        rows.add("info" to if(compatible)"Adreno detected; driver compatibility not guaranteed." else "Requires detected Adreno GPU. Run a system session first.")
        rows.add("back" to "Back")
        choose(name+" • Vulkan drivers",rows){i->
            when{
                i==0->play(item)
                i==1->choose("Import native driver",listOf("info" to "Native code runs with app permissions. Use trusted sources only.","insert" to "Choose trusted ZIP","back" to "Cancel")){j->
                    if(j==1&&!working){pendingDriverGame=id;startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},503)}else driverMenu(id,name)
                }
                i in 2 until 2+installed.size->{
                    val selected=installed[i-2]
                    choose(selected.name,listOf("info" to ("Android API "+selected.minApi+"+ • SHA-256 "+selected.sha256.take(12)),"play" to "Test this driver once","trash" to "Remove driver","back" to "Back")){j->
                        when(j){
                            1->if(compatible&&Build.VERSION.SDK_INT>=selected.minApi)choose("Experimental driver",listOf("info" to "May crash or render incorrectly. Normal Play uses system driver.","play" to "Launch once","back" to "Cancel")){k->if(k==1)play(item,driverId=selected.id)else driverMenu(id,name)}else message("Driver unavailable","Adreno GPU or Android requirements not met")
                            2->choose("Remove driver?",listOf("back" to "Keep driver","trash" to "Remove imported driver only")){k->if(k==1)drivers.remove(selected.id);driverMenu(id,name)}
                            else->driverMenu(id,name)
                        }
                    }
                }
                i==rows.lastIndex->gameSettings(id,name)
                else->driverMenu(id,name)
            }
        }
    }
    private fun importDriver(uri:Uri,id:String){
        if(working)return
        working=true;coverStatus="Validating Vulkan driver…";render()
        io.execute{
            val result=runCatching{contentResolver.openInputStream(uri)!!.use{drivers.importZip(it)}}
            runOnUiThread{working=false;coverStatus="";if(!isFinishing&&!isDestroyed){
                render()
                val name=discs().firstOrNull{it.optString("file")==id}?.optString("name")?:return@runOnUiThread
                Toast.makeText(this,if(result.isSuccess)"Driver imported; select it to test once." else ("Import failed: "+(result.exceptionOrNull()?.message?:"Invalid ZIP")),Toast.LENGTH_LONG).show()
                driverMenu(id,name)
            }}
        }
    }
    private fun trialMenu(id:String,name:String){
        val item=discs().firstOrNull{it.optString("file")==id}?:return
        val latest=SessionPerformance.trial(SessionPerformance.read(this,id))
        val previous=SessionPerformance.trial(SessionPerformance.read(this,id,true))
        val rows=PerformanceTrial.splits.map{"speed" to ("Test Vulkan draw split: "+it)}.toMutableList()
        rows.add("info" to "30 valid warm-up samples + 120 measured samples")
        rows.add("info" to if(latest!=null&&previous!=null)PerformanceTrial.compare(previous,latest) else "Run two different tests to compare.")
        rows.add("info" to PerformanceTrial.guidance(item.optString("titleId")))
        rows.add("back" to "Back")
        choose(name+" • Performance lab",rows){i->
            if(i in PerformanceTrial.splits.indices) {
                val split=PerformanceTrial.splits[i]
                choose("Test "+split+" draws",listOf("info" to "Same scene and warm cache; cool device before test.","play" to "Start test (no saved setting changes)","back" to "Cancel")){j->if(j==1)play(item,split)else trialMenu(id,name)}
            } else if(i==rows.lastIndex)gameSettings(id,name)else trialMenu(id,name)
        }
    }
    private fun hardwareMenu(back:()->Unit){
        val device=HardwareProbe.inspect(this)
        val profile=device.profile
        val rows=listOf(
            "info" to ("GPU: "+device.gpu),
            "info" to ("SoC: "+device.soc),
            "info" to ("RAM: "+device.ramMiB+" MiB / free "+device.availableMiB+" MiB"),
            "info" to ("CPU threads available: "+device.cores),
            "info" to ("ARM64: "+device.arm64+" • Vulkan: "+device.vulkan),
            "settings" to ("Auto tier: "+profile.tier.name),
            "settings" to ("Auto shader threads: "+(profile.threads?.toString()?:"Core default")),
            "info" to profile.rationale,
            "back" to "Back"
        )
        choose("Hardware & compatibility",rows){i->if(i==rows.lastIndex)back()else hardwareMenu(back)}
    }
    private fun performanceReport(id:String,name:String){
        val report=SessionPerformance.read(this,id)
        val previous=SessionPerformance.read(this,id,true)
        fun format(key:String)=if(report==null||report.isNull(key))"Unavailable" else String.format(java.util.Locale.US,"%.1f",report.optDouble(key))
        val rows=mutableListOf<Pair<String,String>>()
        if(report==null)rows.add("info" to "Play a game to collect performance samples.")
        else {
            rows.add("speed" to ("Mean sampled FPS: "+format("averageSampleFps")))
            rows.add("speed" to ("Lowest sampled FPS: "+format("lowestSampleFps")))
            rows.add("speed" to ("Mean sampled frame interval: "+format("averageSampleFrameMs")+" ms"))
            rows.add("info" to ("Thermal status: "+report.optInt("thermalStatus",-1)+" • Samples: "+report.optInt("samples")))
            rows.add("info" to ("Core: "+report.optString("backend","Legacy report")))
            rows.add("info" to ("GPU: "+report.optString("gpu","Unknown")))
            rows.add("info" to ("Driver requested: "+report.optString("requestedDriver","Unknown")))
            rows.add("info" to ("Profile: "+report.optString("graphicsProfile","Unknown")))
            rows.add("info" to HardwarePolicy.advice(report.optDouble("averageSampleFps"),report.optInt("samples"),report.optInt("thermalStatus",-1)))
            if(previous!=null)rows.add("speed" to ("Previous sampled FPS: "+String.format(java.util.Locale.US,"%.1f",previous.optDouble("averageSampleFps"))))
            val t=SessionPerformance.trial(report);val prev=SessionPerformance.trial(previous)
            if(t!=null){rows.add("speed" to ("Trial draw split: "+t.split));if(prev!=null)rows.add("info" to PerformanceTrial.compare(prev,t))}
            rows.add("info" to "Copy diagnostic report")
        }
        rows.add("back" to "Back")
        choose(name+" • Performance",rows){i->
            if(report!=null&&i==rows.lastIndex-1){
                val payload=JSONObject().put("game",name).put("latest",report).put("previous",previous?:JSONObject.NULL)
                val clipboard=getSystemService(android.content.ClipboardManager::class.java)
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("DashX360 performance",payload.toString(2)))
                Toast.makeText(this,"Diagnostic report copied",Toast.LENGTH_SHORT).show()
            }
            gameSettings(id,name)
        }
    }
    private fun graphicsSettings(id:String,name:String){
        val graphics=GameGraphics(getSharedPreferences("emu_settings",0),id)
        fun on(v:Boolean)=if(v)"On" else "Off"
        val hardware=HardwareProbe.inspect(this).profile
        val choices=listOf(
            "settings" to ("Preset: "+graphics.profile+if(graphics.profile=="Auto")" / "+hardware.tier.name else ""),
            "image" to "Render scale: "+graphics.scale+"x",
            "speed" to "Frame limit: "+graphics.fpsName(),
            "image" to "Guest display: "+graphics.displayName(),
            "speed" to "Async shader skip: "+on(graphics.async),
            "settings" to "Guest refresh cap: "+on(graphics.vsync),
            "settings" to "Shader cache: "+on(graphics.shaders),
            "settings" to "Advanced performance",
            "back" to "Back (applies on next launch)"
        )
        choose(name+" • Graphics",choices){i->
            when(i){
                0->choose("Graphics preset",listOf("settings" to "Auto / detect hardware","settings" to "Default / inherit core settings","speed" to "Performance • 1x / 30 FPS","image" to "Quality • 1x / 60 FPS","gamepad" to "Compatibility • no async skipping")){j->graphics.preset(listOf("Auto","Default","Performance","Quality","Compatibility")[j]);graphicsSettings(id,name)}
                1->{graphics.cycleScale();graphicsSettings(id,name)}
                2->{graphics.cycleFps();graphicsSettings(id,name)}
                3->{graphics.cycleDisplay();graphicsSettings(id,name)}
                4->{graphics.toggle("async");graphicsSettings(id,name)}
                5->{graphics.toggle("vsync");graphicsSettings(id,name)}
                6->{graphics.toggle("shaders");graphicsSettings(id,name)}
                7->advancedGraphics(id,name)
                8->gameSettings(id,name)
            }
        }
    }
    private fun advancedGraphics(id:String,name:String){
        val graphics=GameGraphics(getSharedPreferences("emu_settings",0),id)
        choose(name+" • Advanced",listOf(
            "settings" to ("Shader pipeline threads: "+graphics.threads),
            "settings" to ("Audio queued frames: "+graphics.audioFrames),
            "speed" to ("Vulkan draw split: "+graphics.splitDraws),
            "info" to "1x required with UMA readback (mobile default)",
            "settings" to "Native pipeline tuning",
            "info" to "Native recompilation laboratory",
            "back" to "Back"
        )){i->
            when(i){0->{graphics.cycleThreads();advancedGraphics(id,name)};1->{graphics.cycleAudio();advancedGraphics(id,name)};2->{graphics.cycleSplit();advancedGraphics(id,name)};3->advancedGraphics(id,name);4->nativeTuning(id,name);5->recompInfo(id,name);6->graphicsSettings(id,name)}
        }
    }
    private fun nativeTuning(id:String,name:String){
        val g=GameGraphics(getSharedPreferences("emu_settings",0),id)
        fun on(v:Boolean)=if(v)"On" else "Off"
        choose(name+" • Native pipeline",listOf(
            "settings" to ("Dynamic pipeline state: "+on(g.dynamicPipeline)),
            "settings" to ("Avoid geometry shaders: "+on(g.avoidGeometry)),
            "settings" to ("Dedicated XMA decode: "+on(g.dedicatedAudio)),
            "settings" to ("Quiet native logging: "+on(g.quietLogging)),
            "settings" to "Reset pipeline defaults",
            "info" to "Experimental; verify visuals and audio after restart",
            "back" to "Back"
        )){i->
            when(i){0->g.toggleNative("dynamicPipeline");1->g.toggleNative("avoidGeometry");2->g.toggleNative("dedicatedAudio");3->g.toggleQuietLogging();4->g.resetNative();6->{advancedGraphics(id,name);return@choose}}
            nativeTuning(id,name)
        }
    }
    private fun recompInfo(id:String,name:String){
        choose("Native Recomp Lab",listOf("info" to "PPC AOT: loops, branches, bounded guest memory","play" to "Run built-in ARM64 self-test","play" to "Play original Grid Runner demo","info" to "No commercial native ports installed","back" to "Back")){i->
            if(i==1){
                val result=RecompSelfTest.execute()
                choose("ARM64 self-test",listOf("info" to result,"back" to "Back")){recompInfo(id,name)}
            }else if(i==2){if(RecompDemo.available())startActivity(Intent(this,RecompDemoActivity::class.java))else message("Demo unavailable","ARM64 integrated release required")}else if(i==4)advancedGraphics(id,name)else recompInfo(id,name)
        }
    }
    private fun importCover(uri:Uri,id:String){
        if(working||discs().none{it.optString("file")==id})return
        working=true
        io.execute{
            val tmp=File(covers,id+".tmp")
            val ok=runCatching{
                val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                contentResolver.openInputStream(uri)!!.use{BitmapFactory.decodeStream(it,null,bounds)}
                require(bounds.outWidth>0&&bounds.outHeight>0)
                var sample=1
                while(bounds.outWidth/sample>768||bounds.outHeight/sample>1024)sample*=2
                val bitmap=contentResolver.openInputStream(uri)!!.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Invalid picture")
                try{tmp.outputStream().use{require(bitmap.compress(Bitmap.CompressFormat.JPEG,88,it))};require(tmp.renameTo(coverFile(id)))}finally{bitmap.recycle()}
            }.isSuccess
            tmp.delete()
            runOnUiThread{working=false;if(!isFinishing&&!isDestroyed){if(ok){notifyAward("custom_cover");render()}else Toast.makeText(this,"Cover could not be imported",Toast.LENGTH_LONG).show()}}
        }
    }
    private val tray get()=prefs.getString("inserted","")?: ""
    private fun inserted():JSONObject?=discs().firstOrNull{it.optString("file")==tray}
    private fun play(item:JSONObject,trialSplit:Int?=null,driverId:String?=null){
        if(working)return
        val file=File(folder,item.optString("file"))
        if(!file.isFile){Toast.makeText(this,"Disc missing",Toast.LENGTH_SHORT).show();return}
        prefs.edit().putString("inserted",file.name).apply()
        if(coreReady())startActivity(Intent(this,NativeDiscActivity::class.java).putExtra("path",file.absolutePath).putExtra("name",item.optString("name")).apply{if(trialSplit!=null)putExtra("trialSplit",trialSplit);if(driverId!=null)putExtra("driverId",driverId)})
        else showCoreStatus()
        render()
    }
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun discs():List<JSONObject> = runCatching{val a=JSONArray(prefs.getString("items","[]")?:"[]");(0 until a.length()).map{a.getJSONObject(it)}}.getOrDefault(emptyList())
    private fun save(items:List<JSONObject>){prefs.edit().putString("items",JSONArray(items).toString()).apply()}
    private fun coreIncluded():Boolean=runCatching{Class.forName("xendroid.compose.Emulator",false,classLoader);true}.getOrDefault(false)
    private fun coreReady():Boolean=Build.SUPPORTED_ABIS.contains("arm64-v8a")&&Build.VERSION.SDK_INT>=29&&packageManager.hasSystemFeature("android.hardware.vulkan.version")&&coreIncluded()
    private fun showCoreStatus(){hardwareMenu{}}
    private fun visibleDiscs()=discs().filter{(!favoritesOnly||it.optBoolean("favorite"))&&it.optString("name").contains(filter,true)}.let{if(sortMode==1)it.asReversed()else it.sortedBy{g->g.optString("name").lowercase()}}
    private fun selectFile(){if(!working)startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},501)}
    private fun filterMenu(){
        choose("Show me",listOf("disc" to "All games","star" to "Favorites","filter" to "Recent imports","filter" to "Search titles")){i->
            when(i){0->{favoritesOnly=false;sortMode=0;filter=""};1->{favoritesOnly=true;filter=""};2->{favoritesOnly=false;filter="";sortMode=1};3->{val q=EditText(this).apply{setSingleLine(true);setText(filter)};AlertDialog.Builder(this).setTitle("Search library").setView(q).setPositiveButton("Search"){_,_->filter=q.text.toString();favoritesOnly=false;render()}.setNegativeButton("Back",null).show()}};render()
        }
    }
    private fun action(i:Int){
        when(i){
            0->selectFile()
            1->inserted()?.let{play(it)}?:selectFile()
            2->if(!working&&inserted()!=null){prefs.edit().remove("inserted").apply();notifyAward("first_eject");render()}
            3->downloadCovers(true)
            4->filterMenu()
            5->executionCenter(inserted())
            6->if(!working)finish()
        }
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state);window.decorView.systemUiVisibility=5894
        if(Build.VERSION.SDK_INT>=28){val attrs=window.attributes;attrs.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;window.attributes=attrs}
        root=FrameLayout(this);libraryView=LibraryView();root.addView(libraryView,FrameLayout.LayoutParams(-1,-1));setContentView(root);render();libraryView.requestFocus()
        libraryView.postDelayed({if(!isFinishing&&!isDestroyed&&!coverAttempted){coverAttempted=true;downloadCovers(false)}},450)
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){super.onWindowFocusChanged(hasFocus);if(hasFocus)window.decorView.systemUiVisibility=5894}
    private fun render(){if(::libraryView.isInitialized){libraryView.reload();libraryView.invalidate()}}
    private inner class LibraryView:View(this@DiscLibraryActivity){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val font=Typeface.create("sans-serif-light",0)
        private var data=emptyList<JSONObject>()
        private var selected=0;private var toolbar=false;private var tool=0
        private var scroll=0f;private var animator:android.animation.ValueAnimator?=null
        private var scale=1f;private var ox=0f;private var oy=0f
        private var downX=0f;private var downY=0f;private var downAt=0L
        private val labels=listOf("Insert disc","Play disc","Eject","Covers","Filter","Execution center","Back")
        private val icons=listOf("insert","play","eject","image","filter","info","back")
        init{isFocusableInTouchMode=true;isClickable=true;contentDescription="Xbox 360 game library"}
        fun reload(){
            data=visibleDiscs();val idx=data.indexOfFirst{it.optString("file")==focusedId}
            selected=if(idx>=0)idx else selected.coerceIn(0,(data.size-1).coerceAtLeast(0))
            if(data.isEmpty())toolbar=true
            updateScroll(false);invalidate()
        }
        private fun updateScroll(animated:Boolean){
            focusedId=data.getOrNull(selected)?.optString("file").orEmpty()
            val target=((selected-1).coerceAtLeast(0)*196f).coerceAtMost((data.size*196f-754f).coerceAtLeast(0f))
            animator?.cancel()
            if(animated){animator=android.animation.ValueAnimator.ofFloat(scroll,target).apply{duration=180;interpolator=android.view.animation.DecelerateInterpolator();addUpdateListener{scroll=it.animatedValue as Float;postInvalidateOnAnimation()};start()}}else scroll=target
        }
        private fun fill(c:Canvas,l:Float,t:Float,r:Float,b:Float,col:Int){p.shader=null;p.color=col;p.style=Paint.Style.FILL;c.drawRect(l,t,r,b,p)}
        private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,col:Int=Color.WHITE){p.shader=null;p.color=col;p.typeface=font;p.textSize=size;p.textAlign=Paint.Align.LEFT;c.drawText(s,x,y,p)}
        private fun fit(c:Canvas,s:String,x:Float,y:Float,size:Float,max:Float,col:Int=Color.WHITE){p.typeface=font;p.textSize=size;val v=if(p.measureText(s)<=max)s else s.take(p.breakText(s,true,(max-20).coerceAtLeast(1f),null))+"…";text(c,v,x,y,size,col)}
        private fun wrap(c:Canvas,s:String,x:Float,y:Float,size:Float,max:Float,col:Int,maxLines:Int=3){p.typeface=font;p.textSize=size;var line="";var n=0;for(word in s.split(" ")){val next=if(line.isEmpty())word else "$line $word";if(line.isNotEmpty()&&p.measureText(next)>max){fit(c,line,x,y+n*size*1.25f,size,max,col);n++;if(n>=maxLines)return;line=word}else line=next};if(n<maxLines)fit(c,line,x,y+n*size*1.25f,size,max,col)}
        override fun onDraw(c:Canvas){
            super.onDraw(c);p.shader=LinearGradient(0f,0f,0f,height.toFloat().coerceAtLeast(1f),intArrayOf(0xFF3C4143.toInt(),0xFF666B6D.toInt(),0xFFC7C9C8.toInt()),floatArrayOf(0f,.45f,1f),Shader.TileMode.CLAMP);c.drawRect(0f,0f,width.toFloat(),height.toFloat(),p);p.shader=null
            scale=minOf(width/1280f,height/720f).coerceAtLeast(.01f);ox=(width-1280*scale)/2;oy=(height-720*scale)/2;c.save();c.translate(ox,oy);c.scale(scale,scale)
            text(c,"games",75f,68f,30f,0xFFCFD5D6.toInt());text(c,"My Games",75f,120f,44f)
            fit(c,if(coreReady())"Xbox 360 • integrated core" else "Xbox 360 • compatibility check required",760f,78f,21f,448f)
            fit(c,inserted()?.let{"Disc inserted: "+it.optString("name")}?: "Tray empty",75f,154f,21f,1100f)
            for(i in labels.indices){val x=75f+i*163f;val active=toolbar&&tool==i;fill(c,x,175f,x+157f,233f,if(active)0xFF028D02.toInt() else 0xFF596163.toInt());MetroIcons.draw(c,p,icons[i],x+9,191f,23f,Color.WHITE);fit(c,labels[i],x+41,211f,18f,111f)}
            val left=75f;val top=262f;val right=832f
            c.save();c.clipRect(left,top-7,right,588f)
            if(data.isEmpty()){
                MetroIcons.draw(c,p,"disc",108f,331f,80f,0xFFE6EBEC.toInt())
                text(c,"Your virtual drive is empty",205f,366f,30f)
                text(c,"Insert your own ISO, XEX or ZAR to begin.",205f,407f,21f)
            }
            data.forEachIndexed{i,item->
                val x=left+i*196f-scroll+5f;if(x+188<left||x>right)return@forEachIndexed
                val active=!toolbar&&i==selected;val col=if(active)0xFF028D02.toInt() else 0xFFF0F3F3.toInt()
                fill(c,x,top,x+188,top+314,col)
                fill(c,x+5,top+5,x+183,top+35,0xFF028D02.toInt());text(c,"XBOX 360",x+17,top+27,20f)
                val bmp=image(item.optString("file"))
                val art=RectF(x+5,top+35,x+183,top+252)
                if(bmp!=null){val ratio=maxOf(art.width()/bmp.width,art.height()/bmp.height);val ww=bmp.width*ratio;val hh=bmp.height*ratio;c.save();c.clipRect(art);p.color=Color.WHITE;c.drawBitmap(bmp,null,RectF(art.centerX()-ww/2,art.centerY()-hh/2,art.centerX()+ww/2,art.centerY()+hh/2),p);c.restore()}
                else{fill(c,art.left,art.top,art.right,art.bottom,0xFFD7DEDF.toInt());MetroIcons.draw(c,p,"disc",art.centerX()-34,art.centerY()-34,68f,0xFF747E81.toInt())}
                val fg=if(active)Color.WHITE else 0xFF333638.toInt()
                wrap(c,item.optString("catalogTitle").ifBlank{item.optString("name")},x+9,top+273,19f,169f,fg,2)
                if(item.optBoolean("favorite")){fill(c,x+149,top+38,x+180,top+69,0xCC333638.toInt());MetroIcons.draw(c,p,"star",x+153,top+42,23f,Color.WHITE)}
            }
            c.restore()
            fill(c,850f,top,1210f,576f,0xFFE7ECEC.toInt());fill(c,850f,top,1210f,top+5,0xFF028D02.toInt())
            val item=data.getOrNull(selected)
            val dark=0xFF333638.toInt()
            if(item!=null){
                wrap(c,item.optString("catalogTitle").ifBlank{item.optString("name")},872f,top+45,27f,316f,dark,2)
                text(c,"Game details",872f,top+118,19f,0xFF667073.toInt())
                fit(c,"Format: "+File(item.optString("file")).extension.uppercase(),872f,top+150,20f,315f,dark)
                fit(c,"Size: "+android.text.format.Formatter.formatFileSize(this@DiscLibraryActivity,File(folder,item.optString("file")).length()),872f,top+178,20f,315f,dark)
                fit(c,"Title ID: "+item.optString("titleId","Unknown"),872f,top+206,20f,315f,dark)
                fit(c,if(item.optString("file")==tray)"Inserted in virtual drive" else "Ready to insert",872f,top+250,20f,315f,dark)
                text(c,"X  Game options",872f,top+288,19f,dark)
            }else{MetroIcons.draw(c,p,"info",872f,top+24,36f,dark);wrap(c,"Add a game to your virtual library.",872f,top+95,25f,310f,dark)}
            if(working||coverStatus.isNotEmpty())fit(c,if(importPercent>=0)"Inserting disc: $importPercent%" else if(coverStatus.isNotEmpty())coverStatus else "Working…",75f,621f,20f,1100f)
            if(data.size>4){val w=754f*minOf(1f,4f/data.size);val max=(data.size*196f-754f).coerceAtLeast(1f);fill(c,75f,590f,829f,594f,0x55777777);fill(c,75f+(754f-w)*scroll/max,590f,75f+(754f-w)*scroll/max+w,594f,Color.WHITE)}
            text(c,"A  Select",75f,675f,20f);text(c,"B  Back",220f,675f,20f);text(c,"X  Options",355f,675f,20f);text(c,"Y  Filter",520f,675f,20f)
            fit(c,(if(data.isEmpty())0 else selected+1).toString()+" / "+data.size,1090f,675f,20f,120f)
            c.restore()
        }
        private fun move(delta:Int){if(toolbar)tool=(tool+delta).coerceIn(0,labels.lastIndex)else{selected=(selected+delta).coerceIn(0,(data.size-1).coerceAtLeast(0));updateScroll(true)};invalidate()}
        private fun activate(){if(toolbar)action(tool)else data.getOrNull(selected)?.let{play(it)}}
        override fun onKeyDown(key:Int,e:KeyEvent):Boolean{
            when(key){
                KeyEvent.KEYCODE_DPAD_LEFT->move(-1);KeyEvent.KEYCODE_DPAD_RIGHT->move(1)
                KeyEvent.KEYCODE_DPAD_UP->{toolbar=true;invalidate()};KeyEvent.KEYCODE_DPAD_DOWN->{if(data.isNotEmpty())toolbar=false;invalidate()}
                KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->if(e.repeatCount==0)activate()
                KeyEvent.KEYCODE_BUTTON_X->if(e.repeatCount==0)data.getOrNull(selected)?.let{showOptions(it)}
                KeyEvent.KEYCODE_BUTTON_Y->if(e.repeatCount==0)filterMenu()
                KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BACK,KeyEvent.KEYCODE_ESCAPE->if(!working)finish()
                else->return super.onKeyDown(key,e)
            };return true
        }
        override fun onTouchEvent(e:MotionEvent):Boolean{
            val x=(e.x-ox)/scale;val y=(e.y-oy)/scale
            if(e.actionMasked==MotionEvent.ACTION_DOWN){downX=x;downY=y;downAt=android.os.SystemClock.uptimeMillis();return true}
            if(e.actionMasked==MotionEvent.ACTION_UP){
                if(kotlin.math.abs(x-downX)>55&&downY in 250f..580f){toolbar=false;move(if(x<downX)1 else -1);return true}
                when{
                    y in 175f..233f&&x>=75f->{val i=((x-75)/163).toInt();if(i in labels.indices){tool=i;toolbar=true;activate()}}
                    y in 262f..576f&&x in 75f..832f->{val i=((x-75+scroll)/196).toInt();if(i in data.indices){selected=i;toolbar=false;updateScroll(true);if(android.os.SystemClock.uptimeMillis()-downAt>450)showOptions(data[i])else play(data[i])}}
                    y in 262f..576f&&x in 850f..1210f->data.getOrNull(selected)?.let{showOptions(it)}
                    y>=640f->when{ x<200->activate();x<350->if(!working)finish();x<500->data.getOrNull(selected)?.let{showOptions(it)};x<650->filterMenu()}
                };invalidate()
            };return true
        }
        override fun onDetachedFromWindow(){animator?.cancel();super.onDetachedFromWindow()}
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data);val uri=data?.data?:return
        if(result!=RESULT_OK||working)return
        if(request==503){val id=pendingDriverGame?:return;pendingDriverGame=null;importDriver(uri,id);return}
        if(request==502){val id=pendingCover?:return;pendingCover=null;importCover(uri,id);return}
        if(request!=501)return
        val name=contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}?: "disc"
        val ext=name.substringAfterLast('.',"").lowercase()
        if(ext !in listOf("iso","xex","zar")){Toast.makeText(this,"Select ISO, XEX or ZAR",Toast.LENGTH_LONG).show();return}
        working=true
        val progress=ProgressDialog(this).apply{setTitle("Inserting disc");setMessage("Copying your game to the virtual drive");setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);isIndeterminate=true;setCancelable(false);show()}
        activeProgress=progress
        val size=runCatching{contentResolver.query(uri,arrayOf(OpenableColumns.SIZE),null,null,null)?.use{if(it.moveToFirst()&&!it.isNull(0))it.getLong(0)else -1L}?:-1L}.getOrDefault(-1L)
        io.execute{
            val out=File(folder,UUID.randomUUID().toString()+"."+ext)
            val ok=runCatching{
                if(size>0)require(folder.usableSpace>size+64L*1024*1024)
                var copied=0L;var last=-1
                contentResolver.openInputStream(uri)!!.use{input->out.outputStream().use{dest->val buf=ByteArray(1024*1024);while(true){if(Thread.currentThread().isInterrupted)error("Cancelled");val n=input.read(buf);if(n<0)break;dest.write(buf,0,n);copied+=n;if(size>0){val percent=(copied*100/size).toInt().coerceIn(0,100);if(percent!=last){last=percent;runOnUiThread{if(!isDestroyed&&progress.isShowing){progress.isIndeterminate=false;progress.max=100;progress.progress=percent}}}}}}}
                if(size>0)require(copied==size)
                require(out.length()>0)
            }.isSuccess
            if(!ok)out.delete()
            if(ok){save(discs()+JSONObject().put("name",name.substringBeforeLast('.')).put("file",out.name));prefs.edit().putString("inserted",out.name).apply()}
            runOnUiThread{working=false;if(!isDestroyed&&!isFinishing){progress.dismiss();activeProgress=null;if(ok){notifyAward("first_disc");if(discs().size>=3)notifyAward("disc_collection")};render();if(ok)downloadCovers(false);Toast.makeText(this,if(ok)"Disc inserted" else "Import failed: check available storage",Toast.LENGTH_LONG).show()}}
        }
    }
    override fun onDestroy(){activeProgress?.dismiss();activeProgress=null;imageWorker.shutdownNow();io.shutdownNow();super.onDestroy()}
}
