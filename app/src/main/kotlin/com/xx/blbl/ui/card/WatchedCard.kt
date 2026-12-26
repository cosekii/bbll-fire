package com.xx.blbl.ui.card

import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader

/** A video of the history, with when and how far it was watched. */
class WatchedCard(parent: ViewGroup) : Card<HistoryVideoModel>(parent, R.layout.cell_video) {
    private val title: TextView = itemView.findViewById(R.id.textView)
    private val watchedAt: TextView = itemView.findViewById(R.id.textView_owner)
    private val watched: TextView = itemView.findViewById(R.id.text_duration)
    private val progress: ProgressBar = itemView.findViewById(R.id.progressBar)

    init {
        for (unknown in listOf(
            R.id.image_avatar,
            R.id.icon_play_count,
            R.id.text_play_count,
            R.id.icon_danmaku,
            R.id.text_danmaku_count
        )) {
            itemView.findViewById<View>(unknown).isVisible = false
        }
        progress.isVisible = true
    }

    override fun bind(item: HistoryVideoModel) {
        title.text = item.title
        watchedAt.text = DisplayFormat.watchedAt(item.view_at, System.currentTimeMillis())
        // The server answers -1 for a video watched to the end.
        val finished = item.progress < 0
        progress.max = item.duration.toInt()
        progress.progress = if (finished) progress.max else item.progress.toInt()
        watched.text = when {
            item.history?.business == "live" -> item.badge
            finished -> itemView.context.getString(R.string.watched)
            else -> DisplayFormat.time(item.progress) + "/" + DisplayFormat.time(item.duration)
        }
        ImageLoader.loadThumbnail(item.cover.orEmpty(), itemView.findViewById(R.id.imageView))
    }
}
