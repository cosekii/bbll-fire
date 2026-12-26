package com.xx.blbl.ui.view

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import com.google.android.material.tabs.TabLayout

/** Tabs that focus enters at the page on screen, and not at the tab nearest to the last focus. */
class PageTabLayout(context: Context, attributes: AttributeSet?) : TabLayout(context, attributes) {
    init {
        // Without tabs the row itself would take the focus, and it does not show that.
        isFocusable = false
    }

    private fun selectedTab(): View? = getTabAt(selectedTabPosition)?.view

    /** For a page that just appeared under the viewer, whose last focus is gone. */
    fun focusWhenShown() {
        post { if (isShown) requestFocus() }
    }

    /** From outside, the whole row is one target, however far away the selected tab is. */
    override fun addFocusables(views: ArrayList<View>, direction: Int, focusableMode: Int) {
        if (hasFocus() || selectedTab() == null) {
            super.addFocusables(views, direction, focusableMode)
        } else {
            views.add(this)
        }
    }

    override fun onRequestFocusInDescendants(direction: Int, previous: Rect?) =
        selectedTab()?.requestFocus(direction) == true ||
            super.onRequestFocusInDescendants(direction, previous)

    /** Left and right stay in the row; past its end, the nearest view may be a card below. */
    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        if (next == null || (direction != FOCUS_LEFT && direction != FOCUS_RIGHT)) return next
        val row = Rect().also(::getGlobalVisibleRect)
        val target = Rect().also(next::getGlobalVisibleRect)
        return next.takeIf { target.top < row.bottom }
    }
}
