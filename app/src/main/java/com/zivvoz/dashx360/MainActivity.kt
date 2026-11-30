package com.zivvoz.dashx360

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Toast
import com.zivvoz.dashx360.audio.XboxAudioManager
import com.zivvoz.dashx360.data.AppItem
import com.zivvoz.dashx360.data.AppRepository
import com.zivvoz.dashx360.data.BladeType
import com.zivvoz.dashx360.input.GamepadController
import com.zivvoz.dashx360.ui.BladesAdapter
import com.zivvoz.dashx360.ui.BladesContainerView
import com.zivvoz.dashx360.ui.XboxGuideDialog

class MainActivity : Activity() {

    private lateinit var audioManager: XboxAudioManager
    private lateinit var appRepository: AppRepository
    private lateinit var bladesContainer: BladesContainerView
    private lateinit var bladesAdapter: BladesAdapter
    private lateinit var gamepadController: GamepadController
    private var currentFocusedItem: AppItem? = null
    private var guideDialog: XboxGuideDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        hideSystemUI()

        audioManager = XboxAudioManager(this)
        appRepository = AppRepository(this)
        bladesContainer = findViewById(R.id.bladesContainer)

        bladesAdapter = BladesAdapter(
            items = emptyList(),
            onItemClick = { item -> handleAppLaunch(item) },
            onItemFocus = { item ->
                currentFocusedItem = item
                audioManager.playNavClick()
            }
        )
        bladesContainer.setAdapter(bladesAdapter)

        // Configura a troca de Blade
        bladesContainer.onBladeChangeListener = { newBlade ->
            audioManager.playBladeSlide()
            loadBladeContent(newBlade)
        }

        // Carrega a Blade inicial de Jogos
        loadBladeContent(BladeType.GAMES)

        // Controlador de Gamepad
        gamepadController = GamepadController(
            onPreviousBlade = { bladesContainer.previousBlade() },
            onNextBlade = { bladesContainer.nextBlade() },
            onSelect = {
                currentFocusedItem?.let { handleAppLaunch(it) }
            },
            onBack = {
                audioManager.playBack()
            },
            onDetails = {
                currentFocusedItem?.let {
                    audioManager.playSelect()
                    Toast.makeText(this, "${it.title}: ${it.subtitle}", Toast.LENGTH_SHORT).show()
                }
            },
            onOpenGuide = {
                openXboxGuide()
            }
        )

        findViewById<View>(R.id.profileCapsule)?.setOnClickListener {
            audioManager.playAchievement()
            Toast.makeText(this, "Xbox Live: Connected as Player 1", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadBladeContent(bladeType: BladeType) {
        val items = appRepository.loadAppsForBlade(bladeType)
        bladesContainer.updateBladeContent(items)
        if (items.isNotEmpty()) {
            currentFocusedItem = items[0]
        }
    }

    private fun handleAppLaunch(item: AppItem) {
        audioManager.playSelect()

        if (item.packageName != null) {
            val launchIntent = packageManager.getLaunchIntentForPackage(item.packageName)
            if (launchIntent != null) {
                startActivity(launchIntent)
            } else {
                Toast.makeText(this, "App não encontrado: ${item.title}", Toast.LENGTH_SHORT).show()
            }
        } else if (item.isSystemAction && item.systemActionType != null) {
            try {
                startActivity(Intent(item.systemActionType))
            } catch (e: Exception) {
                Toast.makeText(this, "Ação do sistema: ${item.title}", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "Xbox 360: ${item.title}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openXboxGuide() {
        if (guideDialog == null || !guideDialog!!.isShowing) {
            guideDialog = XboxGuideDialog(this, audioManager)
            guideDialog?.show()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (gamepadController.handleKeyDown(keyCode, event)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (gamepadController.handleGenericMotionEvent(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
            )
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemUI()
    }

    override fun onDestroy() {
        super.onDestroy()
        audioManager.release()
    }
}
