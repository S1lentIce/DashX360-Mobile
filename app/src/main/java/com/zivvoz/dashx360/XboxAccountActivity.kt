package com.zivvoz.dashx360

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.view.*
import android.widget.*
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.net.HttpURLConnection
import java.util.concurrent.Executors

/** User-provisioned public client. No passwords, client secrets, token logging or persistence. */
object XboxSession {
    @Volatile private var expiry=0L
    @Volatile private var userToken:String?=null
    fun authenticated():Boolean{if(SystemClock.elapsedRealtime()>=expiry){clear();return false};return userToken!=null}
    fun accept(token:String,expires:Long){userToken=token;expiry=expires}
    fun clear(){userToken=null;expiry=0}
}
object XboxAuthPolicy {
    fun clientId(value:String)=value.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
    fun errorCode(value:String)=value.takeIf{it.matches(Regex("[a-zA-Z0-9_]{1,64}"))}?:"request_failed"
    fun pending(value:String)=value=="authorization_pending"||value=="slow_down"
}
class XboxAccountActivity:Activity(){
    private lateinit var root:FrameLayout
    private val io=Executors.newSingleThreadExecutor()
    private val prefs by lazy{getSharedPreferences("xbox_auth_config",0)}
    @Volatile private var generation=0
    private var active=false
    private var code=""
    private var screenBack:()->Unit={finish()}
    private val ms="https://login.microsoftonline.com/consumers/oauth2/v2.0/"
    override fun onCreate(state:Bundle?){super.onCreate(state);window.decorView.systemUiVisibility=5894;root=FrameLayout(this);setContentView(root);menu()}
    private fun page(title:String,rows:List<Pair<String,String>>,back:()->Unit={menu()},select:(Int)->Unit){
        screenBack=back;root.removeAllViews()
        val v=MarketView(this,title,"Xbox account • DashX360",rows.map{MarketView.Card(it.second,it.first)},"list",{null},select,back)
        root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun open(url:String){runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{Toast.makeText(this,"Browser unavailable",Toast.LENGTH_SHORT).show()}}
    private fun menu(){
        val configured=XboxAuthPolicy.clientId(prefs.getString("client_id","").orEmpty())
        val rows=listOf("info" to if(XboxSession.authenticated())"Xbox User Token authorized for this process" else "DashX360 account not connected",
            "play" to if(configured)"Connect Microsoft / Xbox account" else "Configure your own application first",
            "settings" to "Application Client ID",
            "info" to "Microsoft registration / authorization requirements",
            "play" to "Open official Xbox profile in browser",
            "play" to "Xbox Cloud Gaming (supported browser)",
            "exit" to "Disconnect DashX360 session","back" to "Back")
        page("Xbox Live",rows,{finish()}){i->when(i){0->diagnostics();1->if(configured)connect()else configure();2->configure();3->help();4->open("https://account.xbox.com/");5->open("https://www.xbox.com/pt-BR/play");6->{cancel();XboxSession.clear();menu()};7->finish()}}
    }
    private fun diagnostics(){page("Account status",listOf("info" to if(XboxSession.authenticated())"Xbox user authentication succeeded" else "No active Xbox authorization",
        "info" to "XSTS/title permissions and profile sync are not integrated",
        "info" to "This session ends when DashX360 process stops or expires","exit" to "Clear local authorization","back" to "Back")){i->if(i==3)XboxSession.clear();menu()}}
    private fun help(){page("Developer setup",listOf("info" to "Register your own app with personal Microsoft accounts enabled",
        "info" to "Enable public client flows and obtain Xbox scope authorization",
        "info" to "Enter only your Application (client) ID, never a secret",
        "info" to "Xbox service access requires authorized XSTS/title configuration",
        "play" to "Open Microsoft Entra registrations","play" to "Read Xbox authentication docs","back" to "Back")){i->when(i){4->open("https://entra.microsoft.com/");5->open("https://learn.microsoft.com/en-us/gaming/gdk/docs/services/fundamentals/s2s-auth-calls/service-authentication/live-website-authentication");6->menu()}}}
    private fun configure(){
        val f=EditText(this).apply{setSingleLine(true);hint="Application (client) ID";setText(prefs.getString("client_id",""))}
        val dlg=android.app.AlertDialog.Builder(this).setTitle("Your Microsoft app").setMessage("Use the public client ID of an app you registered and are authorized to use. Do not enter passwords, secrets or tokens.").setView(f).setPositiveButton("Save",null).setNegativeButton("Cancel",null).create()
        dlg.setOnShowListener{dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            val id=f.text.toString().trim()
            if(!XboxAuthPolicy.clientId(id)){f.error="Expected application UUID";return@setOnClickListener}
            cancel();XboxSession.clear();prefs.edit().putString("client_id",id).apply();dlg.dismiss();menu()
        }};dlg.show()
    }
    private fun request(url:String,body:String,type:String,xbox:Boolean=false):JSONObject{
        val c=URL(url).openConnection() as HttpURLConnection
        c.requestMethod="POST";c.doOutput=true;c.connectTimeout=15000;c.readTimeout=20000;c.instanceFollowRedirects=false
        c.setRequestProperty("Content-Type",type);c.setRequestProperty("Accept","application/json")
        if(xbox)c.setRequestProperty("x-xbl-contract-version","1")
        try{
            c.outputStream.use{it.write(body.toByteArray(Charsets.UTF_8))}
            val status=c.responseCode
            val stream=if(status in 200..299)c.inputStream else c.errorStream
            val bytes=stream?.use{input->val out=java.io.ByteArrayOutputStream();val b=ByteArray(4096);while(true){val n=input.read(b);if(n<0)break;require(out.size()+n<=1024*1024);out.write(b,0,n)};out.toByteArray()}?:ByteArray(0)
            val json=runCatching{JSONObject(String(bytes,Charsets.UTF_8))}.getOrDefault(JSONObject())
            json.put("_http",status);return json
        }finally{c.disconnect()}
    }
    private fun form(vararg params:Pair<String,String>)=params.joinToString("&"){URLEncoder.encode(it.first,"UTF-8")+"="+URLEncoder.encode(it.second,"UTF-8")}
    private fun current(g:Int)=generation==g&&!Thread.currentThread().isInterrupted
    private fun cancel(){generation++;active=false;code=""}
    private fun connect(){
        if(active)return
        val id=prefs.getString("client_id","").orEmpty();if(!XboxAuthPolicy.clientId(id)){configure();return}
        XboxSession.clear();active=true;val g=++generation
        page("Connecting",listOf("info" to "Requesting authorization from Microsoft","back" to "Cancel"),{cancel();menu()}){if(it==1){cancel();menu()}}
        io.execute{
            var message="Microsoft authorization failed"
            try{
                val d=request(ms+"devicecode",form("client_id" to id,"scope" to "XboxLive.signin"),"application/x-www-form-urlencoded")
                if(!d.has("device_code"))error("Microsoft: "+XboxAuthPolicy.errorCode(d.optString("error"))+" (HTTP "+d.optInt("_http")+")")
                val dc=d.getString("device_code");val user=d.getString("user_code")
                require(user.matches(Regex("[A-Za-z0-9-]{4,20}")))
                val uri=Uri.parse(d.optString("verification_uri"))
                require(uri.scheme=="https"&&uri.host in listOf("microsoft.com","www.microsoft.com","login.microsoftonline.com"))
                val expires=SystemClock.elapsedRealtime()+d.optLong("expires_in",900).coerceIn(30,1800)*1000
                var wait=d.optLong("interval",5).coerceIn(5,60)
                runOnUiThread{if(generation==g&&!isDestroyed&&!isFinishing){
                    code=user
                    page("Authorize on Microsoft",listOf("info" to ("Code: "+user),"play" to "Open official Microsoft sign-in","edit" to "Copy code","info" to "Waiting for your approval in browser","back" to "Cancel"),{cancel();menu()}){i->when(i){1->open(uri.toString());2->getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Microsoft device code",user));4->{cancel();menu()}}}
                }}
                while(current(g)&&SystemClock.elapsedRealtime()<expires){
                    Thread.sleep(wait*1000);if(!current(g)||SystemClock.elapsedRealtime()>=expires)break
                    val t=request(ms+"token",form("grant_type" to "urn:ietf:params:oauth:grant-type:device_code","client_id" to id,"device_code" to dc),"application/x-www-form-urlencoded")
                    val err=t.optString("error")
                    if(XboxAuthPolicy.pending(err)){if(err=="slow_down")wait=(wait+5).coerceAtMost(60);continue}
                    val access=t.optString("access_token")
                    if(access.isBlank())error("Microsoft: "+XboxAuthPolicy.errorCode(err)+" (HTTP "+t.optInt("_http")+")")
                    if(!current(g))return@execute
                    val props=JSONObject().put("AuthMethod","RPS").put("SiteName","user.auth.xboxlive.com").put("RpsTicket","d="+access)
                    val x=request("https://user.auth.xboxlive.com/user/authenticate",JSONObject().put("Properties",props).put("RelyingParty","http://auth.xboxlive.com").put("TokenType","JWT").toString(),"application/json",true)
                    val token=x.optString("Token");if(token.isBlank())error("Xbox User Token refused (HTTP "+x.optInt("_http")+")")
                    // Retain only an in-memory authorization; do not claim XSTS or profile access.
                    val validUntil=SystemClock.elapsedRealtime()+minOf(t.optLong("expires_in",300).coerceIn(1,3600),300)*1000
                    runOnUiThread{if(generation==g&&!isDestroyed&&!isFinishing){XboxSession.accept(token,validUntil);active=false;code="";diagnostics()}}
                    return@execute
                }
                message="Authorization expired or cancelled"
            }catch(e:Exception){message=if(e.message?.startsWith("Microsoft:")==true||e.message?.startsWith("Xbox User Token refused")==true)e.message!! else "Network or authorization error; review app configuration"}
            runOnUiThread{if(generation==g&&!isDestroyed&&!isFinishing){active=false;code="";page("Connection failed",listOf("info" to message,"settings" to "Check application setup","play" to "Retry","back" to "Back")){i->when(i){1->help();2->connect();3->menu()}}}}
        }
    }
    override fun onBackPressed(){MetroAudio.back(this);screenBack()}
    override fun onDestroy(){cancel();io.shutdownNow();super.onDestroy()}
}
