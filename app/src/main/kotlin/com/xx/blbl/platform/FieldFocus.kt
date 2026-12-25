package com.xx.blbl.platform

import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import com.xx.blbl.ui.MainActivity

/** Lets the remote's direction keys leave a text field. */
object FieldFocus {
    /**
     * Android 9 text fields swallow every direction key, so the focus could never leave. Other
     * versions first spend one press on moving the cursor.
     *
     * @param host the activity whose top bar the field sits under, or null in a dialog
     */
    @JvmStatic
    fun letLeave(field: EditText, host: MainActivity?) {
        field.setOnKeyListener { _, key, event ->
            val direction = field.wayOut(key)
            when {
                direction == 0 || event.action != KeyEvent.ACTION_DOWN -> false
                host?.onKeyDown(key, event) == true -> true
                else -> field.focusSearch(direction)?.requestFocus(direction) == true
            }
        }
    }

    private fun EditText.wayOut(key: Int) = when (key) {
        KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
        KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
        KeyEvent.KEYCODE_DPAD_LEFT -> if (selectionStart <= 0) View.FOCUS_LEFT else 0
        KeyEvent.KEYCODE_DPAD_RIGHT -> if (selectionEnd >= length()) View.FOCUS_RIGHT else 0
        else -> 0
    }
}
