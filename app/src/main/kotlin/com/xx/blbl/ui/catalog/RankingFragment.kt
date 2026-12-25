@file:Suppress("DEPRECATION")

package com.xx.blbl.ui.catalog

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.ui.card.VideosAdapter
import com.xx.blbl.ui.screen.PagedListFragment

/** The most watched videos of one category. */
class RankingFragment : PagedListFragment<VideoModel>() {
    private val category get() = arguments?.getSerializable("model") as? CategoryModel

    override fun cacheKey() = "categoryCacheList${category?.id}"

    override fun createAdapter() = VideosAdapter()

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setHasMore(false)
    }

    override fun loadPage(page: Int) {
        val zone = category?.id ?: return
        setLoading(true)
        load(page, {
            AppController.network().getRanking(zone, it)
        }) { answer: ListDataModel<VideoModel>? ->
            showItems(page, answer?.list, false)
        }
    }

    override fun onMessageEvent(event: String) {
        if (event == "clickTab1" && !isHidden) refreshFromTop()
    }
}
