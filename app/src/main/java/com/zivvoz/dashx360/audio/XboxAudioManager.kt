package com.zivvoz.dashx360.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.zivvoz.dashx360.R

class XboxAudioManager(context: Context) {

    private val soundPool: SoundPool
    private val sndBladeSlide: Int
    private val sndNavClick: Int
    private val sndSelect: Int
    private val sndBack: Int
    private val sndGuideOpen: Int
    private val sndGuideClose: Int
    private val sndAchievement: Int

    init {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(audioAttributes)
            .build()

        sndBladeSlide   = soundPool.load(context, R.raw.blade_slide, 1)
        sndNavClick     = soundPool.load(context, R.raw.nav_click, 1)
        sndSelect       = soundPool.load(context, R.raw.select_chime, 1)
        sndBack         = soundPool.load(context, R.raw.back_whoosh, 1)
        sndGuideOpen    = soundPool.load(context, R.raw.guide_open, 1)
        sndGuideClose   = soundPool.load(context, R.raw.guide_close, 1)
        sndAchievement = soundPool.load(context, R.raw.achievement_unlocked, 1)
    }

    fun playBladeSlide() {
        soundPool.play(sndBladeSlide, 1.0f, 1.0f, 1, 0, 1.0f)
    }

    fun playNavClick() {
        soundPool.play(sndNavClick, 0.6f, 0.6f, 0, 0, 1.0f)
    }

    fun playSelect() {
        soundPool.play(sndSelect, 0.9f, 0.9f, 1, 0, 1.0f)
    }

    fun playBack() {
        soundPool.play(sndBack, 0.8f, 0.8f, 1, 0, 1.0f)
    }

    fun playGuideOpen() {
        soundPool.play(sndGuideOpen, 0.9f, 0.9f, 1, 0, 1.0f)
    }

    fun playGuideClose() {
        soundPool.play(sndGuideClose, 0.7f, 0.7f, 1, 0, 1.0f)
    }

    fun playAchievement() {
        soundPool.play(sndAchievement, 1.0f, 1.0f, 2, 0, 1.0f)
    }

    fun release() {
        soundPool.release()
    }
}
