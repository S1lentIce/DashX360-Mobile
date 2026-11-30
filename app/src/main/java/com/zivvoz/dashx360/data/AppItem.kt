package com.zivvoz.dashx360.data

import android.graphics.drawable.Drawable

data class AppItem(
    val title: String,
    val subtitle: String,
    val packageName: String? = null,
    val icon: Drawable? = null,
    val bladeType: BladeType = BladeType.GAMES,
    val isSystemAction: Boolean = false,
    val systemActionType: String? = null
)
