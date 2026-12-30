package com.xx.blbl.ui.search

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import kotlin.math.abs

/** Left and right move one block at a time between the keyboard, history and hot words. */
class SearchHomeLayout(context: Context, attributes: AttributeSet?) :
    ConstraintLayout(context, attributes) {
    override fun focusSearch(focused: View, direction: Int): View? {
        if (direction != View.FOCUS_LEFT && direction != View.FOCUS_RIGHT) {
            return super.focusSearch(focused, direction)
        }
        val blocks = listOfNotNull(
            findViewById<View>(R.id.view_keyboard).takeIf { it.isShown },
            findViewById<RecyclerView>(R.id.recycler_view_center).takeIf {
                it.isShown && (it.adapter?.itemCount ?: 0) > 0
            },
            findViewById<RecyclerView>(R.id.recycler_view_end).takeIf {
                it.isShown && (it.adapter?.itemCount ?: 0) > 0
            }
        )
        val index = blockOf(focused, blocks)
        if (index < 0 || choosing(focused)) return super.focusSearch(focused, direction)
        val next = super.focusSearch(focused, direction)
        if (next != null && blockOf(next, blocks) == index) return next
        val targetIndex = index + if (direction == View.FOCUS_LEFT) -1 else 1
        val target = blocks.getOrNull(targetIndex) ?: return focused
        val candidates = mutableListOf<View>()
        collect(target, candidates)
        return candidates.minWithOrNull(
            compareBy(
                { abs(centerY(it) - centerY(focused)) },
                { abs(centerX(it) - centerX(focused)) }
            )
        ) ?: focused
    }

    private fun blockOf(view: View?, blocks: List<View>): Int {
        var cur = view
        while (cur != null) {
            val index = blocks.indexOfFirst { it === cur }
            if (index >= 0) return index
            cur = cur.parent as? View
        }
        return -1
    }

    private fun choosing(focused: View): Boolean {
        var cur: View? = focused
        while (cur != null) {
            if (cur.id == R.id.view_select) return true
            cur = cur.parent as? View
        }
        return false
    }

    private fun collect(view: View, out: MutableList<View>) {
        if (!view.isShown) return
        if (view !is RecyclerView && view.isFocusable && view.isEnabled) out.add(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collect(view.getChildAt(i), out)
        }
    }

    private fun centerY(view: View): Int {
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return loc[1] + view.height / 2
    }

    private fun centerX(view: View): Int {
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return loc[0] + view.width / 2
    }
}
