package com.xx.blbl.ui.playback

import com.xx.blbl.R
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The title above the video and the line below it. */
internal class PlayerHeader(private val page: PlaybackFragment) {
    private var shownTitle: String? = null

    fun showTitle(title: String?) {
        if (page.isOpen) page.playerView?.setTitle(title)
        shownTitle = title
        describe()
    }

    /** What Alexa and the system show as playing. */
    fun describe() {
        val video = page.coordinator.video ?: return
        val cover = video.pic?.ifEmpty { null }?.let {
            ImageLoader.thumbnailRequest(it, true).toStringUrl()
        }
        page.remoteSession?.describe(shownTitle, video.owner?.name, cover)
    }

    fun showSubtitle(owner: String?, suffix: String?, views: Long = 0, published: Long = 0) {
        val parts = listOfNotNull(
            owner?.ifEmpty { null },
            if (views > 0) page.getString(R.string.view_, DisplayFormat.count(views)) else null,
            if (published > 0) page.getString(R.string.publish_at, dateOf(published)) else null,
            suffix
        )
        page.playerView?.setSubTitle(parts.joinToString(" · "))
    }

    private fun dateOf(seconds: Long): String {
        val date = Date(seconds * 1000)
        val year = SimpleDateFormat("yyyy", Locale.CHINA)
        val thisYear = year.format(date) == year.format(Date())
        val format = if (thisYear) "MM月dd日 HH:mm" else "yyyy年MM月dd日 HH:mm"
        return SimpleDateFormat(format, Locale.CHINA).format(date)
    }

    fun showDetails() {
        val video = page.coordinator.video
        if (!page.isOpen || video == null) return
        val watching = page.coordinator.watching.ifEmpty { null }
        showSubtitle(
            video.owner?.name,
            watching?.let { page.getString(R.string.watching_, it) },
            video.stat?.view ?: 0,
            if (video.pubdate != 0L) video.pubdate else video.pub_time
        )
    }

    fun update() {
        val video = page.coordinator.video
        if (!page.isOpen || video == null) return
        showTitle(video.title)
        showDetails()
        val entries = page.coordinator.episodeChoices()
        val current = page.coordinator.currentEpisodeIndex(entries)
        page.coordinator.shownEpisode = current
        val title = when (val entry = entries.getOrNull(current)) {
            is EpisodeModel -> entry.long_title?.ifEmpty { null } ?: entry.title

            is UgcEpisodeModel -> entry.title

            // The only part is often named after the uploaded file.
            is VideoPvModel -> entry.part.takeIf { entries.size > 1 }

            else -> null
        }
        if (!title.isNullOrEmpty() && title != video.title) showTitle("$title ｜ ${video.title}")
    }
}
