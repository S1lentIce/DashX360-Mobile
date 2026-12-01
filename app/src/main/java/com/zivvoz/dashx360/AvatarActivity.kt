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
    private lateinit var root:FrameLayout
    private val site="https://360sona.com/"
    override fun onCreate(state:Bundle?){
        super.onCreate(state);window.decorView.systemUiVisibility=5894
        root=FrameLayout(this).apply{setBackgroundColor(0xff41494b.toInt())};setContentView(root)
        menu()
    }
    private fun menu(){
        web?.let{root.removeView(it);if(!rendererGone)it.destroy()};web=null;rendererGone=false
        root.removeAllViews()
        val v=MetroOverlay(this,"Avatar Studio • 360sona",listOf("play" to "Open classic 3D avatar editor",
            "info" to "Online 360sona editor • not native SDK integration",
            "info" to "Open in supported browser","back" to "Back"),{i->when(i){0->editor();2->browser();3->finish()}},{finish()})
        root.addView(v,FrameLayout.LayoutParams(-1,-1));v.requestFocus()
    }
    private fun browser(){runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(site)))}.onFailure{Toast.makeText(this,"Browser unavailable",Toast.LENGTH_SHORT).show()}}
    private fun editor(){
        val w=runCatching{WebView(this)}.getOrElse{browser();return}
        web=w;root.removeAllViews();root.addView(w,FrameLayout.LayoutParams(-1,-1))
        w.settings.apply{javaScriptEnabled=true;domStorageEnabled=true;allowFileAccess=false;allowContentAccess=false;mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW;setSupportMultipleWindows(false)}
        w.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest):Boolean{
                val uri=r.url
                if(uri.scheme=="https"&&(uri.host=="360sona.com"||uri.host=="www.360sona.com"))return false
                if(r.isForMainFrame&&uri.scheme=="https")Toast.makeText(this@AvatarActivity,"Use browser for external sign-in or links.",Toast.LENGTH_SHORT).show()
                return true
            }
            override fun onRenderProcessGone(v:WebView,d:RenderProcessGoneDetail):Boolean{rendererGone=true;root.removeView(v);v.destroy();web=null;menu();return true}
        }
        w.webChromeClient=object:WebChromeClient(){override fun onPermissionRequest(r:PermissionRequest){r.deny()}}
        w.loadUrl(site);w.requestFocus()
    }
    override fun onBackPressed(){MetroAudio.back(this);if(web!=null)menu()else finish()}
    override fun dispatchKeyEvent(e:KeyEvent):Boolean{if(e.action==KeyEvent.ACTION_DOWN&&e.keyCode==KeyEvent.KEYCODE_BUTTON_MODE){onBackPressed();return true};return super.dispatchKeyEvent(e)}
    override fun onPause(){web?.onPause();super.onPause()}
    override fun onResume(){super.onResume();web?.onResume()}
    override fun onDestroy(){web?.let{root.removeView(it);it.destroy()};web=null;super.onDestroy()}
}
