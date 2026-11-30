package com.zivvoz.dashx360.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import com.zivvoz.dashx360.R
import com.zivvoz.dashx360.audio.XboxAudioManager

class XboxGuideDialog(
    context: Context,
    private val audioManager: XboxAudioManager
) : Dialog(context, R.style.XboxGuideDialogTheme) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.dialog_xbox_guide)

        window?.apply {
            setLayout(
                (360 * context.resources.displayMetrics.density).toInt(),
                WindowManager.LayoutParams.MATCH_PARENT
            )
            setGravity(Gravity.START)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.65f)
        }

        findViewById<View>(R.id.guideItemDashboard)?.setOnClickListener {
            audioManager.playSelect()
            dismiss()
        }

        findViewById<View>(R.id.guideItemAchievements)?.setOnClickListener {
            audioManager.playAchievement()
            Toast.makeText(context, "Achievement Unlocked! (25G - Master Chief)", Toast.LENGTH_SHORT).show()
        }

        findViewById<View>(R.id.guideItemMedia)?.setOnClickListener {
            audioManager.playSelect()
            Toast.makeText(context, "Xbox 360 Media Player", Toast.LENGTH_SHORT).show()
            dismiss()
        }

        findViewById<View>(R.id.guideItemSettings)?.setOnClickListener {
            audioManager.playSelect()
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
            dismiss()
        }

        findViewById<View>(R.id.guideItemPower)?.setOnClickListener {
            audioManager.playBack()
            dismiss()
        }
    }

    override fun show() {
        audioManager.playGuideOpen()
        super.show()
    }

    override fun dismiss() {
        audioManager.playGuideClose()
        super.dismiss()
    }
}
