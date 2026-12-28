package com.xx.blbl.ui.user

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.ui.card.VideosAdapter
import com.xx.blbl.ui.screen.PagedListFragment

private const val VIDEOS = 30

/** The videos of a user that match some words. */
class UserSearchFragment : PagedListFragment<VideoModel>() {
    private fun argument(name: String) = arguments?.getString(name).orEmpty()

    override fun hasToolbar() = true

    override fun createAdapter() = VideosAdapter()

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle("${argument("name")}：${argument("keyword")}")
    }

    override fun loadPage(page: Int) {
        if (page == 1) setLoading(true)
        load(page, {
            AppController.network()
                .searchUserVideos(argument("userId"), argument("keyword"), page, VIDEOS, it)
        }) { answer: CollectionVideosResponse? ->
            // Bilibili does not tell their danmaku here.
            answer?.archives?.forEach { it.stat?.danmaku = -1 }
            showItems(page, answer?.archives, (answer?.page?.total ?: 0) > page * VIDEOS)
            if (page == 1) focusFirst()
        }
    }
}
