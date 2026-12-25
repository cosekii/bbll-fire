package com.xx.blbl.ui.live

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.ui.navigation.TabPagerAdapter
import com.xx.blbl.ui.screen.ScreenResult
import com.xx.blbl.ui.screen.TabScreenFragment

/** Live rooms: the recommended ones, and a tab for every group of areas. */
class LiveFragment : TabScreenFragment() {
    override fun layoutResource() = R.layout.fragment_category

    override fun bindScreen(view: View) {
        showTabs(view, showPages(view, 2, emptyList()), "clickLiveTopTab")
        reloadContent()
    }

    override fun reloadContent() {
        setLoading(true)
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
        showContent()
        val recommended =
            LiveAreaCategoryParent().apply { name = getString(R.string.recommend) }
        (pager?.adapter as? TabPagerAdapter)?.run {
            pages = ArrayList<Any>(listOf(recommended) + areas.orEmpty())
            refreshPages()
        }
    }
}
