package com.xx.blbl.ui.live

import android.view.View
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.ui.navigation.TabPagerAdapter
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.screen.ScreenResult
import com.xx.blbl.ui.screen.TabScreenFragment

/** Live rooms: the recommended ones, and a tab for every group of areas. */
class LiveFragment : TabScreenFragment() {
    override fun layoutResource() = R.layout.fragment_category

    override fun bindScreen(view: View) {
        // The rooms do not wait for the areas.
        showTabs(view, showPages(view, 2, listOf(recommended())), "clickLiveTopTab")
        reloadContent()
    }

    override fun reloadContent() {
        // The recommended rooms show their own progress.
        setLoading(showsStatus())
        AppController.network().getLiveArea(
            ScreenResult.bind(
                this,
                { answer: BaseResponse<List<LiveAreaCategoryParent>> -> show(answer.data) },
                { error ->
                    setLoading(false)
                    showError(RequestMessages.error(requireContext(), error))
                }
            )
        )
    }

    private fun show(areas: List<LiveAreaCategoryParent>?) {
        setLoading(false)
        if (showsStatus()) ScreenEvents.post("clickLiveTopTab0")
        showContent()
        val tabs: TabLayout = requireView().findViewById(R.id.tabLayout)
        val focused = tabs.hasFocus()
        (pager?.adapter as? TabPagerAdapter)?.run {
            pages = ArrayList<Any>(listOf(recommended()) + areas.orEmpty())
            refreshPages()
        }
        // The tabs are new ones now.
        if (focused) tabs.getTabAt(tabs.selectedTabPosition)?.view?.requestFocus()
    }

    private fun recommended() =
        LiveAreaCategoryParent().apply { name = getString(R.string.recommend) }
}
