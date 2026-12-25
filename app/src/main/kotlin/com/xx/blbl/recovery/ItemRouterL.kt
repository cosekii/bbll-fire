package com.xx.blbl.recovery

import android.view.View
import com.xx.blbl.model.series.SeriesModel
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.ui.adapter.CatalogAdapter
import com.xx.blbl.ui.adapter.DynamicFeedAdapter
import com.xx.blbl.ui.adapter.ItemClickCallback
import com.xx.blbl.ui.adapter.PlayerOptionAdapter
import com.xx.blbl.ui.adapter.VideoGridAdapter
import com.xx.blbl.ui.card.openVideo
import com.xx.blbl.ui.card.openWatched
import com.xx.blbl.ui.navigation.ScreenNavigator

/** Where a click leads. The recovered adapters choose the route by its number. */
class ItemRouterL(private val target: Any, private val variant: Int) : ItemClickCallback {
    override fun onClick(view: View?, position: Int) {
        when (variant) {
            24 -> openSeries(view, target as CatalogAdapter, position)

            25 -> (target as VideoGridAdapter).open<VideoModel>(position) { video, after ->
                openVideo(view?.context, video, after)
            }

            27 -> select(view, target as DynamicFeedAdapter, position)

            28 -> (target as VideoGridAdapter).open<HistoryVideoModel>(position) { video, after ->
                openWatched(view?.context, video, after)
            }

            29 -> (target as PlayerOptionAdapter).f10348b?.onClick(view, position)

            else -> error("Not an application item route: $variant")
        }
    }

    private fun openSeries(view: View?, adapter: CatalogAdapter, position: Int) {
        val series = adapter.itemAt(position) as SeriesModel? ?: return
        ScreenNavigator.openSeries(view?.context, series.season_id, null, series.title)
    }

    private inline fun <reified T> VideoGridAdapter.open(
        position: Int,
        open: (T, List<T>) -> Unit
    ) {
        val video = itemAt(position) as T? ?: return
        open(video, items.drop(position + 1).filterIsInstance<T>())
    }

    private fun select(view: View?, adapter: DynamicFeedAdapter, position: Int) {
        val previous = adapter.f10343c
        adapter.f10343c = position
        adapter.notifyItemChanged(previous)
        adapter.notifyItemChanged(position)
        adapter.d?.onClick(view, position)
    }
}
