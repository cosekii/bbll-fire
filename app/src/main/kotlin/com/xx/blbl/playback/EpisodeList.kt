package com.xx.blbl.playback

import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel

/** Everything that can play next to the current video: its parts, its collection or its series. */
internal class EpisodeList(
    private val kind: MediaKind,
    val parts: List<VideoPvModel>,
    private val collection: UgcSeriesModel?,
    private val series: List<EpisodeModel>
) {
    val collectionEpisodes: List<UgcEpisodeModel>
        get() = collection?.sections.orEmpty().flatMap { it.episodes.orEmpty() }

    /** What the picker shows first. */
    val choices: List<Any>
        get() = when (kind) {
            MediaKind.SERIES -> series
            MediaKind.LIVE -> emptyList()
            MediaKind.VIDEO -> if (parts.size > 1) parts else collectionEpisodes.ifEmpty { parts }
        }

    /** Everything the picker offers, by title: the parts of this video, then each section. */
    fun groups(partsTitle: String): LinkedHashMap<String, List<*>> {
        val groups = LinkedHashMap<String, List<*>>()
        val first = choices.ifEmpty { return groups }
        if (first[0] !is UgcEpisodeModel) groups[partsTitle] = first
        val sections = collection?.sections.orEmpty()
        if (kind != MediaKind.VIDEO) return groups
        for (section in sections) {
            val episodes = section.episodes.orEmpty().ifEmpty { continue }
            val named = sections.size > 1 && !section.title.isNullOrEmpty()
            var title = (if (named) section.title else collection?.title).orEmpty()
            while (title in groups) title += " "
            groups[title] = episodes
        }
        return groups
    }

    /** The entry [offset] places from the playing one, or null at the end. */
    fun adjacent(video: VideoModel?, offset: Int): Any? = when (kind) {
        MediaKind.SERIES -> adjacent(series, video, offset)

        MediaKind.LIVE -> null

        MediaKind.VIDEO ->
            adjacent(parts, video, offset) ?: adjacent(collectionEpisodes, video, offset)
    }

    private fun adjacent(entries: List<Any>, video: VideoModel?, offset: Int): Any? {
        val current = indexOf(video, entries)
        return if (current < 0) null else entries.getOrNull(current + offset)
    }

    companion object {
        fun indexOf(video: VideoModel?, entries: List<*>): Int {
            if (video == null) return -1
            return entries.indexOfFirst { entry ->
                when (entry) {
                    is VideoPvModel -> entry.cid == video.cid

                    is EpisodeModel -> entry.cid == video.cid

                    // A collection entry represents a whole video, including all of its parts.
                    is UgcEpisodeModel ->
                        (video.aid > 0 && entry.aid == video.aid) ||
                            (!video.bvid.isNullOrEmpty() && entry.bvid == video.bvid)

                    else -> false
                }
            }
        }
    }
}
