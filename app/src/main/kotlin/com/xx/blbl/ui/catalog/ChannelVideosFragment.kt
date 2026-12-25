package com.xx.blbl.ui.catalog

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.OwnerModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.channel.ChannelVideoModel
import com.xx.blbl.network.response.GetVideoByChannelWrapper
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.VideoIdConverter
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment

private const val PAGE = 30

/** The videos under a tag. */
class ChannelVideosFragment : PagedListFragment<ChannelVideoModel>() {
    /** Where the next page starts, in the words of the server. */
    private var offset = ""

    override fun hasToolbar() = true

    override fun createAdapter() = CardAdapter(::ChannelVideoCard) { context, video, _ ->
        open(context, video)
    }

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle(arguments?.getString("title"))
    }

    override fun loadPage(page: Int) {
        if (page == 1) offset = ""
        setLoading(true)
        load(page, {
            val tag = requireArguments().getLong("tagId")
            AppController.network().getVideosByNewChannel(tag, offset, PAGE, it)
        }, { if (page == 1) showNetworkError() }) { answer: GetVideoByChannelWrapper? ->
            if (answer == null) return@load
            offset = answer.offset ?: offset
            showItems(page, answer.list, answer.has_more)
        }
    }

    private fun open(context: Context, item: ChannelVideoModel) {
        val video = VideoModel().apply {
            bvid = item.bvid
            aid = VideoIdConverter.toAid(item.bvid.orEmpty()) ?: 0
            pic = item.cover
            title = item.name
            owner = OwnerModel().apply {
                mid = item.author_id
                name = item.author_name
            }
        }
        ScreenNavigator.openVideo(context, video, true)
    }
}

private class ChannelVideoCard(parent: ViewGroup) :
    Card<ChannelVideoModel>(parent, R.layout.cell_video) {
    private val title: TextView = itemView.findViewById(R.id.textView)
    private val author: TextView = itemView.findViewById(R.id.textView_owner)
    private val views: TextView = itemView.findViewById(R.id.text_play_count)
    private val danmaku: TextView = itemView.findViewById(R.id.text_danmaku_count)
    private val duration: TextView = itemView.findViewById(R.id.text_duration)

    override fun bind(item: ChannelVideoModel) {
        title.text = item.name
        author.text = item.author_name
        views.text = item.view_count
        danmaku.text = DisplayFormat.f(item.danmaku)
        duration.text = item.duration
        ImageLoader.loadThumbnail(item.cover.orEmpty(), itemView.findViewById(R.id.imageView))
    }
}
