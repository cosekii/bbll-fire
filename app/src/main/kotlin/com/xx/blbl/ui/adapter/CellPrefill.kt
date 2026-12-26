package com.xx.blbl.ui.adapter

import android.os.Looper
import android.os.MessageQueue
import android.view.View
import androidx.recyclerview.widget.RecyclerView

private const val TYPE = 0
private const val SCREEN = 12

/**
 * Inflates a grid's cells one at a time while the main thread is idle. Replacing a list cannot
 * reuse the cells on screen within the same layout, so a full screen must be waiting in the pool.
 */
class CellPrefill private constructor(private val list: RecyclerView) :
    MessageQueue.IdleHandler,
    View.OnAttachStateChangeListener {
    // One screen for the first layout and one for the replacement of cached data.
    private var left = 2 * SCREEN

    override fun queueIdle(): Boolean {
        val adapter = list.adapter
        if (left == 0 || adapter == null || list.layoutManager == null) return false
        val pool = list.recycledViewPool
        val scrolling = list.scrollState != RecyclerView.SCROLL_STATE_IDLE
        if (scrolling || pool.getRecycledViewCount(TYPE) >= SCREEN) return true
        pool.putRecycledView(adapter.createViewHolder(list, TYPE))
        left--
        // Idle handlers run again only after another message.
        list.post {}
        return left > 0
    }

    override fun onViewAttachedToWindow(view: View) {
        Looper.myQueue().removeIdleHandler(this)
        Looper.myQueue().addIdleHandler(this)
    }

    override fun onViewDetachedFromWindow(view: View) = Looper.myQueue().removeIdleHandler(this)

    companion object {
        /** Call after the adapter and the layout are set; every normal cell must have type 0. */
        fun start(list: RecyclerView) {
            list.recycledViewPool.setMaxRecycledViews(TYPE, 2 * SCREEN)
            val prefill = CellPrefill(list)
            list.addOnAttachStateChangeListener(prefill)
            if (list.isAttachedToWindow) prefill.onViewAttachedToWindow(list)
        }
    }
}
