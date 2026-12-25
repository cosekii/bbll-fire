package com.xx.blbl.platform

import android.content.Context
import android.os.Build
import android.widget.Toast

/**
 * One Toast for the whole app. On Android 11 every new Toast creates its own AccessibilityManager,
 * and Fire OS starts a thread for each of those that never ends. Older versions get a new one each
 * time, because a reused window there can keep its old size and cut off the text.
 */
object Toasts {
    private var shared: Toast? = null

    /** Same arguments as [Toast.makeText]; call on the main thread. */
    @JvmStatic
    fun makeText(context: Context, text: CharSequence?, duration: Int): Toast {
        cancel() // A toast still on screen would keep its old text.
        val toast = shared?.takeIf { Build.VERSION.SDK_INT >= 30 }
            ?: Toast.makeText(context.applicationContext, "", duration).also { shared = it }
        toast.setText(text ?: "")
        toast.duration = duration
        return toast
    }

    @JvmStatic
    fun makeText(context: Context, text: Int, duration: Int) =
        makeText(context, context.getText(text), duration)

    /** Takes the message off the screen, for example when the app closes. */
    @JvmStatic
    fun cancel() {
        shared?.cancel()
    }
}
