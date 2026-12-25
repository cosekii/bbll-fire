package com.xx.blbl.playback

import com.xx.blbl.model.player.DashMediaModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.player.deprioritized
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality

/** The addresses Bilibili offers for one part of a video. */
internal class OfferedStreams(info: PlayInfoModel) {
    class Video(val url: String, val codec: VideoCodecEnum?, val codecs: String?)

    private val audioQualities: List<DashMediaModel> = info.dash?.run {
        listOfNotNull(audio, dolby?.audio).flatten() + listOfNotNull(flac?.audio)
    }.orEmpty().filterNotNull()

    /** The tracks of the quality Bilibili chose or, when none is marked so, all of them. */
    private val videoTracks: List<DashMediaModel> = info.dash?.video.orEmpty().filterNotNull()
        .let { all -> all.filter { it.id == info.quality }.ifEmpty { all } }

    private val segments = info.durl.orEmpty()

    val videos: List<Video> = videoTracks.mapNotNull { track ->
        val url = track.playableURLs().firstOrNull { !it.isNullOrEmpty() }
        url?.let { Video(it, codecOf(track), track.codecs) }
    }

    val videoCodecs: List<VideoCodecEnum> = videos.mapNotNull { it.codec }.distinct()

    /** The first of the [wanted] codecs that this video has or, without any, what it has. */
    fun chooseVideo(vararg wanted: VideoCodecEnum): Video? {
        // The chosen quality stays "Dolby" on videos without it; the tracks tell what is there.
        val dolby = videoTracks.firstOrNull()?.id == VideoQuality.Dolby.code
        val order = if (dolby) DOLBY_VIDEO + wanted else wanted.toList()
        return order.firstNotNullOfOrNull(::video) ?: videos.firstOrNull()
    }

    private fun video(wanted: VideoCodecEnum) = videos.firstOrNull {
        // Bilibili now labels ordinary HEVC tracks hvc1 instead of hev1.
        it.codec == wanted ||
            (wanted == VideoCodecEnum.HEVC && it.codec == VideoCodecEnum.HVC1)
    }

    /** The [chosen] track or, when this video lacks it, the best it has. */
    fun chooseAudio(chosen: AudioQuality, normalSpeed: Boolean): Pair<AudioQuality, String>? {
        val order = listOf(chosen) + BEST_AUDIO
        // Dolby goes to the TV undecoded, so the player cannot change its speed.
        return order.sortedBy { !normalSpeed && it == AudioQuality.DolbyAtoms }
            .firstNotNullOfOrNull { quality -> audioUrl(quality)?.let { quality to it } }
    }

    private fun audioUrl(quality: AudioQuality) = audioQualities
        .firstOrNull { it.id == quality.code && it.playableURLs().isNotEmpty() }
        ?.playableURLs()?.first()

    /** All CDN addresses the server returned for the same file, without the P2P nodes. */
    fun mirrors(url: String): List<String> {
        val tracks = (videoTracks + audioQualities).map { it.playableURLs() }.filter { url in it }
        val files =
            segments.filter { it.url == url }.map {
                listOf(url) + it.backup_url.orEmpty().filterNotNull()
            }
        return (tracks + files).flatten()
            .filter { it.isNotEmpty() && !deprioritized(it) }
            .ifEmpty { listOf(url) }
    }

    private companion object {
        val DOLBY_VIDEO = listOf(VideoCodecEnum.HEVCDolbyVision, VideoCodecEnum.HVC1)

        /** Best first: the track numbers are not ranked. */
        val BEST_AUDIO = listOf(
            AudioQuality.DolbyAtoms,
            AudioQuality.Lossless,
            AudioQuality.Q192K,
            AudioQuality.Q132K,
            AudioQuality.Q64K
        )

        fun codecOf(track: DashMediaModel) =
            VideoCodecEnum.entries.firstOrNull { track.codecs.orEmpty().startsWith(it.value) }
    }
}
