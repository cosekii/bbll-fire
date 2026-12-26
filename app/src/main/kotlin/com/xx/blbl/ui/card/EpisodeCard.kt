package com.xx.blbl.ui.card

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.platform.ImageLoader

/** A still with a title, five to a screen. */
abstract class ClipCard<T>(parent: ViewGroup) : Card<T>(parent, R.layout.cell_episode) {
    protected val number: TextView = itemView.findViewById(R.id.text_position)
    protected val badge: TextView = itemView.findViewById(R.id.text_badge)

    init {
        itemView.findViewById<View>(R.id.click_view)
            .updateLayoutParams { width = AppController.state().displayWidth / 5 }
    }

    /** A clip without an episode number. */
    protected fun showOnlyTitle() {
        number.isVisible = false
        badge.isVisible = false
        itemView.findViewById<View>(R.id.view_cover).isVisible = false
    }

    protected fun show(cover: String?, title: String?) {
        ImageLoader.loadThumbnail(cover.orEmpty(), itemView.findViewById(R.id.imageView))
        itemView.findViewById<TextView>(R.id.text_title).showText(title)
    }
}

class EpisodeCard(parent: ViewGroup) : ClipCard<EpisodeModel>(parent) {
    override fun bind(item: EpisodeModel) {
        show(item.cover, item.long_title)
        number.text = item.title
        badge.showBadge(item.badge, item.badge_info)
    }
}

/** A trailer or another video that belongs to a series. */
class ExtraCard(parent: ViewGroup) : ClipCard<VideoModel>(parent) {
    init {
        showOnlyTitle()
    }

    override fun bind(item: VideoModel) = show(item.cover, item.title)
}
