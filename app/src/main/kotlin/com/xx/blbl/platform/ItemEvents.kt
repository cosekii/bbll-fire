package com.xx.blbl.platform

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.ui.adapter.ItemClickCallback
import com.xx.blbl.ui.adapter.ItemFocusCallback

/** Listeners that tell the position of their row. */
object ItemEvents {
    @JvmStatic
    fun click(listener: ItemClickCallback?, holder: RecyclerView.ViewHolder) =
        View.OnClickListener { listener?.onClick(it, holder.bindingAdapterPosition) }

    @JvmStatic
    fun focus(listener: ItemFocusCallback?, holder: RecyclerView.ViewHolder, onlyGained: Boolean) =
        View.OnFocusChangeListener { view, focused ->
            if (focused || !onlyGained) {
                listener?.onFocusChange(view, holder.bindingAdapterPosition, focused)
            }
        }

    @JvmStatic
    fun selected(text: View) =
        View.OnFocusChangeListener { _, focused -> text.isSelected = focused }
}
