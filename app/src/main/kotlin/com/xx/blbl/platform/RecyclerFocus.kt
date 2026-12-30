package com.xx.blbl.platform

import android.app.Dialog
import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Only the latest request may focus a row after an asynchronous layout or attachment. */
object RecyclerFocus {
    private val pending = WeakHashMap<RecyclerView, WeakReference<Request>>()

    /**
     * Call before a direction key moves the focus. A held key moves it faster than the list scrolls
     * smoothly; the focused card then lies outside the list, the next layout removes it, and the
     * focus falls to the first button of the window.
     */
    fun catchUp(focused: View?) {
        val behind = generateSequence(focused?.parent) { it.parent }
            .filterIsInstance<RecyclerView>()
            .filter { it.scrollState == RecyclerView.SCROLL_STATE_SETTLING }
            .onEach { it.stopScroll() }
            .count()
        if (focused == null || behind == 0) return
        focused.requestRectangleOnScreen(Rect(0, 0, focused.width, focused.height), true)
    }

    /** [catchUp] for the lists of a dialog, which has its own window. */
    fun catchUpIn(dialog: Dialog) = dialog.setOnKeyListener { _, _, event ->
        if (event.action == KeyEvent.ACTION_DOWN) catchUp(dialog.currentFocus)
        false
    }

    fun request(recycler: RecyclerView, position: Int) {
        cancel(recycler)
        if (position !in 0 until (recycler.adapter?.itemCount ?: 0)) return
        val request = Request(recycler, position)
        pending[recycler] = WeakReference(request)
        recycler.addOnLayoutChangeListener(request)
        recycler.addOnAttachStateChangeListener(request)
        recycler.scrollToPosition(position)
        recycler.post(request)
    }

    fun cancel(recycler: RecyclerView) {
        pending[recycler]?.get()?.cancel()
    }

    private class Request(private val recycler: RecyclerView, private val position: Int) :
        Runnable,
        View.OnLayoutChangeListener,
        View.OnAttachStateChangeListener {
        private var canceled = false

        override fun run() {
            if (canceled || !recycler.isAttachedToWindow || !recycler.isShown) return
            val row = recycler.findViewHolderForAdapterPosition(position)?.itemView ?: return
            if ((row.findViewById(R.id.click_view) ?: row).requestFocus()) cancel()
        }

        fun cancel() {
            canceled = true
            recycler.removeCallbacks(this)
            recycler.removeOnLayoutChangeListener(this)
            recycler.removeOnAttachStateChangeListener(this)
            if (pending[recycler]?.get() === this) pending.remove(recycler)
        }

        override fun onLayoutChange(
            view: View,
            left: Int,
            top: Int,
            right: Int,
            bottom: Int,
            oldLeft: Int,
            oldTop: Int,
            oldRight: Int,
            oldBottom: Int
        ) = run()

        override fun onViewAttachedToWindow(view: View) {
            recycler.post(this)
        }

        override fun onViewDetachedFromWindow(view: View) = cancel()
    }
}

/**
 * Focuses [focus] and scrolls its row to the middle of the list, with earlier rows above it and
 * the last row on the bottom edge of a full-height list. When [requestFocus] is off, only scrolls
 * (and cancels a pending focus request) so focus can stay on a side column.
 */
internal fun focusSettingRow(
    list: RecyclerView,
    focus: Int,
    rowHeight: Int = Look.px(90),
    requestFocus: Boolean = true
) {
    if (requestFocus) RecyclerFocus.request(list, focus) else RecyclerFocus.cancel(list)
    list.post {
        val manager = list.layoutManager as? LinearLayoutManager ?: return@post
        val count = list.adapter?.itemCount ?: 0
        // Keep paddingBottom outside the window that direction keys keep a row inside.
        val height = list.height - list.paddingBottom
        if (count == 0 || height <= 0) return@post
        val span = (manager as? GridLayoutManager)?.spanCount ?: 1
        val target = focus.coerceIn(0, count - 1)
        val row = target / span
        val rowCount = (count + span - 1) / span
        val maxScroll = (rowCount * rowHeight - height).coerceAtLeast(0)
        val scroll = (row * rowHeight - (height - rowHeight) / 2).coerceIn(0, maxScroll)
        manager.scrollToPositionWithOffset(row * span, row * rowHeight - scroll)
    }
}
