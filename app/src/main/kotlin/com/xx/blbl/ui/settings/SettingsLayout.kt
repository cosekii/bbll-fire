package com.xx.blbl.ui.settings

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R

private val GROUPS = listOf(
    R.id.button_setting_common,
    R.id.button_setting_appearance,
    R.id.button_setting_play,
    R.id.button_setting_dm,
    R.id.button_setting_about,
    R.id.button_setting_device
)

/** Left from a row returns to the group on screen; right enters the first row on screen. */
class SettingsLayout(context: Context, attributes: AttributeSet?) :
    ConstraintLayout(context, attributes) {
    override fun focusSearch(focused: View, direction: Int): View? {
        val list = findViewById<RecyclerView>(R.id.recyclerViewSetting)
        if (direction == View.FOCUS_LEFT && inside(focused, list)) {
            for (id in GROUPS) {
                val button = findViewById<View>(id)
                if (button.isSelected) return button
            }
        }
        if (direction == View.FOCUS_RIGHT && focused.id in GROUPS) {
            return if (list.isShown) firstRow(list) ?: focused else focused
        }
        return super.focusSearch(focused, direction)
    }

    private fun firstRow(list: RecyclerView): View? {
        val rows = (0 until list.childCount).map(list::getChildAt)
        // A row peeking in at the top is not where the eye is; prefer one shown whole.
        val whole = rows.filter {
            it.top >= list.paddingTop && it.bottom <= list.height - list.paddingBottom
        }
        return (whole + rows).map { it.findViewById<View>(R.id.click_view) ?: it }
            .firstOrNull { it.isFocusable }
    }

    private fun inside(view: View, ancestor: View): Boolean {
        var current: View? = view
        while (current != null) {
            if (current === ancestor) return true
            current = current.parent as? View
        }
        return false
    }
}
