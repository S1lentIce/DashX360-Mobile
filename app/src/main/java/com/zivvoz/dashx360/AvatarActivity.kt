package com.zivvoz.dashx360

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.graphics.Color
import android.view.*
import android.webkit.*
import android.widget.FrameLayout
import android.widget.Toast

/** Official third-party web editor, not a native licensed SDK or Xbox Live account integration. */
class AvatarActivity:Activity(){
    private var web:WebView?=null
    private var rendererGone=false
    private var subPage=false
    private lateinit var root:FrameLayout
    private val site="https://360sona.com/"
    override fun onCreate(state:Bundle?){
        super.onCreate(state);window.decorView.systemUiVisibility=5894
        root=FrameLayout(this).apply{setBackgroundColor(0xff41494b.toInt())};setContentView(root)
        if(SonaStudioActivity.available()){startActivity(Intent(this,SonaStudioActivity::class.java));finish()}else menu()
    }
    private fun menu(){
        subPage=false
        web?.let{(it.parent as? ViewGroup)?.removeView(it);if(!rendererGone)it.destroy()};web=null;rendererGone=false
        root.removeAllViews()
        val v=MetroOverlay(this,"Avatar Studio • 360sona",listOf("play" to if(SonaStudioActivity.available())"Classic Avatar Studio • native" else "Classic Avatar Studio • licensed build not installed",
            "play" to "Advanced: import your own GLB (not SDK ZIP)",
            "play" to "Open 3D editor in supported browser",
            "play" to "Experimental in-app editor",
            "play" to "Connect 360sona account",
            "info" to "Native avatar SDK: developer setup",
            "info" to "Connection or mobile editor help","back" to "Back"),{i->when(i){0->if(SonaStudioActivity.available())startActivity(Intent(this,SonaStudioActivity::class.java))else setup();1->startActivity(Intent(this,NativeAvatarActivity::class.java));2->browser();3->editor();4->startActivity(Intent(this,SonaAccountActivity::class.java));5->setup();6->help();7->finish()}},{finish()})
        root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun setup(){
        subPage=true
        root.removeAllViews()
        val v=MetroOverlay(this,"Native Avatar SDK",listOf("info" to "Licensed build not included in this APK. Do not import the SDK ZIP as a GLB.",
            "play" to "Build licensed Android edition",
            "play" to "Open 360sona developer portal","info" to "Read SDK installation instructions","back" to "Back"),{i->
            when(i){1->open("https://github.com/S1lentIce/DashX360-Mobile/blob/main/docs/SONA-SDK.md");2->open("https://360sona.com/devs");3->open("https://360sona.com/devs/docs/install");4->menu()}
        },{menu()});root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun help(){
        subPage=true
        root.removeAllViews()
        val v=MetroOverlay(this,"Avatar help",listOf("info" to "Mobile screen warning comes from 360sona itself",
            "info" to "If blocked or rendering fails, try a supported browser",
            "play" to "Open website in browser","back" to "Back"),{i->if(i==2)browser()else if(i==3)menu()},{menu()});root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun open(url:String){runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{Toast.makeText(this,"Browser unavailable",Toast.LENGTH_SHORT).show()}}
    private fun browser(){runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(site)))}.onFailure{Toast.makeText(this,"Browser unavailable",Toast.LENGTH_SHORT).show()}}
    private fun editor(){
        val w=runCatching{WebView(this)}.getOrElse{browser();return}
        web=w;root.removeAllViews()
        val column=android.widget.LinearLayout(this).apply{orientation=android.widget.LinearLayout.VERTICAL}
        val bar=android.widget.LinearLayout(this).apply{setBackgroundColor(0xff41494b.toInt())}
        fun button(label:String,run:()->Unit){bar.addView(android.widget.Button(this).apply{text=label;isAllCaps=false;setOnClickListener{run()}},android.widget.LinearLayout.LayoutParams(0,-2,1f))}
        button("Back"){MetroAudio.back(this);menu()};button("Browser"){browser()};button("Reload"){w.reload()}
        column.addView(bar);column.addView(w,android.widget.LinearLayout.LayoutParams(-1,0,1f));root.addView(column,FrameLayout.LayoutParams(-1,-1))
        w.settings.apply{useWideViewPort=true;loadWithOverviewMode=true;builtInZoomControls=true;displayZoomControls=false;javaScriptEnabled=true;domStorageEnabled=true;allowFileAccess=false;allowContentAccess=false;mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW;setSupportMultipleWindows(false)}
        w.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest):Boolean{
                val uri=r.url
                if(uri.scheme=="https"&&(uri.host=="360sona.com"||uri.host=="www.360sona.com"))return false
                if(r.isForMainFrame&&uri.scheme=="https")Toast.makeText(this@AvatarActivity,"Use browser for external sign-in or links.",Toast.LENGTH_SHORT).show()
                return true
            }
            override fun onRenderProcessGone(v:WebView,d:RenderProcessGoneDetail):Boolean{rendererGone=true;(v.parent as? ViewGroup)?.removeView(v);v.destroy();web=null;menu();return true}
        }
        w.webChromeClient=object:WebChromeClient(){override fun onPermissionRequest(r:PermissionRequest){r.deny()}}
        w.loadUrl(site);w.requestFocus()
    }
    override fun onBackPressed(){MetroAudio.back(this);if(web!=null||subPage)menu()else finish()}
    override fun dispatchKeyEvent(e:KeyEvent):Boolean{if(e.action==KeyEvent.ACTION_DOWN&&e.keyCode==KeyEvent.KEYCODE_BUTTON_MODE){onBackPressed();return true};return super.dispatchKeyEvent(e)}
    override fun onPause(){web?.onPause();super.onPause()}
    override fun onResume(){super.onResume();web?.onResume()}
    override fun onDestroy(){web?.let{(it.parent as? ViewGroup)?.removeView(it);it.destroy()};web=null;super.onDestroy()}
}
