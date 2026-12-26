package com.xx.blbl.ui.card

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader

/** A video with its owner and counts. */
class VideoCard(parent: ViewGroup) : Card<VideoModel>(parent, R.layout.cell_video) {
    private val title: TextView = itemView.findViewById(R.id.textView)
    private val avatar: View = itemView.findViewById(R.id.image_avatar)
    private val owner: TextView = itemView.findViewById(R.id.textView_owner)
    private val views: TextView = itemView.findViewById(R.id.text_play_count)
    private val danmaku: TextView = itemView.findViewById(R.id.text_danmaku_count)
    private val duration: TextView = itemView.findViewById(R.id.text_duration)

    override fun bind(item: VideoModel) {
        bindText(item)
        ImageLoader.loadThumbnail(
            item.shownCover().orEmpty(),
            itemView.findViewById(R.id.imageView)
        )
    }

    fun bindText(video: VideoModel) {
        title.text = video.bangumi.let { if (it == null) video.title else it.long_title }
        avatar.isVisible = video.owner != null
        owner.text = video.owner.let {
            if (it == null) {
                DisplayFormat.ago(video.pubdate)
            } else {
                DisplayFormat.byline(it.name, video.pubdate)
            }
        }
        views.text = video.stat?.let { DisplayFormat.count(it.view) } ?: "—"
        danmaku.text = video.stat?.let { DisplayFormat.count(it.danmaku) } ?: "—"
        duration.text = DisplayFormat.time(video.duration)
    }
}

/** An episode has a cover of its own. */
internal fun VideoModel.shownCover() = bangumi.let { if (it == null) pic else it.cover }

/** Five to a screen. */
internal fun laneVideoCard(parent: ViewGroup) = VideoCard(parent).apply {
    itemView.findViewById<View>(R.id.click_view)
        .updateLayoutParams { width = AppController.state().displayWidth / 5 }
}
