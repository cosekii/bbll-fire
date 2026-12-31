package com.xx.blbl.ui.card

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.platform.TvMotion

/** A titled row of cards on a page of details. */
abstract class Lane<T>(parent: ViewGroup) : Card<T>(parent, R.layout.cell_series_lane) {
    protected val title: TextView = itemView.findViewById(R.id.top_title)
    private val list: RecyclerView = itemView.findViewById(R.id.recyclerView)
    private var newestFirst = true

    protected fun show(cards: CardAdapter<*>) {
        cards.setHasLoadMoreRow(false)
        list.layoutManager =
            LinearLayoutManager(list.context, LinearLayoutManager.HORIZONTAL, false)
        list.adapter = cards
    }

    /** A row that comes back to the screen stays where it was scrolled to. */
    protected fun CardAdapter<*>.showItems(new: List<Any>, watched: Any? = null) {
        if (items == new) return
        replaceItems(new)
        // Second from the left, where Down from the button that plays it goes.
        val before = new.indexOf(watched) - 1
        if (before > 0) {
            (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(before, 0)
        }
    }

    /** Shows the button that turns the cards round. */
    protected fun letReverse(cards: CardAdapter<*>) {
        val order: View = itemView.findViewById(R.id.button_order)
        val label: TextView = itemView.findViewById(R.id.text_order)
        order.isVisible = true
        order.onFocusChangeListener = View.OnFocusChangeListener { view, hasFocus ->
            TvMotion.focus(view, hasFocus)
        }
        if (order.isFocused) TvMotion.focus(order, true)
        order.setOnClickListener {
            newestFirst = !newestFirst
            label.setText(
                if (newestFirst) R.string.negative_sequence else R.string.positive_sequence
            )
            cards.items.reverse()
            cards.notifyItemRangeChanged(0, cards.itemCount)
            // The same place in the other order is some unrelated card.
            list.scrollToPosition(0)
        }
    }

    /** Items that come oldest first, the newest first until the user turns them round. */
    protected fun CardAdapter<*>.showInOrder(new: List<Any>, watched: Any? = null) =
        showItems(if (newestFirst) new.reversed() else new, watched)
}
