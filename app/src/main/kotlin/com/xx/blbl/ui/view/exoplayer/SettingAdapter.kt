package com.xx.blbl.ui.view.exoplayer

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.common.PlayerSettingModel
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus

/** What a row of the settings is, as [PlayerSettingModel.type] numbers it. */
internal object RowType {
    const val PAGE = 0
    const val HEADER = 1
    const val CHOICE = 2
    const val SWITCH = 3
}

internal const val ON = "开"

/** The rows of one page of the player settings. */
internal class SettingAdapter(private val onClick: (Int) -> Unit) :
    RecyclerView.Adapter<SettingAdapter.Holder>() {
    class Holder(view: View) : RecyclerView.ViewHolder(view)

    var rows: List<PlayerSettingModel> = emptyList()
        @SuppressLint("NotifyDataSetChanged")
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    override fun getItemCount() = rows.size

    override fun getItemViewType(position: Int) = rows[position].type

    override fun onCreateViewHolder(parent: ViewGroup, type: Int): Holder {
        val header = type == RowType.HEADER
        val layout =
            if (header) R.layout.cell_player_setting_head else R.layout.cell_player_setting
        val holder = Holder(LayoutInflater.from(parent.context).inflate(layout, parent, false))
        if (!header) {
            holder.itemView.findViewById<View>(R.id.click_view).setOnClickListener {
                val position = holder.bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onClick(position)
            }
        }
        return holder
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        val view = holder.itemView
        val header = row.type == RowType.HEADER
        view.findViewById<TextView>(if (header) R.id.textView else R.id.text_view_primary).text =
            row.title
        val value = view.findViewById<TextView>(
            if (header) R.id.subTextView else R.id.text_view_sub
        )
        value.text = row.showValue
        value.isVisible = row.showValue.isNotEmpty()
        if (header) return
        val icon = view.findViewById<ImageView>(R.id.imageView)
        icon.isVisible = row.icon != 0
        icon.setImageResource(row.icon)
        view.findViewById<View>(R.id.icon_more).isVisible = row.type == RowType.PAGE
        view.findViewById<View>(R.id.icon_check).isVisible =
            row.type == RowType.CHOICE && row.check
        val toggle = view.findViewById<ImageView>(R.id.tv_setting_toggle)
        toggle.isVisible = row.type == RowType.SWITCH
        toggle.setImageResource(
            if (row.showValue == ON) R.drawable.tv_switch_on else R.drawable.tv_switch_off
        )
    }
}

/** Focuses [focus] and, on a page longer than the list, scrolls it into the middle of the list. */
internal fun focusSettingRow(list: RecyclerView, focus: Int) {
    RecyclerFocus.request(list, focus)
    list.post {
        val manager = list.layoutManager as? LinearLayoutManager ?: return@post
        val row = Look.px(90)
        val height = list.height
        val long = height > 0 && (list.adapter?.itemCount ?: 0) * row > height
        val offset = minOf((height - row) / 2, focus * row).coerceAtLeast(0)
        manager.scrollToPositionWithOffset(if (long) focus else 0, if (long) offset else 0)
    }
}
