package com.xx.blbl.ui.search

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R

/** UP past the first row or from the status line lands on the selected category tab. */
class SearchResultsLayout(context: Context, attributes: AttributeSet?) :
    FrameLayout(context, attributes) {
    override fun focusSearch(focused: View, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        if (direction != View.FOCUS_UP) {
            // ViewPager2's inner list can hand back a page beside this one, off the screen.
            if (next != null && next !== focused && !next.getGlobalVisibleRect(Rect())) {
                return focused
            }
            return next
        }
        val list = findViewById<View>(R.id.recyclerView)
        if (isUnder(next, list)) return next
        // rootView also holds pages behind this one; only this page's tabs are on screen.
        val results = generateSequence(parent) { it?.parent }
            .filterIsInstance<View>()
            .firstOrNull { it.id == R.id.view_search_result }
        val tabs = results?.findViewById<TabLayout>(R.id.tab_search_result)
        val tab = tabs?.takeIf { it.isShown }
            ?.getTabAt(tabs.selectedTabPosition.coerceAtLeast(0))?.view
        return tab?.takeIf { it.isShown } ?: focused
    }

    override fun addFocusables(views: ArrayList<View>, direction: Int, focusableMode: Int) {
        val pager = parent?.parent as? ViewPager2
        val holder = parent as? RecyclerView
        if (pager != null && holder != null) {
            val position = holder.getChildAdapterPosition(this)
            val current = position == RecyclerView.NO_POSITION || position == pager.currentItem
            // Pages beside the current one sit off screen; moving to them shows no focus.
            if (!current && !hasFocus()) return
        }
        super.addFocusables(views, direction, focusableMode)
    }

    private fun isUnder(view: View?, parent: View): Boolean =
        generateSequence(view) { it.parent as? View }.any { it === parent }
}
