package com.xx.blbl.recovery

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.series.SeriesModel
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.ui.adapter.CatalogAdapter
import com.xx.blbl.ui.adapter.DynamicFeedAdapter
import com.xx.blbl.ui.adapter.ItemClickCallback
import com.xx.blbl.ui.adapter.PlayerOptionAdapter
import com.xx.blbl.ui.adapter.VideoGridAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator

/** Where a click leads. The recovered adapters choose the route by its number. */
class ItemRouterL(private val target: Any, private val variant: Int) : ItemClickCallback {
    override fun onClick(view: View?, position: Int) {
        when (variant) {
            24 -> openSeries(view, target as CatalogAdapter, position)
            25 -> openVideo(view, target as VideoGridAdapter, position)
            27 -> select(view, target as DynamicFeedAdapter, position)
            28 -> openHistory(view, target as VideoGridAdapter, position)
            29 -> (target as PlayerOptionAdapter).f10348b?.onClick(view, position)
            else -> error("Not an application item route: $variant")
        }
    }

    private fun openSeries(view: View?, adapter: CatalogAdapter, position: Int) {
        val series = adapter.itemAt(position) as SeriesModel? ?: return
        ScreenNavigator.openSeries(view?.context, series.season_id, null, series.title)
    }

    private fun openVideo(view: View?, adapter: VideoGridAdapter, position: Int) {
        val video = adapter.itemAt(position) as VideoModel? ?: return
        val rest = adapter.playAfter<VideoModel>(position)
        if (rest.isEmpty()) {
            ScreenNavigator.openVideo(view?.context, video, true)
        } else {
            ScreenNavigator.openPlaylist(view?.context, video, rest, true)
        }
    }

    private fun openHistory(view: View?, adapter: VideoGridAdapter, position: Int) {
        val video = adapter.itemAt(position) as HistoryVideoModel? ?: return
        val rest = adapter.playAfter<HistoryVideoModel>(position)
        if (rest.isEmpty()) {
            ScreenNavigator.openHistoryVideo(view?.context, video)
        } else {
            ScreenNavigator.openHistoryPlaylist(view?.context, video, rest)
        }
    }

    /** The cards after [position], when the settings say to play them too. */
    private inline fun <reified T> VideoGridAdapter.playAfter(position: Int): ArrayList<T> {
        val mode = AppController.state().continuationMode
        val wanted = mode == ContinuationPlayEnum.CurrentList.order
        val rest = if (wanted) items.drop(position + 1) else emptyList()
        return rest.filterIsInstanceTo(ArrayList())
    }

    private fun select(view: View?, adapter: DynamicFeedAdapter, position: Int) {
        val previous = adapter.f10343c
        adapter.f10343c = position
        adapter.notifyItemChanged(previous)
        adapter.notifyItemChanged(position)
        adapter.d?.onClick(view, position)
    }
}
