package com.xx.blbl.ui.view

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.drawable.TransitionDrawable
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.view.Gravity
import android.view.PixelCopy
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import com.xx.blbl.platform.Look

private const val WIDTH = 160
private const val HEIGHT = 90
private const val RADIUS = 7
private const val FADE_MS = 220

/** Blurs for both this and [AmbientBackground]. */
internal val blurWorker by lazy {
    val thread = HandlerThread("blur", Process.THREAD_PRIORITY_BACKGROUND)
    thread.start()
    Handler(thread.looper)
}

/** The page, blurred, behind a dialog. Android 11 has no live blur, so this is one still picture. */
class Backdrop(private val activity: Activity) {
    private var shown = false

    fun show(show: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || shown == show) return
        shown = show
        val content = activity.findViewById<FrameLayout>(android.R.id.content)
        content.foregroundGravity = Gravity.FILL
        if (show) copyPage(content) else hide(content)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun hide(content: FrameLayout) {
        val old = content.foreground
        if (old !is TransitionDrawable || Look.reduceMotion) {
            content.foreground = null
            return
        }
        old.reverseTransition(FADE_MS)
        content.postDelayed(
            { if (!shown && content.foreground === old) content.foreground = null },
            FADE_MS.toLong()
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun copyPage(content: FrameLayout) {
        val page = createBitmap(WIDTH, HEIGHT)
        try {
            PixelCopy.request(
                activity.window,
                page,
                { if (it == PixelCopy.SUCCESS) frost(page, content) },
                blurWorker
            )
        } catch (_: IllegalArgumentException) {
            // The window is already going away; the dialog keeps its plain dimming.
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun frost(page: Bitmap, content: FrameLayout) {
        val pixels = IntArray(WIDTH * HEIGHT)
        page.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
        AmbientBackground.blur(pixels, WIDTH, HEIGHT, RADIUS)
        val frosted = AmbientBackground.enlarge(pixels, WIDTH, HEIGHT, 1f)
        page.recycle()
        activity.runOnUiThread {
            if (!shown || activity.isDestroyed) return@runOnUiThread
            val picture = frosted.toDrawable(activity.resources)
            val fade = TransitionDrawable(arrayOf(0.toDrawable(), picture))
            content.foreground = fade
            fade.startTransition(if (Look.reduceMotion) 0 else FADE_MS)
        }
    }
}
