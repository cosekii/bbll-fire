@file:Suppress("DEPRECATION")

package com.xx.blbl.ui.catalog

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.screen.OfferedVideosFragment

/** The most watched videos of one category, or those that the editors picked. */
class RankingFragment : OfferedVideosFragment() {
    private val category get() = arguments?.getSerializable("model") as? CategoryModel

    /** The number of the newest week. */
    private var newest = 0

    override fun cacheKey() = "categoryCacheList${category?.id}"

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setHasMore(false)
    }

    override fun loadPage(page: Int) {
        val zone = category?.id ?: return
        setLoading(true)
        load(page, {
            when (zone) {
                WEEKLY -> loadWeek(page, it)
                PRECIOUS -> AppController.network().getPrecious(it)
                else -> AppController.network().getRanking(zone, it)
            }
        }) { answer: ListDataModel<VideoModel>? ->
            showItems(page, answer?.list, zone == WEEKLY && page < newest)
        }
    }

    /** Each page is a week, the newest first. */
    private fun loadWeek(
        page: Int,
        callback: NetResultCallback<BaseResponse<ListDataModel<VideoModel>>>
    ) {
        val network = AppController.network()
        if (page > 1) {
            network.getWeek(newest - page + 1, callback)
            return
        }
        network.getWeeks(
            answer(callback::onFailure) { weeks ->
                newest = weeks?.data?.list?.firstOrNull()?.number ?: 0
                if (newest > 0) {
                    network.getWeek(newest, callback)
                } else {
                    callback.onFailure(ApiFailure.fromResponse(weeks))
                }
            }
        )
    }

    override fun onMessageEvent(event: String) {
        super.onMessageEvent(event)
        if (event == "clickTab1" && !isHidden) refreshFromTop()
    }
}
