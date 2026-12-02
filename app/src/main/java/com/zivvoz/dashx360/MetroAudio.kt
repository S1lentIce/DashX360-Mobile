package com.zivvoz.dashx360
import android.content.Context
import android.media.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
/** Shared back cue. Prefer original imported audio, fall back to a distinct local tone. */
object MetroAudio {
    private var last=0L
    private var player:MediaPlayer?=null
    private var tone:ToneGenerator?=null
    private val handler=Handler(Looper.getMainLooper())
    fun select(context:Context)=cue(context,false)
    fun back(context:Context)=cue(context,true)
    private fun cue(context:Context,back:Boolean){
        if(!context.getSharedPreferences("upstream",0).getBoolean("sounds",true))return
        val now=SystemClock.uptimeMillis();if(now-last<100)return;last=now
        val root=File(context.filesDir,"upstream-art/Audio/Sounds")
        val file=(if(back)listOf("14. Back.mp3","15. Back 2.mp3","guide-back.wav","select-out-menu.wav")else listOf("10. Select A.mp3","tile-hover.wav")).map{File(root,it)}.firstOrNull{it.isFile}
        fun fallback(){
            runCatching{tone?.release();val t=ToneGenerator(AudioManager.STREAM_MUSIC,45);tone=t;t.startTone(if(back)ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP,110);handler.postDelayed({if(tone===t){tone=null;t.release()}},180)}
        }
        if(file==null){fallback();return}
        runCatching{
            player?.release()
            val m=MediaPlayer();player=m
            m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            m.setDataSource(file.absolutePath);m.setVolume(.75f,.75f)
            m.setOnPreparedListener{if(player===it)it.start()}
            m.setOnCompletionListener{if(player===it){player=null;it.release()}}
            m.setOnErrorListener{v,_,_->if(player===v){player=null;v.release();fallback()};true}
            m.prepareAsync()
        }.onFailure{runCatching{player?.release()};player=null;fallback()}
    }
}
