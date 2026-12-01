package com.zivvoz.dashx360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.os.Build
import android.view.*
import android.webkit.*
import android.widget.*

/** Official Xbox website in an isolated in-app browser, no credential interception. */
class CloudActivity: Activity(){
    private lateinit var web:WebView
    private lateinit var root:FrameLayout
    private lateinit var toolbar:LinearLayout
    private lateinit var status:TextView
    private var rendererGone=false
    private val audio by lazy{getSystemService(AudioManager::class.java)}
    private val focusListener=AudioManager.OnAudioFocusChangeListener{}
    private var focusRequest:AudioFocusRequest?=null
    private fun requestMediaFocus(){runCatching{
        if(Build.VERSION.SDK_INT>=26){val req=focusRequest?:AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setOnAudioFocusChangeListener(focusListener).build().also{focusRequest=it};audio.requestAudioFocus(req)}else{audio.requestAudioFocus(focusListener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN)}
    }}
    private fun abandonMediaFocus(){runCatching{if(Build.VERSION.SDK_INT>=26)focusRequest?.let{audio.abandonAudioFocusRequest(it)}else audio.abandonAudioFocus(focusListener)}}
    private var custom:View?=null
    private var customCallback:WebChromeClient.CustomViewCallback?=null
    private var initial="https://www.xbox.com/pt-BR/play"
    private fun permitted(uri:Uri):Boolean {
        if(uri.scheme!="https")return false
        val h=uri.host?.lowercase()?:return false
        return listOf("xbox.com","xboxlive.com","live.com","microsoft.com","microsoftonline.com","microsoftonline-p.com","msauth.net","msftauth.net","xboxservices.com").any{h==it||h.endsWith("."+it)}
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        volumeControlStream=AudioManager.STREAM_MUSIC
        initial=if(intent.getBooleanExtra("remote",false))"https://www.xbox.com/remoteplay" else initial
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility=5894
        root=FrameLayout(this).apply{setBackgroundColor(Color.BLACK)}
        try{web=WebView(this)}catch(e:Exception){Toast.makeText(this,"Android System WebView unavailable",Toast.LENGTH_LONG).show();finish();return}
        web.settings.apply{
            javaScriptEnabled=true;domStorageEnabled=true;mediaPlaybackRequiresUserGesture=false
            allowFileAccess=false;allowContentAccess=false;mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false);javaScriptCanOpenWindowsAutomatically=false
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,true)
        if(android.os.Build.VERSION.SDK_INT>=26)web.settings.safeBrowsingEnabled=true
        web.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest):Boolean{
                if(permitted(r.url))return false
                if(r.isForMainFrame)Toast.makeText(this@CloudActivity,"External navigation blocked",Toast.LENGTH_SHORT).show()
                return true
            }
            override fun onPageStarted(v:WebView,url:String?,favicon:android.graphics.Bitmap?){status.text="Connecting to Xbox…"}
            override fun onPageFinished(v:WebView,url:String?){status.text="";CookieManager.getInstance().flush()}
            override fun onReceivedError(v:WebView,r:WebResourceRequest,e:WebResourceError){if(r.isForMainFrame)status.text="Connection failed — use Reload or supported browser"}
            override fun onRenderProcessGone(v:WebView,d:RenderProcessGoneDetail):Boolean{rendererGone=true;(v.parent as? ViewGroup)?.removeView(v);v.destroy();finish();return true}
        }
        web.webChromeClient=object:WebChromeClient(){
            override fun onShowCustomView(view:View,callback:CustomViewCallback){
                if(custom!=null){callback.onCustomViewHidden();return}
                custom=view;customCallback=callback;web.visibility=View.GONE;toolbar.visibility=View.GONE;root.addView(view,FrameLayout.LayoutParams(-1,-1));window.decorView.systemUiVisibility=5894
            }
            override fun onHideCustomView(){leaveFullscreen()}
            override fun onPermissionRequest(request:PermissionRequest){request.deny()}
        }
        val column=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        toolbar=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;setBackgroundColor(0xFF394141.toInt());gravity=Gravity.CENTER_VERTICAL}
        fun button(label:String,run:()->Unit){toolbar.addView(Button(this).apply{text=label;isAllCaps=false;setOnClickListener{run()}})}
        button("Dashboard"){MetroAudio.back(this);finish()}
        button("Audio"){requestMediaFocus();audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_SAME,AudioManager.FLAG_SHOW_UI);Toast.makeText(this,"Check media volume and output device. If still silent, use browser fallback.",Toast.LENGTH_LONG).show()}
        button("Reload"){web.reload()}
        button("Full screen"){toolbar.visibility=View.GONE;web.requestFocus()}
        button("Browser fallback"){AlertDialog.Builder(this).setTitle("Open supported browser?").setMessage("Microsoft officially supports mobile browsers. Embedded streaming is experimental.").setPositiveButton("Open"){_,_->runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(initial)))}}.setNegativeButton("Cancel",null).show()}
        status=TextView(this).apply{setTextColor(Color.WHITE);textSize=13f}
        toolbar.addView(status,LinearLayout.LayoutParams(0,-2,1f))
        column.addView(toolbar,LinearLayout.LayoutParams(-1,-2))
        column.addView(web,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(column,FrameLayout.LayoutParams(-1,-1));setContentView(root)
        web.isFocusableInTouchMode=true;web.requestFocus()
        if(state==null||web.restoreState(state)==null)web.loadUrl(initial)
    }
    private fun leaveFullscreen(){custom?.let{root.removeView(it)};custom=null;customCallback?.onCustomViewHidden();customCallback=null;web.visibility=View.VISIBLE;toolbar.visibility=View.VISIBLE}
    override fun onSaveInstanceState(out:Bundle){if(::web.isInitialized&&!rendererGone)web.saveState(out);super.onSaveInstanceState(out)}
    override fun onBackPressed(){MetroAudio.back(this);if(!::web.isInitialized){finish();return};when{custom!=null->leaveFullscreen();toolbar.visibility==View.GONE->toolbar.visibility=View.VISIBLE;web.canGoBack()->web.goBack();else->finish()}}
    override fun dispatchKeyEvent(event:KeyEvent):Boolean{
        if(event.action==KeyEvent.ACTION_DOWN&&event.keyCode==KeyEvent.KEYCODE_BUTTON_MODE){AlertDialog.Builder(this).setTitle("Xbox Guide").setItems(arrayOf("Resume cloud session","Dashboard","Show controls")){_,i->when(i){1->finish();2->{leaveFullscreen();toolbar.visibility=View.VISIBLE}}}.show();return true}
        return super.dispatchKeyEvent(event)
    }
    override fun onPause(){abandonMediaFocus();if(::web.isInitialized&&!rendererGone){web.onPause();CookieManager.getInstance().flush()};super.onPause()}
    override fun onResume(){super.onResume();requestMediaFocus();if(::web.isInitialized&&!rendererGone)web.onResume();window.decorView.systemUiVisibility=5894}
    override fun onDestroy(){if(::web.isInitialized&&!rendererGone){web.stopLoading();(web.parent as? ViewGroup)?.removeView(web);web.destroy()};super.onDestroy()}
}
