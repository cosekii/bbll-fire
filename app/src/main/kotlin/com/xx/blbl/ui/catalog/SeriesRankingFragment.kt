@file:Suppress("DEPRECATION")

package com.xx.blbl.ui.catalog

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.model.lane.LaneItemModel
import com.xx.blbl.network.response.GetAllSeriesWrapper
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.SeriesCard
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment

/** The most watched films or series of one kind. */
class SeriesRankingFragment : PagedListFragment<LaneItemModel>() {
    private val type get() = (arguments?.getSerializable("model") as? CategoryModel)?.id

    override fun cacheKey() = "seriesRankingCacheList$type"

    override fun spanCount() = 6

    override fun createAdapter() = CardAdapter<LaneItemModel>(
        ::SeriesCard,
        { context, series, _ ->
            ScreenNavigator.openSeries(context, series.season_id, null, series.title)
        }
    )

    override fun itemKey(item: LaneItemModel) = item.season_id

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setHasMore(false)
    }

    override fun loadPage(page: Int) {
        val type = type ?: return
        setLoading(true)
        load(page, {
            AppController.network().getSeriesRanking(type, it)
        }) { answer: GetAllSeriesWrapper? ->
            showItems(page, answer?.list, false)
        }
    }

    override fun onMessageEvent(event: String) {
        if (event == "clickTab1" && !isHidden) refreshFromTop()
    }
}
