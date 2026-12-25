package com.xx.blbl.ui.screen

import android.view.View
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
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

    /** Names the pages of [pager]. Choosing the open tab again posts [event] with its number. */
    protected fun showTabs(view: View, pager: ViewPager, event: String) {
        val tabs: TabLayout = view.findViewById(R.id.tabLayout)
        tabs.setupWithViewPager(pager)
        tabs.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) = Unit

                override fun onTabUnselected(tab: TabLayout.Tab) = Unit

                override fun onTabReselected(tab: TabLayout.Tab) =
                    ScreenEvents.post(event + tab.position)
            }
        )
    }

    override fun releaseScreenView() {
        pager?.adapter = null
        pager = null
        super.releaseScreenView()
    }
}
