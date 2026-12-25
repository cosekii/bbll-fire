package com.xx.blbl.ui.view

import android.content.Context
import android.util.AttributeSet
import android.view.KeyEvent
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

    override fun setCurrentItem(item: Int, smoothScroll: Boolean) {
        if (!handlingKey) super.setCurrentItem(item, smoothScroll)
    }
}
