package com.xx.blbl.platform;

import android.content.Context;
import android.os.Build;
import android.widget.Toast;

/**
 * One Toast for the whole app. On Android 11 every new Toast creates its own AccessibilityManager,
 * and Fire OS starts a thread for each of those that never ends. Older versions get a new one each
 * time, because a reused window there can keep its old size and cut off the text.
 */
public final class Toasts {
    private static Toast shared;

    private Toasts() {}

    /** Same arguments as {@link Toast#makeText}; call on the main thread. */
    public static Toast makeText(Context context, CharSequence text, int duration) {
        if (shared != null) shared.cancel(); // a toast still on screen would keep its old text
        if (shared == null || Build.VERSION.SDK_INT < 30)
            shared = Toast.makeText(context.getApplicationContext(), "", duration);
        shared.setText(text == null ? "" : text);
        shared.setDuration(duration);
        return shared;
    }

    /** Takes the message off the screen, for example when the app closes. */
    public static void cancel() {
        if (shared != null) shared.cancel();
    }

    public static Toast makeText(Context context, int text, int duration) {
        return makeText(context, context.getText(text), duration);
    }
}
