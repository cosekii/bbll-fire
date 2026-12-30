package com.xx.blbl.ui.search

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R

/** UP past the first row or from the status line lands on the selected category tab. */
class SearchResultsLayout(context: Context, attributes: AttributeSet?) :
    FrameLayout(context, attributes) {
    override fun focusSearch(focused: View, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        if (direction != View.FOCUS_UP) return next
        val list = findViewById<View>(R.id.recyclerView)
        if (isUnder(next, list)) return next
        val tabs: TabLayout = rootView.findViewById(R.id.tab_search_result)
        val index = tabs.selectedTabPosition.coerceAtLeast(0)
        return tabs.getTabAt(index)?.view ?: tabs
    }

    private fun isUnder(view: View?, parent: View): Boolean =
        generateSequence(view) { it.parent as? View }.any { it === parent }
}
