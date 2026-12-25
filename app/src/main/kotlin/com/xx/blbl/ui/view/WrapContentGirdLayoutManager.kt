package com.xx.blbl.ui.view

import android.content.Context
import android.util.Log
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.ui.adapter.PagedListAdapter

/** A grid whose last row can ask for more. */
open class WrapContentGirdLayoutManager(context: Context, spanCount: Int) :
    GridLayoutManager(context, spanCount) {
    /**
     * Runs on DOWN from the last row, where focus then stays. Nothing scrolls there, so a page that
     * failed to load would not be asked for again.
     */
    @JvmField var downAtEnd: Runnable? = null
    private var loadMoreAdapter: PagedListAdapter? = null

    override fun onInterceptFocusSearch(focused: View, direction: Int): View? {
        val action = downAtEnd.takeIf { direction == View.FOCUS_DOWN } ?: return null
        val item = findContainingItemView(focused) ?: return null
        val last = (loadMoreAdapter?.items?.size ?: itemCount) - 1
        val position = getPosition(item)
        if (last < 0 || position < 0 || row(position) < row(last)) return null
        action.run()
        // Brings the load-more row, and what it says, into view.
        (item.parent as RecyclerView).smoothScrollToPosition(itemCount - 1)
        return focused
    }

    private fun row(position: Int) = spanSizeLookup.getSpanGroupIndex(position, spanCount)

    /** The load-more row takes the whole width. */
    fun widenLoadMoreRow(adapter: PagedListAdapter) {
        loadMoreAdapter = adapter
        spanSizeLookup = object : SpanSizeLookup() {
            override fun getSpanSize(position: Int) =
                if (position == adapter.items.size) spanCount else 1
        }
    }

    override fun supportsPredictiveItemAnimations() = false

    /** RecyclerView throws when a list changed without telling it. */
    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        try {
            super.onLayoutChildren(recycler, state)
        } catch (failure: IndexOutOfBoundsException) {
            Log.e("LayoutManager", "The list changed without a notice", failure)
        }
    }
}
