package com.xx.blbl.platform;

import android.content.Context;
import android.widget.Toast;

/**
 * One Toast for the whole app. On Android 11 every new Toast creates its own AccessibilityManager,
 * and Fire OS starts a thread for each of those that never ends.
 */
public final class Toasts {
    private static Toast shared;

    private Toasts() {}

    /** Same arguments as {@link Toast#makeText}; call on the main thread. */
    public static Toast makeText(Context context, CharSequence text, int duration) {
        if (shared == null) shared = Toast.makeText(context.getApplicationContext(), "", duration);
        shared.cancel(); // a toast still on screen would keep its old text
        shared.setText(text == null ? "" : text);
        shared.setDuration(duration);
        return shared;
    }

    public static Toast makeText(Context context, int text, int duration) {
        return makeText(context, context.getText(text), duration);
    }
}
