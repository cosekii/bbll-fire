package com.xx.blbl.ui.card

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R

/** A titled row of cards on a page of details. */
abstract class Lane<T>(parent: ViewGroup) : Card<T>(parent, R.layout.cell_series_lane) {
    protected val title: TextView = itemView.findViewById(R.id.top_title)
    private var newestFirst = true

    protected fun show(cards: CardAdapter<*>) {
        cards.setHasLoadMoreRow(false)
        itemView.findViewById<RecyclerView>(R.id.recyclerView).run {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = cards
        }
    }

    /** A row that comes back to the screen stays where it was scrolled to. */
    protected fun CardAdapter<*>.showItems(new: List<Any>) {
        if (items != new) replaceItems(new)
    }

    /** Shows the button that turns the cards round. */
    protected fun letReverse(cards: CardAdapter<*>) {
        val order: View = itemView.findViewById(R.id.button_order)
        val label: TextView = itemView.findViewById(R.id.text_order)
        order.isVisible = true
        order.setOnClickListener {
            newestFirst = !newestFirst
            label.setText(
                if (newestFirst) R.string.negative_sequence else R.string.positive_sequence
            )
            // In place, so that the list stays where it is.
            cards.items.reverse()
            cards.notifyItemRangeChanged(0, cards.itemCount)
        }
    }

    /** Items that come oldest first, the newest first until the user turns them round. */
    protected fun CardAdapter<*>.showInOrder(new: List<Any>) =
        showItems(if (newestFirst) new.reversed() else new)
}
