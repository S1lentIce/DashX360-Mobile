package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import java.io.File

class PlayerCenterActivity:Activity(){
    private val prefs by lazy{getSharedPreferences("upstream",0)}
    private val awards by lazy{LocalAchievements(this)}
    private var page="profile"
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    override fun onCreate(state:Bundle?){super.onCreate(state);page=state?.getString("page")?:intent.getStringExtra("page")?:"profile";window.decorView.systemUiVisibility=5894;draw()}
    override fun onSaveInstanceState(out:Bundle){out.putString("page",page);super.onSaveInstanceState(out)}
    private fun label(value:String,size:Float,color:Int=Color.WHITE)=TextView(this).apply{text=value;textSize=size;setTextColor(color);typeface=Typeface.create("sans-serif-light",0)}
    private fun draw(){
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(10),dp(18),dp(10));background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xFF3C4143.toInt(),0xFFC7C9C8.toInt()))}
        val tabs=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
        fun tab(name:String,action:()->Unit){tabs.addView(Button(this).apply{text=name;isAllCaps=false;setOnClickListener{action()}})}
        tab("Profile"){page="profile";draw()};tab("Achievements"){page="achievements";draw()};tab("Back"){finish()}
        root.addView(tabs)
        val scroll=ScrollView(this);val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(8),dp(4),dp(8),dp(8))}
        val header=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(8),dp(8),dp(8),dp(8));setBackgroundColor(0xFF028D02.toInt())}
        val photo=File(filesDir,"profile-picture.img").takeIf{it.isFile}?:File(filesDir,"upstream-art/Profile/profilepicture.jpg")
        val image=if(photo.isFile)BitmapFactory.decodeFile(photo.path,BitmapFactory.Options().apply{inSampleSize=2})else null
        if(image!=null)header.addView(ImageView(this).apply{setImageBitmap(image);scaleType=ImageView.ScaleType.CENTER_CROP},LinearLayout.LayoutParams(dp(64),dp(64)))
        val identity=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(10),0,0,0)}
        identity.addView(label(prefs.getString("gamertag","Player One")?:"Player One",24f));awards.refreshLegacy();identity.addView(label(awards.score().toString()+" G • Local profile",16f))
        header.addView(identity);body.addView(header)
        if(page=="profile"){
            val keys=listOf("gamertag","name","motto","location","description");val names=listOf("Gamertag","Name","Motto","Location","Bio")
            val fields=keys.mapIndexed{i,key->EditText(this).apply{hint=names[i];setSingleLine(i!=4);setText(prefs.getString(key,if(i==0)"Player One" else ""));body.addView(this)}}
            body.addView(Button(this).apply{text="Save profile";setOnClickListener{val e=prefs.edit();keys.forEachIndexed{i,k->e.putString(k,fields[i].text.toString().trim().take(if(i==4)240 else 48))};e.apply();draw()}})
            body.addView(Button(this).apply{text="Change gamer picture";setOnClickListener{startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE)},601)}})
        }else{
            body.addView(label("Achievements • "+awards.awards.count{awards.time(it.id)>0}+"/"+awards.awards.size,22f))
            awards.awards.forEach{a->
                val t=awards.time(a.id);val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(12),dp(6),dp(12),dp(6));setBackgroundColor(if(t>0)0xFF028D02.toInt()else 0xFFE5EAEB.toInt())}
                val color=if(t>0)Color.WHITE else 0xFF333638.toInt()
                row.addView(label(a.title+" — "+a.points+" G",18f,color));row.addView(label(a.description+" • "+if(t>0)java.text.DateFormat.getDateInstance().format(java.util.Date(t))else "Locked",14f,color))
                body.addView(row,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(3)})
            }
        }
        scroll.addView(body);root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f));setContentView(root)
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data);if(request!=601||result!=RESULT_OK)return
        val uri=data?.data?:return
        val ok=runCatching{val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};contentResolver.openInputStream(uri)!!.use{BitmapFactory.decodeStream(it,null,bounds)};require(bounds.outWidth>0&&bounds.outHeight>0);var n=1;while(bounds.outWidth/n>512||bounds.outHeight/n>512)n*=2;val bitmap=contentResolver.openInputStream(uri)!!.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=n})}?:error("Invalid picture");val tmp=File(filesDir,"profile-picture.tmp");try{tmp.outputStream().use{require(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,it))};require(tmp.renameTo(File(filesDir,"profile-picture.img")))}finally{bitmap.recycle();tmp.delete()}}.isSuccess
        if(ok)draw()else Toast.makeText(this,"Invalid picture",Toast.LENGTH_SHORT).show()
    }
}
