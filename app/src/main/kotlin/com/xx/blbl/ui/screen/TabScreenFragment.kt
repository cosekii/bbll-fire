package com.xx.blbl.ui.screen

import android.view.View
import androidx.viewpager.widget.ViewPager
import com.xx.blbl.R
import com.xx.blbl.ui.navigation.TabPagerAdapter

/** A page of the top bar that is split into pages of its own. */
abstract class TabScreenFragment : BaseScreenFragment() {
    protected var pager: ViewPager? = null
        private set

    /** Fills the pager of the layout; see [TabPagerAdapter] for [kind] and [pages]. */
    protected fun showPages(view: View, kind: Int, pages: List<Any>): ViewPager {
        val adapter = TabPagerAdapter(childFragmentManager, kind)
        adapter.pages = ArrayList(pages)
        return view.findViewById<ViewPager>(R.id.viewPager).also {
            it.adapter = adapter
            pager = it
        }
    }

    override fun releaseScreenView() {
        pager?.adapter = null
        pager = null
        super.releaseScreenView()
    }
}
