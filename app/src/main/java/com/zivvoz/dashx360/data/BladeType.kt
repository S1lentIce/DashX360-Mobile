package com.zivvoz.dashx360.data

import com.zivvoz.dashx360.R

enum class BladeType(
    val titleRes: Int,
    val bgDrawableRes: Int,
    val headerColor: Int,
    val bladeIndex: Int
) {
    MARKETPLACE(R.string.blade_marketplace, R.drawable.bg_blade_marketplace, 0xFFF59E0B.toInt(), 0),
    XBOX_LIVE(R.string.blade_xboxlive, R.drawable.bg_blade_xboxlive, 0xFFF97316.toInt(), 1),
    GAMES(R.string.blade_games, R.drawable.bg_blade_games, 0xFF22C55E.toInt(), 2),
    MEDIA(R.string.blade_media, R.drawable.bg_blade_media, 0xFF0EA5E9.toInt(), 3),
    SYSTEM(R.string.blade_system, R.drawable.bg_blade_system, 0xFF8B5CF6.toInt(), 4);

    companion object {
        fun fromIndex(index: Int): BladeType {
            return entries.getOrElse(index) { GAMES }
        }
    }
}
