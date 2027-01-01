package com.xx.blbl.ui.catalog

import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.fillIds
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.ClipCard
import com.xx.blbl.ui.card.Lane
import com.xx.blbl.ui.card.laneVideoCard
import com.xx.blbl.ui.navigation.ScreenNavigator

private const val HEADER = 0
private const val PARTS = 1
private const val COLLECTION = 2
private const val RELATED = 3

/** The details of a [video]; those of [after] play after it. */
class VideoDetailAdapter(
    private val video: VideoModel,
    private val after: List<VideoModel>?,
    private val headerFocused: () -> Unit
) : RecyclerView.Adapter<Card<*>>() {
    private class Row(val type: Int, val item: Any)

    private var rows = emptyList<Row>()

    fun show(detail: VideoDetailModel) {
        notifyItemRangeRemoved(0, rows.size)
        val view = detail.view
        val parts = view?.pages.orEmpty()
        val collection = view?.ugc_season
        rows = buildList {
            if (view != null) add(Row(HEADER, detail))
            if (parts.size > 1) add(Row(PARTS, parts))
            if (!collection?.sections.isNullOrEmpty()) add(Row(COLLECTION, collection))
            if (!detail.related.isNullOrEmpty()) add(Row(RELATED, detail.related.orEmpty()))
        }
        notifyItemRangeInserted(0, rows.size)
    }

    /** The player moved on to another part. In place, so that the focus stays. */
    fun showProgress() = notifyItemRangeChanged(0, minOf(2, rows.size), "progress")

    override fun getItemCount() = rows.size

    override fun getItemViewType(position: Int) = rows[position].type

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = when (viewType) {
        HEADER -> VideoHeader(parent, video, { play(it.context) }, headerFocused)
        PARTS -> PartsLane(parent, video) { play(it.context) }
        COLLECTION -> CollectionLane(parent, video)
        else -> RelatedLane(parent)
    }

    /** A scrolled-off header can be dropped without onViewRecycled; drop its reactions on detach. */
    override fun onViewDetachedFromWindow(holder: Card<*>) {
        if (holder is VideoHeader) holder.dismissReactions()
        super.onViewDetachedFromWindow(holder)
    }

    private fun play(context: android.content.Context) = if (after == null) {
        ScreenNavigator.openVideo(context, video, false)
    } else {
        ScreenNavigator.openPlaylist(context, video, after, false)
    }

    @Suppress("UNCHECKED_CAST")
    override fun onBindViewHolder(holder: Card<*>, position: Int) =
        (holder as Card<Any>).bind(rows[position].item)
}

private class PartsLane(parent: ViewGroup, video: VideoModel, play: (View) -> Unit) :
    Lane<List<VideoPvModel>>(parent) {
    private val cards = CardAdapter({ PartCard(it, video) }) { _, part, _ ->
        if (part.cid != video.cid) {
            video.cid = part.cid
            video.progress = 0
        }
        play(itemView)
    }

    init {
        show(cards)
        title.setText(R.string.choose_episode)
    }

    override fun bind(item: List<VideoPvModel>) {
        cards.showItems(item)
        // Another part may be the current one.
        cards.notifyItemRangeChanged(0, item.size, "current")
    }
}

private class PartCard(parent: ViewGroup, private val video: VideoModel) :
    ClipCard<VideoPvModel>(parent) {
    init {
        showOnlyTitle()
    }

    override fun bind(item: VideoPvModel) {
        show(item.first_frame.orEmpty().ifEmpty { video.pic }, item.part)
        itemView.findViewById<View>(R.id.icon_play).isVisible = item.cid == video.cid
    }
}

/** The videos of the collection that the video is in. */
private class CollectionLane(parent: ViewGroup, video: VideoModel) : Lane<UgcSeriesModel>(parent) {
    private val cards = CardAdapter(::laneVideoCard) { context, chosen, _ ->
        if (chosen.bvid == video.bvid) {
            UiSupport.toast(context, context.getString(R.string.series_already_open))
        } else {
            ScreenNavigator.openVideo(context, chosen, true)
        }
    }

    init {
        show(cards)
        letReverse(cards)
    }

    override fun bind(item: UgcSeriesModel) {
        title.text = item.title
        val videos = item.sections?.firstOrNull()?.episodes.orEmpty().mapNotNull { episode ->
            episode.arc?.apply {
                cid = episode.cid
                if (aid == 0L) aid = id
                fillIds()
            }
        }
        cards.showInOrder(videos)
    }
}

private class RelatedLane(parent: ViewGroup) : Lane<List<VideoModel>>(parent) {
    private val cards = CardAdapter(::laneVideoCard) { context, video, _ ->
        ScreenNavigator.openVideo(context, video, true)
    }

    init {
        show(cards)
        title.setText(R.string.related_video)
    }

    override fun bind(item: List<VideoModel>) = cards.showItems(item)
}
