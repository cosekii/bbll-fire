package com.xx.blbl.ui.card

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.xx.blbl.R
import com.xx.blbl.platform.CellStash
import com.xx.blbl.ui.adapter.PagedListAdapter

/** One item of a list. */
abstract class Card<T>(parent: ViewGroup, layout: Int) :
    RecyclerView.ViewHolder(
        CellStash.take(parent.context, layout)
            ?: LayoutInflater.from(parent.context).inflate(layout, parent, false)
    ) {
    abstract fun bind(item: T)
}

/** A list of cards of one kind. [open] gets the chosen item and those after it. */
open class CardAdapter<T>(
    private val card: (ViewGroup) -> Card<T>,
    private val open: (Context, T, List<T>) -> Unit
) : PagedListAdapter() {
    @Suppress("UNCHECKED_CAST")
    private val cards get() = items as List<T>

    private val parts = Handler(Looper.getMainLooper())

    /** Two lines at once and the others one line per frame, because every card is laid out. */
    fun showInParts(all: List<T>) {
        parts.removeCallbacksAndMessages(null)
        replaceItems(all.take(12))
        showLater(all.drop(12))
    }

    private fun showLater(rest: List<T>) {
        if (rest.isEmpty()) return
        val next = {
            appendItems(rest.take(6))
            showLater(rest.drop(6))
        }
        parts.postDelayed(next, 32)
    }

    override fun createItemHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val holder = card(parent)
        val target = holder.itemView.findViewById(R.id.click_view) ?: holder.itemView
        target.setOnClickListener {
            val position = holder.bindingAdapterPosition
            val item = cards.getOrNull(position)
            if (item != null) open(it.context, item, cards.drop(position + 1))
        }
        // A PagedListFragment puts its own in this place.
        target.setOnLongClickListener {
            offerActions(it.context, cards.getOrNull(holder.bindingAdapterPosition))
        }
        target.onFocusChangeListener = View.OnFocusChangeListener { view, focused ->
            if (focused) rememberFocusedItem(view, holder.bindingAdapterPosition)
        }
        return holder
    }

    @Suppress("UNCHECKED_CAST")
    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is Card<*>) (holder as Card<T>).bind(cards[position])
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        val view = holder.itemView
        view.findViewById<ImageView>(R.id.imageView)?.let {
            Glide.with(view.context.applicationContext).clear(it)
        }
        view.animate().cancel()
        view.scaleX = 1f
        view.scaleY = 1f
    }
}

/** The cards of one row. */
internal fun RecyclerView.showGrid(columns: Int, cards: CardAdapter<*>) {
    cards.setHasLoadMoreRow(false)
    layoutManager = GridLayoutManager(context, columns)
    adapter = cards
    itemAnimator = null
    recycledViewPool.setMaxRecycledViews(0, 12)
}
