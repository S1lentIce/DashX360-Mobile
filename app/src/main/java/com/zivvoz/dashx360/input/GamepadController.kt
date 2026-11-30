package com.zivvoz.dashx360.input

import android.view.KeyEvent
import android.view.MotionEvent

class GamepadController(
    private val onPreviousBlade: () -> Unit,
    private val onNextBlade: () -> Unit,
    private val onSelect: () -> Unit,
    private val onBack: () -> Unit,
    private val onDetails: () -> Unit,
    private val onOpenGuide: () -> Unit
) {

    private var lastStickX = 0f
    private val stickThreshold = 0.5f

    fun handleKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_L1 -> {
                onPreviousBlade()
                true
            }
            KeyEvent.KEYCODE_BUTTON_R1 -> {
                onNextBlade()
                true
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                onSelect()
                true
            }
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> {
                onBack()
                true
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                onDetails()
                true
            }
            KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_MODE -> {
                onOpenGuide()
                true
            }
            else -> false
        }
    }

    fun handleGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK) {
            val axisX = event.getAxisValue(MotionEvent.AXIS_X)
            if (axisX < -stickThreshold && lastStickX >= -stickThreshold) {
                onPreviousBlade()
            } else if (axisX > stickThreshold && lastStickX <= stickThreshold) {
                onNextBlade()
            }
            lastStickX = axisX
            return true
        }
        return false
    }
}
