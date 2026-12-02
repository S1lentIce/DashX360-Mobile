package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.AtomicFile
import android.util.Base64
import android.widget.FrameLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors

/** Read-only 360sona account connection. Tokens and PKCE material remain in the app process. */
object SonaAccountSession{
    const val CLIENT="dashx360-mobile"
    const val REDIRECT="dashx360://linked"
    data class Pending(val state:String,val verifier:String,val until:Long)
    data class Session(val access:String,val name:String,val expires:Long)
    @Volatile private var pending:Pending?=null
    @Volatile private var session:Session?=null
    private fun random()=Base64.encodeToString(ByteArray(32).also{SecureRandom().nextBytes(it)},Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    @Synchronized fun begin():String{
        val p=Pending(random(),random(),SystemClock.elapsedRealtime()+600000L);pending=p
        val challenge=Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(p.verifier.toByteArray(Charsets.US_ASCII)),Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return Uri.parse("https://360sona.com/link.html").buildUpon().appendQueryParameter("client",CLIENT)
            .appendQueryParameter("redirect",REDIRECT).appendQueryParameter("method","S256")
            .appendQueryParameter("challenge",challenge).appendQueryParameter("state",p.state)
            .appendQueryParameter("scope","profile:read avatar:read").build().toString()
    }
    @Synchronized fun take(uri:Uri):Pending?{
        val p=pending?:return null
        if(uri.scheme!="dashx360"||uri.authority!="linked"||!uri.path.isNullOrEmpty()||uri.fragment!=null)return null
        if(SystemClock.elapsedRealtime()>p.until){pending=null;return null}
        val state=uri.getQueryParameters("state").singleOrNull()?:return null
        if(!MessageDigest.isEqual(state.toByteArray(),p.state.toByteArray()))return null
        pending=null;return p
    }
    @Synchronized fun cancel(){pending=null}
    @Synchronized fun current():Session?{
        val s=session
        if(s!=null&&SystemClock.elapsedRealtime()>=s.expires){session=null;return null}
        return s
    }
    @Synchronized fun accept(s:Session){session=s}
    @Synchronized fun disconnect():Session?{val s=session;session=null;pending=null;return s}
}
class SonaAccountActivity:Activity(){
    private lateinit var root:FrameLayout
    private val worker=Executors.newSingleThreadExecutor()
    private var back:()->Unit={finish()}
    private var busy=false
    @Volatile private var generation=0
    private data class Slot(val name:String,val bytes:ByteArray,val idx:Int)
    override fun onCreate(state:Bundle?){
        super.onCreate(state);window.decorView.systemUiVisibility=5894;root=FrameLayout(this);setContentView(root)
        if(intent?.data!=null)callback(intent)else menu()
    }
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);if(intent.data!=null)callback(intent)}
    private fun page(title:String,rows:List<Pair<String,String>>,previous:()->Unit={menu()},select:(Int)->Unit){
        back=previous;root.removeAllViews()
        val v=MarketView(this,title,"360sona • account connection",rows.map{MarketView.Card(it.second,it.first)},"list",{null},select,previous)
        root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun menu(){
        val s=SonaAccountSession.current()
        val rows=listOf("info" to (s?.let{"Connected as "+it.name}?: "Not connected"),
            "play" to "Connect / reconnect 360sona account","disc" to "My saved avatars",
            "exit" to "Disconnect account","trash" to "Delete locally saved avatar",
            "info" to "Privacy: read-only, temporary session; not Xbox Live","back" to "Back")
        page("360sona Account",rows,{finish()}){i->when(i){
            1->connect();2->if(s==null)connect()else slots(s);3->disconnect()
            4->AlertDialog.Builder(this).setTitle("Delete local avatar?").setMessage("This removes the saved DashX360 appearance only. Your online avatars are unchanged.").setPositiveButton("Delete"){_,_->AtomicFile(File(filesDir,"sona-avatar.manifest")).delete();menu()}.setNegativeButton("Cancel",null).show()
            5->page("Privacy",listOf("info" to "Sign in through 360sona in your browser. DashX360 never sees your password.",
                "info" to "Read access to profile and saved avatars only.","info" to "Access token stays in memory until expiry, disconnect or process exit.",
                "info" to "A chosen appearance is saved locally only after confirmation. Delete it from this menu.",
                "info" to "This does not sign you into Microsoft or Xbox Live.","back" to "Back")){menu()}
            6->finish()
        }}
    }
    private fun connect(){
        if(busy)return
        AlertDialog.Builder(this).setTitle("Connect to 360sona").setMessage("Your browser will request permission to read your 360sona profile and saved avatars. No password is collected by DashX360.").setPositiveButton("Continue"){_,_->
            val url=SonaAccountSession.begin()
            runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))}
                .onSuccess{page("Authorize account",listOf("info" to "Complete sign-in in your browser","back" to "Cancel"),{SonaAccountSession.cancel();menu()}){if(it==1){SonaAccountSession.cancel();menu()}}}
                .onFailure{SonaAccountSession.cancel();errorPage("Browser unavailable")}
        }.setNegativeButton("Cancel",null).show()
    }
    private fun request(path:String,method:String="GET",token:String?=null,body:JSONObject?=null):String{
        require(path in setOf("token","slots","revoke","me"))
        val c=URL("https://360sona.com/sona/v1/"+path).openConnection() as HttpsURLConnection
        c.requestMethod=method;c.connectTimeout=15000;c.readTimeout=20000;c.instanceFollowRedirects=false;c.useCaches=false;c.setRequestProperty("Accept","application/json")
        if(token!=null)c.setRequestProperty("Authorization","Bearer "+token)
        try{
            if(body!=null){val bytes=body.toString().toByteArray(Charsets.UTF_8);c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.setFixedLengthStreamingMode(bytes.size);c.outputStream.use{it.write(bytes)}}
            val status=c.responseCode;require(status in 200..299){"HTTP "+status}
            return c.inputStream?.use{input->val out=ByteArrayOutputStream();val buf=ByteArray(4096);while(true){val n=input.read(buf);if(n<0)break;require(out.size()+n<=256*1024);out.write(buf,0,n)};out.toString("UTF-8")}.orEmpty()
        }finally{c.disconnect()}
    }
    private fun errorPage(message:String){page("Connection status",listOf("info" to message,"back" to "Back")){menu()}}
    private fun callback(i:Intent){
        val uri=i.data?:return;setIntent(Intent(this,SonaAccountActivity::class.java))
        val p=runCatching{SonaAccountSession.take(uri)}.getOrNull()
        if(p==null){errorPage("Invalid or expired sign-in return. Start again from this app.");return}
        val code=uri.getQueryParameters("code").singleOrNull()
        if(code.isNullOrBlank()||code.length>2048||uri.getQueryParameter("error")!=null){errorPage("Sign-in cancelled or declined");return}
        if(busy){errorPage("Another account operation is running");return}
        busy=true;val g=++generation
        page("Connecting",listOf("info" to "Verifying authorization with 360sona","back" to "Cancel"),{generation++;busy=false;menu()}){if(it==1){generation++;busy=false;menu()}}
        worker.execute{
            val result=runCatching{
                val body=JSONObject().put("grant_type","authorization_code").put("client",SonaAccountSession.CLIENT)
                    .put("redirect",SonaAccountSession.REDIRECT).put("code",code).put("verifier",p.verifier)
                val j=JSONObject(request("token","POST",body=body))
                val access=j.getString("access_token");require(access.isNotBlank()&&access.length<=8192)
                val scope=j.optString("scope").split(" ").toSet()
                require("profile:read" in scope&&"avatar:read" in scope){"Required read permissions not granted"}
                val name=j.optString("username","360sona player").take(64)
                SonaAccountSession.Session(access,name,SystemClock.elapsedRealtime()+j.optLong("expires_in",3600).coerceIn(1,3600)*1000)
            }
            runOnUiThread{if(g==generation&&!isFinishing&&!isDestroyed){busy=false;result.onSuccess{SonaAccountSession.accept(it);menu()}.onFailure{errorPage("Could not authorize. Check the registered return address and scopes.")}}}
        }
    }
    private fun slots(s:SonaAccountSession.Session){
        if(busy)return;busy=true;val g=++generation
        page("Saved avatars",listOf("info" to "Reading your avatar slots…","back" to "Cancel"),{generation++;busy=false;menu()}){if(it==1){generation++;busy=false;menu()}}
        worker.execute{
            val result=runCatching{
                val a=JSONArray(request("slots",token=s.access));require(a.length()<=20)
                (0 until a.length()).mapNotNull{n->
                    val j=a.getJSONObject(n);val idx=j.optInt("idx",-1)
                    val data=runCatching{Base64.decode(j.getString("manifest"),Base64.DEFAULT)}.getOrNull()
                    if(data==null||data.size!=1000||idx !in 0..19)null else Slot(j.optString("name","Avatar "+(idx+1)).take(64),data,idx)
                }
            }
            runOnUiThread{if(g==generation&&!isFinishing&&!isDestroyed){busy=false;result.onSuccess{entries->
                page("My saved avatars",entries.map{"gamepad" to (it.name+" • slot "+(it.idx+1))}+listOf("back" to "Back")){n->
                    if(n in entries.indices)choose(entries[n])else menu()
                }
            }.onFailure{errorPage("Could not load saved avatars. Reconnect if your session expired.")}}}
        }
    }
    private fun choose(s:Slot){
        AlertDialog.Builder(this).setTitle("Use "+s.name+"?").setMessage("Save a local copy of this appearance in DashX360? This replaces your previous local avatar, not your online slot.")
            .setPositiveButton("Use avatar"){_,_->
                val file=AtomicFile(File(filesDir,"sona-avatar.manifest"))
                var stream:java.io.FileOutputStream?=null
                val ok=runCatching{val out=file.startWrite();stream=out;out.write(s.bytes);file.finishWrite(out);stream=null}.isSuccess
                if(!ok){stream?.let{file.failWrite(it)};errorPage("Could not save avatar");return@setPositiveButton}
                if(SonaStudioActivity.available()){setResult(RESULT_OK);finish()}else errorPage("Appearance saved locally. Install the licensed edition to render it.")
            }.setNegativeButton("Cancel",null).show()
    }
    private fun disconnect(){
        generation++;busy=false
        val s=SonaAccountSession.disconnect()
        if(s==null){menu();return}
        worker.execute{val ok=runCatching{request("revoke","POST",token=s.access)}.isSuccess
            runOnUiThread{if(!isDestroyed&&!isFinishing){if(ok)menu()else errorPage("Disconnected locally. Revoke remote access from your 360sona account if needed.")}}}
    }
    override fun onBackPressed(){MetroAudio.back(this);back()}
    override fun onDestroy(){generation++;worker.shutdownNow();super.onDestroy()}
}
