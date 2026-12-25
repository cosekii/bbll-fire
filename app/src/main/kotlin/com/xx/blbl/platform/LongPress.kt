package com.xx.blbl.platform

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R

/** Long press on a list row, wherever the row puts its focus target. */
object LongPress {
    fun interface Listener {
        fun onLongPress(position: Int): Boolean
    }

    @JvmStatic
    fun onRows(recycler: RecyclerView, listener: Listener) {
        recycler.addOnChildAttachStateChangeListener(
            object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(row: View) {
                    val target = row.findViewById(R.id.click_view) ?: row
                    target.setOnLongClickListener {
                        val position = recycler.getChildAdapterPosition(row)
                        position >= 0 && listener.onLongPress(position)
                    }
                }

                override fun onChildViewDetachedFromWindow(row: View) = Unit
            }
        )
    }
}
