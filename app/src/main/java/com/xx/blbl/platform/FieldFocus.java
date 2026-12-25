package com.xx.blbl.platform;

import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;

import com.xx.blbl.ui.MainActivity;

/** Lets the remote's direction keys leave a text field. */
public final class FieldFocus {
    private FieldFocus() {}

    /**
     * Android 9 text fields swallow every direction key, so the focus could never leave. Other
     * versions first spend one press on moving the cursor.
     *
     * @param host the activity whose top bar the field sits under, or null in a dialog
     */
    public static void letLeave(EditText field, MainActivity host) {
        field.setOnKeyListener(
                (view, key, event) -> {
                    int direction = directionOut(field, key);
                    if (direction == 0 || event.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (host != null && host.onKeyDown(key, event)) return true;
                    View next = field.focusSearch(direction);
                    return next != null && next.requestFocus(direction);
                });
    }

    private static int directionOut(EditText field, int key) {
        if (key == KeyEvent.KEYCODE_DPAD_UP) return View.FOCUS_UP;
        if (key == KeyEvent.KEYCODE_DPAD_DOWN) return View.FOCUS_DOWN;
        if (key == KeyEvent.KEYCODE_DPAD_LEFT && field.getSelectionStart() <= 0)
            return View.FOCUS_LEFT;
        if (key == KeyEvent.KEYCODE_DPAD_RIGHT && field.getSelectionEnd() >= field.length())
            return View.FOCUS_RIGHT;
        return 0;
    }
}
