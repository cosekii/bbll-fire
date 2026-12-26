package com.xx.blbl.ui.view

import android.content.Context
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ancestors
import androidx.core.view.children
import androidx.viewpager.widget.ViewPager

/**
 * Left and right stop at the edge of a page. ViewPager would turn the page there, and the focus
 * would stay behind on the old one and fall to the search button.
 */
class StayingViewPager(context: Context, attributes: AttributeSet?) :
    ViewPager(context, attributes) {
    private var handlingKey = false

    override fun executeKeyEvent(event: KeyEvent): Boolean {
        handlingKey = true
        try {
            return super.executeKeyEvent(event)
        } finally {
            handlingKey = false
        }
    }

    /** UP stops at the tabs of the page: a button of the top bar may count as nearer than them. */
    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        val page = parent as? ViewGroup
        if (direction != FOCUS_UP || next == null || page == null || page in next.ancestors) {
            return next
        }
        return page.children.firstOrNull { it is PageTabLayout } ?: next
    }

    override fun setCurrentItem(item: Int, smoothScroll: Boolean) {
        if (!handlingKey) super.setCurrentItem(item, smoothScroll)
    }
}
