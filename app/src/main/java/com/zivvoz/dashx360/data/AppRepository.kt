package com.zivvoz.dashx360.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.zivvoz.dashx360.R

class AppRepository(private val context: Context) {

    fun loadAppsForBlade(bladeType: BladeType): List<AppItem> {
        return when (bladeType) {
            BladeType.MARKETPLACE -> getMarketplaceItems()
            BladeType.XBOX_LIVE -> getXboxLiveItems()
            BladeType.GAMES -> getInstalledGames()
            BladeType.MEDIA -> getMediaApps()
            BladeType.SYSTEM -> getSystemItems()
        }
    }

    private fun getInstalledGames(): List<AppItem> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(intent, 0)
        val gameItems = mutableListOf<AppItem>()

        // Prioritize known emulators and games
        val gameKeywords = listOf("game", "emu", "retroarch", "ppsspp", "aethersx2", "dolphin", "citra", "yuzu", "drastic", "play", "arcade")

        for (info in resolveInfos) {
            val pkg = info.activityInfo.packageName
            if (pkg == context.packageName) continue // Skip self

            val title = info.loadLabel(pm).toString()
            val icon = info.loadIcon(pm)
            val isGameCategory = (info.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0 ||
                    (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                            info.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_GAME)

            val matchesKeyword = gameKeywords.any { pkg.lowercase().contains(it) || title.lowercase().contains(it) }

            if (isGameCategory || matchesKeyword) {
                gameItems.add(AppItem(title, "Xbox 360 Title", pkg, icon, BladeType.GAMES))
            }
        }

        // Se nenhum jogo for identificado como jogo/emulador, lista todos os aplicativos principais instalados
        if (gameItems.isEmpty()) {
            for (info in resolveInfos.take(15)) {
                val pkg = info.activityInfo.packageName
                if (pkg == context.packageName) continue
                gameItems.add(AppItem(info.loadLabel(pm).toString(), "Installed App", pkg, info.loadIcon(pm), BladeType.GAMES))
            }
        }

        return gameItems
    }

    private fun getMediaApps(): List<AppItem> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(intent, 0)
        val mediaKeywords = listOf("youtube", "netflix", "spotify", "music", "video", "media", "vlc", "gallery", "prime", "twitch")

        val mediaItems = mutableListOf<AppItem>()
        for (info in resolveInfos) {
            val pkg = info.activityInfo.packageName
            val title = info.loadLabel(pm).toString()
            if (mediaKeywords.any { pkg.lowercase().contains(it) || title.lowercase().contains(it) }) {
                mediaItems.add(AppItem(title, "Xbox Media Experience", pkg, info.loadIcon(pm), BladeType.MEDIA))
            }
        }

        if (mediaItems.isEmpty()) {
            mediaItems.add(AppItem("Music Player", "Audio Visualizer", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.MEDIA, true, "MUSIC"))
            mediaItems.add(AppItem("Video Library", "Local & Streamed Movies", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.MEDIA, true, "VIDEO"))
            mediaItems.add(AppItem("Picture Viewer", "Photo Gallery", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.MEDIA, true, "GALLERY"))
        }

        return mediaItems
    }

    private fun getMarketplaceItems(): List<AppItem> {
        return listOf(
            AppItem("Google Play Store", "Browse & Download Games", "com.android.vending", ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.MARKETPLACE),
            AppItem("Xbox Game Pass", "Cloud Gaming Library", "com.gamepass", ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.MARKETPLACE),
            AppItem("Featured Demos", "New Release Previews", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.MARKETPLACE),
            AppItem("Game Add-ons", "Expansions & DLC", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.MARKETPLACE)
        )
    }

    private fun getXboxLiveItems(): List<AppItem> {
        return listOf(
            AppItem("Friends List", "See Who's Online", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.XBOX_LIVE),
            AppItem("Messages", "Voice & Text Messages", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.XBOX_LIVE),
            AppItem("Xbox Live Party", "Start a Voice Chat", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.XBOX_LIVE),
            AppItem("Recent Players", "Players Met Online", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.XBOX_LIVE)
        )
    }

    private fun getSystemItems(): List<AppItem> {
        return listOf(
            AppItem("Console Settings", "Display, Audio, Language", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.SYSTEM, true, Settings.ACTION_SETTINGS),
            AppItem("Network Settings", "Wi-Fi & Ethernet Setup", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.SYSTEM, true, Settings.ACTION_WIFI_SETTINGS),
            AppItem("Bluetooth Devices", "Controllers & Audio", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.SYSTEM, true, Settings.ACTION_BLUETOOTH_SETTINGS),
            AppItem("Storage Management", "Manage Installed Packages", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.SYSTEM, true, Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
            AppItem("Dashboard Theme", "Blades / Metro / Custom", null, ContextCompat.getDrawable(context, R.drawable.ic_xbox_logo), BladeType.SYSTEM, true, "THEME_PICKER")
        )
    }
}
