package com.xx.blbl.ui.home

import com.xx.blbl.AppController
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.ui.card.VideosAdapter
import com.xx.blbl.ui.screen.PagedListFragment

private const val PAGE = 24

/** What everybody watches. */
class PopularVideosFragment : PagedListFragment<VideoModel>() {
    override fun cacheKey() = "hotCacheList"

    override fun createAdapter() = VideosAdapter()

    override fun loadPage(page: Int) = load(page, {
        AppController.network().getHotVideos(page, PAGE, it)
    }, ::tell) { answer: ListDataModel<VideoModel>? ->
        val videos = answer?.list.orEmpty()
        showItems(page, videos, videos.size >= PAGE)
    }

    private fun tell(error: Throwable?) {
        if (showsStatus()) return // It says why.
        UiSupport.toast(requireContext(), RequestMessages.error(requireContext(), error))
    }

    override fun onMessageEvent(event: String) {
        if (event in setOf("clickTab0", "clickTopTab1", "keyMenuPress") && !isHidden) {
            refreshFromTop()
        }
    }
}
