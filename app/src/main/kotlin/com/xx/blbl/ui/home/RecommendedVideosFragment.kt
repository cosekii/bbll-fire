package com.xx.blbl.ui.home

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.RecommendListDataModel
import com.xx.blbl.ui.card.VideosAdapter
import com.xx.blbl.ui.screen.PagedListFragment

private const val PAGE = 24

/** What the server picks for the account. */
class RecommendedVideosFragment : PagedListFragment<VideoModel>() {
    override fun cacheKey() = "recommendCacheList"

    override fun createAdapter() = VideosAdapter()

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setHasMore(applicationState().signedIn)
    }

    override fun loadPage(page: Int) = load(page, {
        AppController.network().getRecommendVideos(page, PAGE, it)
    }) { answer: RecommendListDataModel<VideoModel>? ->
        val all = answer?.item.orEmpty()
        // Among them are advertisements, which are no videos.
        val videos = all.filter { !it.title.isNullOrEmpty() && !it.bvid.isNullOrEmpty() }
        showItems(page, videos, all.size >= PAGE)
    }

    override fun onMessageEvent(event: String) {
        if (isHidden) return
        when (event) {
            "updateUserInfo" -> {
                setHasMore(applicationState().signedIn)
                if (listAdapter?.items.isNullOrEmpty()) refresh()
            }

            "signIn", "clickTab0", "clickTopTab0", "keyMenuPress" -> {
                setHasMore(applicationState().signedIn)
                refreshFromTop()
            }
        }
    }
}
