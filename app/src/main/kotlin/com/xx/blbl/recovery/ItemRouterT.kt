package com.xx.blbl.recovery

import android.view.View
import com.xx.blbl.model.lane.LaneItemModel
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.channel.ChannelVideoModel
import com.xx.blbl.platform.VideoIdConverter
import com.xx.blbl.ui.adapter.CatalogAdapter
import com.xx.blbl.ui.adapter.ItemClickCallback
import com.xx.blbl.ui.adapter.ItemFocusCallback
import com.xx.blbl.ui.adapter.LaneItemAdapter
import com.xx.blbl.ui.adapter.RelatedVideosAdapter
import com.xx.blbl.ui.adapter.VideoGridAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator

/** Where a click or the focus leads. The recovered adapters choose the route by its number. */
class ItemRouterT(@JvmField val f4630b: Any, private val variant: Int) :
    ItemClickCallback,
    ItemFocusCallback {
    override fun onClick(view: View?, position: Int) {
        when (variant) {
            26 -> {
                val series = (f4630b as LaneItemAdapter).f10345b[position] as LaneItemModel
                ScreenNavigator.openSeries(view?.context, series.season_id, null, series.title)
            }

            27 -> (f4630b as RelatedVideosAdapter).f10351b?.onClick(view, position)

            29 -> {
                val item = (f4630b as CatalogAdapter).itemAt(position) as ChannelVideoModel?
                if (item != null) ScreenNavigator.openVideo(view?.context, videoOf(item), true)
            }

            else -> error("Not an application click route: $variant")
        }
    }

    private fun videoOf(item: ChannelVideoModel) = VideoModel().apply {
        bvid = item.bvid
        aid = VideoIdConverter.toAid(item.bvid.orEmpty()) ?: 0
        pic = item.cover
        title = item.name
        owner = OwnerModel().apply {
            mid = item.author_id
            name = item.author_name
        }
    }

    override fun onFocusChange(view: View?, position: Int, focused: Boolean) {
        when (variant) {
            21 -> (f4630b as CatalogAdapter).lastFocusedItem = view
            22, 25 -> (f4630b as VideoGridAdapter).rememberFocusedItem(view, position)
            else -> error("Not an application focus route: $variant")
        }
    }
}
