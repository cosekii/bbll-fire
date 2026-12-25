package com.xx.blbl.platform

import android.view.View
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator

/** Only transforms the focused view; never changes grid measurements. */
object TvMotion {
    /** Leaves fast and settles slowly, like the focus spring of tvOS. */
    @JvmField val SETTLE: Interpolator = PathInterpolator(.2f, .9f, .25f, 1f)

    /** Some Fire TVs run animations at 0.5, which cuts short ones to a jump. */
    internal var systemScale = 1f

    @JvmStatic
    fun duration(ms: Int): Long = when {
        Look.reduceMotion -> 0
        systemScale > 0 && systemScale < 1 -> (ms / systemScale).toLong()
        else -> ms.toLong()
    }

    @JvmStatic
    fun focus(view: View, focused: Boolean) {
        val grows = focused && Look.focus != Look.OUTLINE
        // A wide pill grows as many px as a card.
        val growth = Look.px(24).toFloat() / view.width.coerceAtLeast(1)
        val scale = if (grows) 1 + growth.coerceAtMost(.08f) else 1f
        view.animate().cancel()
        view.animate().scaleX(scale).scaleY(scale)
            .setDuration(duration(260)).setInterpolator(SETTLE).start()
    }
}
