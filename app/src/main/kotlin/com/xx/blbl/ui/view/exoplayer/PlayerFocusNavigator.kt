package com.xx.blbl.ui.view.exoplayer

import android.view.KeyEvent
import android.view.View
import com.xx.blbl.R

/** The buttons in their order on the screen. */
private val ACTIONS = intArrayOf(
    R.id.button_play, R.id.button_previous, R.id.button_next,
    R.id.button_rewind, R.id.button_fast_forward, R.id.button_dm_switch,
    R.id.exo_settings, R.id.button_choose_episode, R.id.button_more, R.id.button_comments,
    R.id.button_up_info, R.id.button_subtitle, R.id.button_chapters,
    R.id.button_related,
    R.id.button_repeat, R.id.button_live_settings, R.id.button_restart, R.id.button_close
)

/** The remote's explicit path between the time bar and visible player actions. */
internal class PlayerFocusNavigator(private val controls: View) {
    private val timeBar: View = controls.findViewById(R.id.exo_progress)
    private var lastAction: View? = null

    private val View.available get() = isShown && isEnabled && isFocusable

    private fun actions() = ACTIONS.map { controls.findViewById<View>(it) }.filter { it.available }

    private fun focus(action: View) {
        lastAction = action
        action.requestFocus()
    }

    fun enter() {
        (lastAction?.takeIf { it.available } ?: actions().firstOrNull())?.let(::focus)
    }

    /** False leaves the key to the focused view. */
    fun navigate(event: KeyEvent, relatedShortcut: Boolean): Boolean {
        val key = event.keyCode
        val sideways = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT
        val up = key == KeyEvent.KEYCODE_DPAD_UP
        if (!sideways && !up && key != KeyEvent.KEYCODE_DPAD_DOWN) return false
        val focused = controls.findFocus()
        val onTimeBar = focused === timeBar
        if (onTimeBar && sideways) return false
        if (event.action != KeyEvent.ACTION_DOWN) return true
        if (onTimeBar) {
            if (!up) enter()
            return true
        }
        val buttons = actions()
        val index = buttons.indexOf(focused)
        if (index < 0) {
            enter()
            return true
        }
        lastAction = focused
        if (sideways) {
            val step = if (key == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1
            buttons.getOrNull(index + step)?.let(::focus)
        } else if (up) {
            if (timeBar.available) timeBar.requestFocus()
        } else if (relatedShortcut) {
            buttons.find { it.id == R.id.button_related }?.performClick()
        }
        return true
    }
}
