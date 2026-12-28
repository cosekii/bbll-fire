package com.xx.blbl.ui.adapter

import android.os.Parcelable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.platform.RecyclerFocus

private const val LOAD_MORE = 123456

/** A list that knows its last focused row and can end with a row that loads more. */
abstract class PagedListAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private class LoadMoreRow(parent: ViewGroup) :
        RecyclerView.ViewHolder(
            LayoutInflater.from(parent.context).inflate(R.layout.view_load_more, parent, false)
        ) {
        private val progress: View = itemView.findViewById(R.id.progressBar)
        private val text: TextView = itemView.findViewById(R.id.text_load_more)

        fun show(failed: Boolean) {
            progress.isVisible = !failed
            text.setText(if (failed) R.string.load_more_failed else R.string.loading)
        }
    }

    val items = ArrayList<Any?>()
    var lastFocusedItem: View? = null
    private var list: RecyclerView? = null
    private var hasLoadMoreRow = true
    private var loadFailed = false

    abstract fun createItemHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder

    fun itemAt(position: Int) = items.getOrNull(position)

    open fun appendItems(more: List<Any?>) {
        val start = items.size
        items.addAll(more)
        notifyItemRangeInserted(start, items.size - start)
    }

    open fun replaceItems(data: List<Any?>) {
        val next = ArrayList(data)
        // The focused row is about to go, and the focus would fall to the first button of the window.
        val focused = list?.takeIf { rows ->
            val row = rows.focusedChild?.let(rows::getChildViewHolder)
            // A header has an adapter of its own, and keeps the focus.
            row != null && row.bindingAdapter.let { it == null || it === this }
        }
        lastFocusedItem = null
        val before = items.size
        items.clear()
        notifyItemRangeRemoved(0, before)
        items.addAll(next)
        notifyItemRangeInserted(0, next.size)
        if (next.isNotEmpty()) focused?.let { RecyclerFocus.request(it, 0) }
        // The load-more row stays, and the list would follow it down past the new rows.
        (list?.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(0, 0)
    }

    open fun rememberFocusedItem(view: View, position: Int) {
        lastFocusedItem = view
    }

    open fun restoreFocus() {
        lastFocusedItem?.requestFocus()
    }

    open fun clearRememberedFocus() {
        lastFocusedItem = null
    }

    open fun cancelPendingUpdates() = Unit

    open fun resetPositionOnNextUpdate() = Unit

    open fun captureViewportState(layout: LinearLayoutManager): Parcelable? =
        layout.onSaveInstanceState()

    open fun restoreViewportState(state: Parcelable?, layout: LinearLayoutManager) =
        layout.onRestoreInstanceState(state)

    fun setHasLoadMoreRow(hasMore: Boolean) {
        if (hasLoadMoreRow == hasMore) return
        hasLoadMoreRow = hasMore
        if (hasMore) notifyItemInserted(items.size) else notifyItemRemoved(items.size)
    }

    fun loadFailed() = loadFailed

    /** The last row either loads or says that it could not. */
    fun setLoadFailed(failed: Boolean) {
        if (loadFailed == failed) return
        loadFailed = failed
        (list?.findViewHolderForAdapterPosition(items.size) as? LoadMoreRow)?.show(failed)
    }

    override fun onAttachedToRecyclerView(view: RecyclerView) {
        super.onAttachedToRecyclerView(view)
        list = view
    }

    override fun onDetachedFromRecyclerView(view: RecyclerView) {
        list = null
        super.onDetachedFromRecyclerView(view)
    }

    override fun onViewAttachedToWindow(holder: RecyclerView.ViewHolder) {
        (holder as? LoadMoreRow)?.show(loadFailed)
    }

    final override fun getItemCount() = items.size + if (hasLoadMoreRow) 1 else 0

    override fun getItemViewType(position: Int) = if (position == items.size) LOAD_MORE else 0

    final override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        if (viewType == LOAD_MORE) LoadMoreRow(parent) else createItemHolder(parent, viewType)
}
