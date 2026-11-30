package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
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
    private lateinit var column:LinearLayout
    private var working=false
    private val catalog by lazy{CoverCatalog(this)}
    private var coverAttempted=false
    private var sortMode=0
    private var favoritesOnly=false
    private var filter=""
    private var activeProgress:ProgressDialog?=null
    private var pendingCover:String?=null
    private val awards by lazy{LocalAchievements(this)}
    private val covers by lazy{File(filesDir,"disc-covers").apply{mkdirs()}}
    private fun coverFile(id:String)=File(covers,id+".jpg")
    private fun notifyAward(id:String){awards.unlock(id)?.let{AchievementNotice.show(this,it.title,it.points)}}
    private fun downloadCovers(manual:Boolean){
        if(working)return
        val missing=discs().filter{!coverFile(it.optString("file")).isFile}
        if(missing.isEmpty()){if(manual)Toast.makeText(this,"All covers are present",Toast.LENGTH_SHORT).show();return}
        working=true
        if(manual)Toast.makeText(this,"Looking for missing Xbox 360 covers…",Toast.LENGTH_SHORT).show()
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
            runOnUiThread{working=false;if(!isFinishing&&!isDestroyed){render();if(manual)Toast.makeText(this,if(ok)"$count covers downloaded. Use Search cover for unmatched titles." else "Cover catalog unavailable",Toast.LENGTH_LONG).show()}}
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
        AlertDialog.Builder(this).setTitle(name).setItems(arrayOf("Play disc","Insert without playing","Change cover","Rename","Game details","Remove imported copy","Search cover online","Toggle favorite","Game settings")){_,i->
            when(i){
                0->play(item)
                1->{prefs.edit().putString("inserted",id).apply();render()}
                2->requestCover(id)
                3->{val field=EditText(this).apply{setText(name)};AlertDialog.Builder(this).setTitle("Rename").setView(field).setPositiveButton("Save"){_,_->val n=field.text.toString().trim().take(100);if(n.isNotBlank()){save(discs().map{if(it.optString("file")==id)it.put("name",n)else it});render()}}.setNegativeButton("Cancel",null).show()}
                4->AlertDialog.Builder(this).setTitle(name).setMessage("Title ID: "+item.optString("titleId","Unknown")+"\nPublisher: "+item.optString("publisher","Unknown")+"\nDeveloper: "+item.optString("developer","Unknown")+"\nRelease: "+item.optString("releaseDate","Unknown")+"\nFormat: "+file.extension.uppercase()+"\nSize: "+android.text.format.Formatter.formatFileSize(this,file.length())+"\n"+(if(file.exists())"Local copy available" else "File missing")+"\n"+(if(coreReady())"Experimental core available" else "Native core not included")).setPositiveButton("Back",null).show()
                6->searchCover(item)
                8->gameSettings(id,name)
                7->{save(discs().map{if(it.optString("file")==id)it.put("favorite",!it.optBoolean("favorite"))else it});render()}
                5->AlertDialog.Builder(this).setTitle("Remove imported copy?").setMessage("Your original file is not deleted.").setPositiveButton("Remove"){_,_->if(file.exists()&&!file.delete()){Toast.makeText(this,"Unable to delete local copy",Toast.LENGTH_SHORT).show();return@setPositiveButton};coverFile(id).delete();save(discs().filter{it.optString("file")!=id});if(tray==id)prefs.edit().remove("inserted").apply();render()}.setNegativeButton("Cancel",null).show()
            }
        }.setNegativeButton("Back",null).show()
    }
    private fun gameSettings(id:String,name:String){
        val config=getSharedPreferences("emu_settings",0)
        val values=booleanArrayOf(config.getBoolean(id+".touch",true),config.getBoolean(id+".fps",false))
        AlertDialog.Builder(this).setTitle(name+" • Controller settings").setMultiChoiceItems(arrayOf("Virtual controls (when no physical controller)","FPS counter"),values){_,i,v->values[i]=v}.setPositiveButton("Save"){_,_->config.edit().putBoolean(id+".touch",values[0]).putBoolean(id+".fps",values[1]).commit()}.setNegativeButton("Cancel",null).show()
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
    private fun play(item:JSONObject){
        if(working)return
        val file=File(folder,item.optString("file"))
        if(!file.isFile){Toast.makeText(this,"Disc missing",Toast.LENGTH_SHORT).show();return}
        prefs.edit().putString("inserted",file.name).apply()
        if(coreReady())startActivity(Intent(this,NativeDiscActivity::class.java).putExtra("path",file.absolutePath).putExtra("name",item.optString("name")))
        else showCoreStatus()
        render()
    }
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun discs():List<JSONObject> = runCatching{val a=JSONArray(prefs.getString("items","[]")?:"[]");(0 until a.length()).map{a.getJSONObject(it)}}.getOrDefault(emptyList())
    private fun save(items:List<JSONObject>){prefs.edit().putString("items",JSONArray(items).toString()).apply()}
    private fun coreIncluded():Boolean=runCatching{Class.forName("xendroid.compose.Emulator",false,classLoader);true}.getOrDefault(false)
    private fun coreReady():Boolean=Build.SUPPORTED_ABIS.contains("arm64-v8a")&&Build.VERSION.SDK_INT>=29&&packageManager.hasSystemFeature("android.hardware.vulkan.version")&&coreIncluded()
    private fun showCoreStatus(){
        val root=FrameLayout(this)
        val dialog=android.app.Dialog(this)
        val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(28),dp(20),dp(28),dp(20));setBackgroundColor(0xFFE8ECEE.toInt())}
        panel.addView(TextView(this).apply{text="Xbox 360";textSize=26f;setTextColor(0xFF333638.toInt())})
        panel.addView(TextView(this).apply{text=if(!coreIncluded())"This APK does not contain the emulator. Return to the dashboard and check for a newer integrated release." else "This device does not meet the native core's minimum ARM64, Android 10 and Vulkan requirements.";textSize=18f;setTextColor(0xFF333638.toInt())})
        panel.addView(Button(this).apply{text="Back";isAllCaps=false;setTextColor(Color.WHITE);backgroundTintList=android.content.res.ColorStateList.valueOf(0xFF028D02.toInt());setOnClickListener{dialog.dismiss()}})
        root.addView(panel);dialog.setContentView(root);dialog.show();dialog.window?.setLayout((resources.displayMetrics.widthPixels*.65f).toInt(),-2)
    }
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;render();column.postDelayed({if(!isFinishing&&!isDestroyed&&!coverAttempted){coverAttempted=true;downloadCovers(false)}},450)}
    private fun render(){
        column=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(30,18,30,18);background=android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xFF3C4143.toInt(),0xFFC7C9C8.toInt()))}
        val title=TextView(this).apply{text="games   •   xbox 360 library";textSize=27f;setTextColor(Color.WHITE);typeface=Typeface.create("sans-serif-light",0)}
        column.addView(title)
        column.addView(TextView(this).apply{text=inserted()?.let{"Disc inserted: "+it.optString("name")}?: "Tray empty";setTextColor(Color.WHITE);textSize=18f})
        column.addView(TextView(this).apply{text=if(coreReady())"Experimental integrated ARM64 core • select a disc to play" else if(coreIncluded())"Device requirements not met • ARM64 / Android 10 / Vulkan" else "Emulator not installed in this APK • check System Update";setTextColor(Color.WHITE)})
        val bar=LinearLayout(this)
        fun button(label:String,action:()->Unit){bar.addView(Button(this).apply{text=label;isAllCaps=false;setOnClickListener{action()}})}
        button("Insert disc"){if(!working)startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},501)}
        button("Play disc"){inserted()?.let{play(it)}?:Toast.makeText(this,"Insert a disc first",Toast.LENGTH_SHORT).show()}
        button("Eject"){if(!working&&inserted()!=null){prefs.edit().remove("inserted").apply();notifyAward("first_eject");render()}}
        button("Covers"){downloadCovers(true)}
        button("Filter"){val options=arrayOf("All titles","Favorites","Recent imports","Search titles");AlertDialog.Builder(this).setTitle("Show me").setItems(options){_,i->when(i){0->{favoritesOnly=false;sortMode=0;filter="";render()};1->{favoritesOnly=true;filter="";render()};2->{favoritesOnly=false;filter="";sortMode=1;render()};3->{val q=EditText(this).apply{setSingleLine(true)};AlertDialog.Builder(this).setTitle("Search library").setView(q).setPositiveButton("Search"){_,_->filter=q.text.toString();favoritesOnly=false;render()}.show()}}}.show()}
        button("System info"){AlertDialog.Builder(this).setTitle("Xbox 360 compatibility").setMessage("ARM64: "+Build.SUPPORTED_ABIS.joinToString()+"\nAndroid: "+Build.VERSION.SDK_INT+"\nVulkan: "+packageManager.hasSystemFeature("android.hardware.vulkan.version")+"\nCore: "+(if(coreReady())"included (experimental)" else "not bundled")).setPositiveButton("OK",null).show()}
        button("Back"){finish()}
        val barScroll=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;addView(bar)}
        column.addView(barScroll)
        val scroll=HorizontalScrollView(this);val strip=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        val visible=discs().filter{(!favoritesOnly||it.optBoolean("favorite"))&&it.optString("name").contains(filter,true)}.let{if(sortMode==1)it.asReversed()else it.sortedBy{g->g.optString("name").lowercase()}}
        visible.forEach{item->
            val name=item.optString("name");val file=File(folder,item.getString("file"))
            val card=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(9,9,9,9);background=android.graphics.drawable.GradientDrawable().apply{setColor(0xFFF4F4F4.toInt());setStroke(2,0xFFB8B8B8.toInt())};isFocusable=true;isClickable=true;setOnFocusChangeListener{v,focused->v.animate().scaleX(if(focused)1.05f else 1f).scaleY(if(focused)1.05f else 1f).setDuration(160).start()}}
            card.addView(TextView(this).apply{text="XBOX 360";textSize=17f;gravity=Gravity.CENTER;setTextColor(Color.WHITE);setBackgroundColor(0xFF028D02.toInt())},LinearLayout.LayoutParams(-1,36))
            val cover=coverFile(item.optString("file"))
            val image=if(cover.isFile)BitmapFactory.decodeFile(cover.path,BitmapFactory.Options().apply{inSampleSize=2})else null
            if(image!=null)card.addView(ImageView(this).apply{setImageBitmap(image);scaleType=ImageView.ScaleType.CENTER_CROP},LinearLayout.LayoutParams(-1,0,1f))
            else card.addView(TextView(this).apply{text="◉";gravity=Gravity.CENTER;textSize=56f;setTextColor(0xFF777777.toInt())},LinearLayout.LayoutParams(-1,0,1f))
            card.addView(TextView(this).apply{text=(if(item.optBoolean("favorite"))"★ " else "")+name;setTextColor(0xFF333333.toInt());maxLines=3;textSize=16f})
            card.setOnClickListener{play(item)}
            card.setOnLongClickListener{showOptions(item);true}
            card.setOnKeyListener{_,key,event->if(key==KeyEvent.KEYCODE_BUTTON_X&&event.action==KeyEvent.ACTION_DOWN){showOptions(item);true}else false}
            strip.addView(card,LinearLayout.LayoutParams(dp(156),dp(216)).apply{setMargins(dp(5),dp(5),dp(5),dp(5))})
        }
        if(visible.isEmpty())strip.addView(TextView(this).apply{text="No discs. Select Insert disc to add your own ISO or XEX.";setTextColor(Color.WHITE);textSize=20f;setPadding(15,35,15,20)})
        scroll.addView(strip);column.addView(scroll,LinearLayout.LayoutParams(-1,0,1f));setContentView(column)
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data);val uri=data?.data?:return
        if(result!=RESULT_OK||working)return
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
    override fun onDestroy(){activeProgress?.dismiss();activeProgress=null;io.shutdownNow();super.onDestroy()}
}
