package com.xx.blbl.platform

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.core.content.res.ResourcesCompat
import com.xx.blbl.R

/** How many of each layout to keep: two screens of cards, and the rows that hold them. */
private val STOCK = mapOf(
    R.layout.cell_video to 24,
    R.layout.cell_movie to 24,
    R.layout.cell_lane_scrollable to 6,
    R.layout.cell_user to 24
)

/**
 * Cells inflated ahead of time on a background thread. One costs the main thread 4 to 10 ms, and a
 * page needs up to 40 of them in its first frame.
 */
class CellStash private constructor(private val activity: Activity) {
    // Without the activity's own factory, which is not safe to share between threads.
    private val inflater =
        LayoutInflater.from(activity.applicationContext).cloneInContext(activity)
    private val ready = STOCK.mapValues { ArrayDeque<View>() }
    private val thread = HandlerThread("cells").apply { start() }
    private val worker = Handler(thread.looper)

    init {
        STOCK.keys.forEach(::refill)
    }

    private fun refill(layout: Int) {
        worker.post { fill(layout, ready.getValue(layout), STOCK.getValue(layout)) }
    }

    private fun fill(layout: Int, cells: ArrayDeque<View>, count: Int) {
        while (!activity.isDestroyed && synchronized(cells) { cells.size } < count) {
            val cell = try {
                inflater.inflate(layout, FrameLayout(activity), false)
            } catch (unsafeHere: RuntimeException) {
                return // The list inflates its own.
            }
            synchronized(cells) { cells += cell }
        }
    }

    companion object {
        @SuppressLint("StaticFieldLeak") // stop() clears it with its activity.
        private var current: CellStash? = null

        /** Call once the activity has its theme; main thread only, like the other two. */
        @JvmStatic
        fun start(activity: Activity) {
            // AndroidX sets up fonts without a lock; on Android 5 and 6 the thread would crash it.
            ResourcesCompat.getFont(activity, R.font.tv_text)
            current = CellStash(activity)
        }

        @JvmStatic
        fun stop(activity: Activity) {
            val stash = current?.takeIf { it.activity === activity } ?: return
            stash.thread.quit()
            current = null
        }

        /** Null when none is ready. The list replaces the layout parameters with its own kind. */
        internal fun take(context: Context, layout: Int): View? {
            val stash = current?.takeIf { it.activity === context } ?: return null
            val cells = stash.ready[layout] ?: return null
            stash.refill(layout)
            return synchronized(cells) { cells.removeFirstOrNull() }
        }
    }
}
