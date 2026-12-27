package com.xx.blbl.ui.settings

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.dialog.PanelDialog

/** The choices of a setting, or a message, for the remote control. */
internal class TvSettingsDialog(context: Context, title: String) :
    PanelDialog(context, R.layout.dialog_setting) {
    private val hint: TextView = part(R.id.text_sub)
    private val list: RecyclerView = part(R.id.recyclerView)
    private val message: TextView = part(R.id.textView)
    private val close: TextView = part(R.id.button_close)
    private var selected = 0
    private var focused = false

    init {
        part<TextView>(R.id.text_title).text = title
        close.setOnClickListener { dismiss() }
        checkNotNull(window).run {
            setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(.35f)
            val widest = context.resources.displayMetrics.widthPixels - Look.px(96)
            setLayout(minOf(Look.px(880), widest), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    /** Also replaces the text of a message on screen. [button] is "OK" unless given. */
    fun say(text: String, button: String? = null) {
        hint.isVisible = false
        list.isVisible = false
        message.text = text
        close.text = button ?: context.getString(android.R.string.ok)
        show()
    }

    fun choose(options: List<String>, current: Int, tip: String, choice: (Int) -> Unit) {
        selected = maxOf(current, 0)
        hint.text = tip
        message.isVisible = false
        close.text = "返回"
        val rows = CardAdapter({ Option(it, current) }) { _, _, after ->
            dismiss()
            choice(options.size - after.size - 1)
        }
        rows.setHasLoadMoreRow(false)
        rows.appendItems(options)
        list.isFocusable = false // RecyclerView ignores the one in the layout.
        list.layoutManager = Rows(context)
        list.adapter = rows
        list.itemAnimator = null
        RecyclerFocus.catchUpIn(this)
        val shown = if (options.size > 7) Look.px(533) else options.size * Look.px(82)
        val available = context.resources.displayMetrics.heightPixels - Look.px(240)
        list.layoutParams.height = minOf(available, shown)
        show()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || focused) return
        focused = true
        list.post {
            if (list.isVisible) {
                list.requestFocusFromTouch()
                RecyclerFocus.request(list, selected)
            } else {
                close.requestFocusFromTouch()
            }
        }
    }

    /** Half of the next row stays in view, so the focused row never lies in the fade. */
    private class Rows(context: Context) : LinearLayoutManager(context) {
        override fun requestChildRectangleOnScreen(
            parent: RecyclerView,
            child: View,
            rect: Rect,
            immediate: Boolean,
            focusedChildVisible: Boolean
        ): Boolean {
            rect.inset(0, -Look.px(41))
            return super.requestChildRectangleOnScreen(
                parent,
                child,
                rect,
                immediate,
                focusedChildVisible
            )
        }
    }

    private class Option(parent: ViewGroup, private val selected: Int) :
        Card<String>(parent, R.layout.cell_setting_option) {
        override fun bind(item: String) {
            itemView.findViewById<TextView>(R.id.text_view_primary).text = item
            itemView.isSelected = bindingAdapterPosition == selected
            itemView.findViewById<View>(R.id.text_mark).isInvisible = !itemView.isSelected
        }
    }
}
