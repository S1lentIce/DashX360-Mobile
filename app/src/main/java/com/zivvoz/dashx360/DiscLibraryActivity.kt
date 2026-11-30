package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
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
    private val tray get()=prefs.getString("inserted","")?: ""
    private fun inserted():JSONObject?=discs().firstOrNull{it.optString("file")==tray}
    private fun play(item:JSONObject){
        val file=File(folder,item.optString("file"))
        if(!file.isFile){Toast.makeText(this,"Disc missing",Toast.LENGTH_SHORT).show();return}
        prefs.edit().putString("inserted",file.name).apply()
        if(coreReady())startActivity(Intent(this,NativeDiscActivity::class.java).putExtra("path",file.absolutePath))
        else AlertDialog.Builder(this).setTitle("Disc inserted").setMessage("The disc is ready, but this build does not include the Xbox 360 emulator.").setPositiveButton("OK",null).show()
        render()
    }
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun discs():List<JSONObject> = runCatching{val a=JSONArray(prefs.getString("items","[]")?:"[]");(0 until a.length()).map{a.getJSONObject(it)}}.getOrDefault(emptyList())
    private fun save(items:List<JSONObject>){prefs.edit().putString("items",JSONArray(items).toString()).apply()}
    private fun coreReady():Boolean=Build.SUPPORTED_ABIS.contains("arm64-v8a")&&Build.VERSION.SDK_INT>=29&&runCatching{Class.forName("xendroid.compose.Emulator",false,classLoader);true}.getOrDefault(false)
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;render()}
    private fun render(){
        column=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(30,18,30,18);background=android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xFF3C4143.toInt(),0xFFC7C9C8.toInt()))}
        val title=TextView(this).apply{text="games   •   xbox 360 library";textSize=27f;setTextColor(Color.WHITE);typeface=Typeface.create("sans-serif-light",0)}
        column.addView(title)
        column.addView(TextView(this).apply{text=inserted()?.let{"Disc inserted: "+it.optString("name")}?: "Tray empty";setTextColor(Color.WHITE);textSize=18f})
        column.addView(TextView(this).apply{text=if(coreReady())"Experimental integrated ARM64 core • select a disc to play" else "Native core not included in this build • import and organize discs";setTextColor(Color.WHITE)})
        val bar=LinearLayout(this)
        fun button(label:String,action:()->Unit){bar.addView(Button(this).apply{text=label;isAllCaps=false;setOnClickListener{action()}})}
        button("Insert disc"){if(!working)startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},501)}
        button("Play disc"){inserted()?.let{play(it)}?:Toast.makeText(this,"Insert a disc first",Toast.LENGTH_SHORT).show()}
        button("Eject"){prefs.edit().remove("inserted").apply();render()}
        button("System info"){AlertDialog.Builder(this).setTitle("Xbox 360 compatibility").setMessage("ARM64: "+Build.SUPPORTED_ABIS.joinToString()+"\nAndroid: "+Build.VERSION.SDK_INT+"\nVulkan: "+packageManager.hasSystemFeature("android.hardware.vulkan.version")+"\nCore: "+(if(coreReady())"included (experimental)" else "not bundled")).setPositiveButton("OK",null).show()}
        button("Back"){finish()}
        column.addView(bar)
        val scroll=HorizontalScrollView(this);val strip=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        discs().forEach{item->
            val name=item.optString("name");val file=File(folder,item.getString("file"))
            val card=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(9,9,9,9);background=android.graphics.drawable.GradientDrawable().apply{setColor(0xFFF4F4F4.toInt());setStroke(2,0xFFB8B8B8.toInt())};isFocusable=true;isClickable=true;setOnFocusChangeListener{v,focused->v.animate().scaleX(if(focused)1.05f else 1f).scaleY(if(focused)1.05f else 1f).setDuration(160).start()}}
            card.addView(TextView(this).apply{text="XBOX 360";textSize=17f;gravity=Gravity.CENTER;setTextColor(Color.WHITE);setBackgroundColor(0xFF028D02.toInt())},LinearLayout.LayoutParams(-1,36))
            card.addView(TextView(this).apply{text="◉";gravity=Gravity.CENTER;textSize=56f;setTextColor(0xFF777777.toInt())},LinearLayout.LayoutParams(-1,0,1f))
            card.addView(TextView(this).apply{text=name;setTextColor(0xFF333333.toInt());maxLines=3;textSize=16f})
            card.setOnClickListener{play(item)}
            card.setOnLongClickListener{AlertDialog.Builder(this).setTitle(name).setItems(arrayOf("Rename","Remove imported copy")){_,i->if(i==0){val input=EditText(this).apply{setText(name)};AlertDialog.Builder(this).setTitle("Rename").setView(input).setPositiveButton("Save"){_,_->save(discs().map{if(it.optString("file")==item.optString("file"))it.put("name",input.text.toString().take(100))else it});render()}.show()}else AlertDialog.Builder(this).setTitle("Remove disc copy?").setMessage("Your original file is not deleted.").setPositiveButton("Remove"){_,_->file.delete();save(discs().filter{it.optString("file")!=item.optString("file")});render()}.setNegativeButton("Cancel",null).show()}.show();true}
            strip.addView(card,LinearLayout.LayoutParams(dp(156),dp(216)).apply{setMargins(dp(5),dp(5),dp(5),dp(5))})
        }
        if(discs().isEmpty())strip.addView(TextView(this).apply{text="No discs. Select Insert disc to add your own ISO or XEX.";setTextColor(Color.WHITE);textSize=20f;setPadding(15,35,15,20)})
        scroll.addView(strip);column.addView(scroll,LinearLayout.LayoutParams(-1,0,1f));setContentView(column)
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data);val uri=data?.data?:return
        if(request!=501||result!=RESULT_OK||working)return
        val name=contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}?: "disc"
        val ext=name.substringAfterLast('.',"").lowercase()
        if(ext !in listOf("iso","xex","zar")){Toast.makeText(this,"Select ISO, XEX or ZAR",Toast.LENGTH_LONG).show();return}
        working=true
        val progress=ProgressDialogCompat(this)
        io.execute{
            val out=File(folder,UUID.randomUUID().toString()+"."+ext)
            val ok=runCatching{
                contentResolver.openInputStream(uri)!!.use{input->out.outputStream().use{dest->val buf=ByteArray(1024*1024);while(true){if(Thread.currentThread().isInterrupted)error("Cancelled");val n=input.read(buf);if(n<0)break;dest.write(buf,0,n)}}}
                require(out.length()>0)
            }.isSuccess
            if(!ok)out.delete()
            if(ok){save(discs()+JSONObject().put("name",name.substringBeforeLast('.')).put("file",out.name));prefs.edit().putString("inserted",out.name).apply()}
            runOnUiThread{working=false;if(!isDestroyed&&!isFinishing){progress.close();render();Toast.makeText(this,if(ok)"Disc inserted" else "Import failed: check available storage",Toast.LENGTH_LONG).show()}}
        }
    }
    override fun onDestroy(){io.shutdownNow();super.onDestroy()}
    private class ProgressDialogCompat(a:Activity){private val dialog=AlertDialog.Builder(a).setTitle("Inserting disc").setMessage("Copying your game to the private library. Large discs require free storage.").setCancelable(false).show();fun close(){dialog.dismiss()}}
}
