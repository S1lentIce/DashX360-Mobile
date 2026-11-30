package com.zivvoz.dashx360

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

object AchievementNotice{
    fun show(activity:Activity,title:String,points:Int){
        if(activity.isFinishing||activity.isDestroyed)return
        val root=activity.window.decorView as? ViewGroup?:return
        val density=activity.resources.displayMetrics.density
        fun dp(n:Int)=(n*density).toInt()
        val row=LinearLayout(activity).apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(12),dp(8),dp(18),dp(8));background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xFF5C6162.toInt(),0xFF272B2C.toInt())).apply{cornerRadius=dp(25).toFloat();setStroke(dp(1),0xFF858A8C.toInt())}}
        val badge=TextView(activity).apply{text="G";textSize=22f;gravity=Gravity.CENTER;setTextColor(Color.WHITE);background=GradientDrawable().apply{shape=GradientDrawable.OVAL;setColor(0xFF028D02.toInt())}}
        row.addView(badge,LinearLayout.LayoutParams(dp(42),dp(42)))
        val copy=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(12),0,0,0)}
        copy.addView(TextView(activity).apply{text="Achievement unlocked";textSize=14f;setTextColor(Color.WHITE)})
        copy.addView(TextView(activity).apply{text="$points G — $title";textSize=17f;setTextColor(Color.WHITE);maxLines=2})
        row.addView(copy)
        val overlay=FrameLayout(activity)
        root.addView(overlay,ViewGroup.LayoutParams(-1,-1))
        overlay.addView(row,FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply{bottomMargin=dp(25)})
        row.alpha=0f;row.translationY=dp(30).toFloat();row.animate().alpha(1f).translationY(0f).setDuration(200).start()
        row.postDelayed({row.animate().alpha(0f).translationY(dp(24).toFloat()).setDuration(200).withEndAction{root.removeView(overlay)}.start()},3200)
    }
}
