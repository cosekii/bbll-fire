package com.xx.blbl.ui.view.exoplayer

import android.view.KeyEvent
import android.view.View
import android.view.ViewConfiguration

/** Short OK on release keeps its old action; holding OK on a clean picture opens quick reactions. */
internal class HoldOk(
    private val view: View,
    private val canHold: () -> Boolean,
    private val shortPress: (KeyEvent) -> Unit,
    private val longPress: () -> Unit
) {
    private var down: KeyEvent? = null
    private var heldKey: Int? = null

    private val fire = Runnable {
        val saved = down
        down = null
        if (saved != null && canHold()) longPress()
    }

    init {
        view.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) = cancel()
            }
        )
    }

    fun cancel() {
        down = null
        heldKey = null
        view.removeCallbacks(fire)
    }

    fun intercept(event: KeyEvent): Boolean {
        val key = event.keyCode
        if (key != KeyEvent.KEYCODE_DPAD_CENTER && key != KeyEvent.KEYCODE_ENTER) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> onDown(event)
            KeyEvent.ACTION_UP -> onUp(key)
            else -> false
        }
    }

    private fun onDown(event: KeyEvent): Boolean {
        if (event.repeatCount != 0) return heldKey == event.keyCode
        cancel()
        if (!canHold()) return false
        heldKey = event.keyCode
        down = KeyEvent(event)
        view.postDelayed(fire, ViewConfiguration.getLongPressTimeout().toLong())
        return true
    }

    private fun onUp(key: Int): Boolean {
        if (heldKey != key) return false
        val saved = down
        cancel()
        if (saved != null) shortPress(saved)
        return true
    }
}
