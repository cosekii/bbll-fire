package com.xx.blbl.playback

import android.content.Context
import com.xx.blbl.AppController
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.live.LiveDUrlModel
import com.xx.blbl.model.live.LiveQualityModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.player.VideoSegmentModel
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import com.xx.blbl.model.subtitle.SubtitleModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.network.NetworkManager
import com.xx.blbl.network.PlaybackLog
import com.xx.blbl.network.chat.WebSocketEcho
import com.xx.blbl.network.response.SubtitleResponse
import com.xx.blbl.state.AppState
import com.xx.blbl.ui.playback.CastPlayback
import com.xx.blbl.ui.playback.PlaybackFragment
import java.lang.ref.WeakReference

/** In the order of the numbers that [PlaybackCoordinator.f12278V] has for PlaybackFragment. */
internal enum class MediaKind { VIDEO, SERIES, LIVE }

/** A position this close to the end counts as finished. */
internal const val NEARLY_FINISHED_MS = 10_000

/**
 * What the player page plays, and what comes next.
 *
 * PlaybackFragment, which is still Java, reads the fields. Their old names go when it moves.
 */
class PlaybackCoordinator(page: PlaybackFragment) {
    @JvmField val fragmentReference = WeakReference(page)

    @JvmField val settings: AppState = AppController.state()

    @JvmField var context: Context? = null

    /** The number of [kind]. */
    @JvmField var f12278V = 0

    // What plays.

    @JvmField var video: VideoModel? = null

    /** The parts of [video]. */
    @JvmField var f12287c: List<VideoPvModel>? = null

    /** The collection that [video] belongs to. */
    @JvmField var d: UgcSeriesModel? = null

    /** The episodes of a series, and its type. */
    @JvmField var e: List<EpisodeModel>? = null

    @JvmField var f12279W = 0

    /** The part or episode to start with. */
    @JvmField var f12290e0 = 0

    /** Only PlaybackFragment uses these two: the episode whose title it shows, and a list row. */
    @JvmField var f12280X = 0

    @JvmField var f12316z = 0

    /** Related videos, and the list this video was opened from. */
    @JvmField var f12272P: List<VideoModel>? = null

    @JvmField var f12273Q: List<VideoModel>? = null

    /** Whether the next video may start by itself. */
    @JvmField var f12282Z = true

    /** Where to start, in milliseconds. */
    @JvmField var f12289d0 = 0L

    /** Start where the account stopped, and with [resumeAnyPart] in the part it stopped in. */
    @JvmField var resume = false

    @JvmField var resumeAnyPart = false

    /** An interactive video, and the choice made in it. */
    @JvmField var f12306t0 = false

    @JvmField var f12309v0 = 0L

    @JvmField val f12304r0 = System.currentTimeMillis()

    /** How many people are watching, as Bilibili writes it. */
    @JvmField var f12303q0 = ""

    // Streams.

    @JvmField var playInfo: PlayInfoModel? = null

    /** The files of a video without separate tracks. */
    @JvmField var videoSegments: List<VideoSegmentModel>? = null

    /** The qualities and the audio tracks on offer. */
    @JvmField val f12265H = ArrayList<VideoQuality>()

    @JvmField var f12266I = ArrayList<AudioQuality>()

    /** The video quality: the playing one, and the one to ask for. */
    @JvmField var f12268K = VideoQuality.Q1080P

    @JvmField var f12297k0 = VideoQuality.Q1080P

    /** The audio track: the one from the settings, and the playing one. */
    @JvmField var f12269L = AudioQuality.Q192K

    @JvmField var f12288c0 = AudioQuality.Q192K

    @JvmField var availableVideoCodecs: List<VideoCodecEnum> = emptyList()

    @JvmField var requestedVideoCodec = VideoCodecEnum.HEVC

    @JvmField var playingVideoCodec: VideoCodecEnum? = null

    /** The playback speed. */
    @JvmField var f12271O = 1f

    // Live rooms.

    /** Asked for; the room may answer with another one. 10000 is the original. */
    @JvmField var liveQuality = 10000

    @JvmField var liveQualityPicked = false

    @JvmField var liveQualities: List<LiveQualityModel>? = null

    @JvmField var liveStreams: List<LiveDUrlModel>? = null

    @JvmField var liveChat: WebSocketEcho? = null

    // Subtitles and danmaku.

    /** The subtitle languages, and the index of the chosen one. The list size means off. */
    @JvmField var f12291f: List<SubtitleInfoModel>? = null

    @JvmField var f12264G = 0

    @JvmField var subtitleLines: List<SubtitleModel>? = null

    /** The next danmaku segment, whether one is loading, and whether the old list is in use. */
    @JvmField var f12277U = 1

    @JvmField var f12281Y = false

    @JvmField var f12315y0 = false

    // Settings, see loadPreferences().

    @JvmField var f12284a0 = false

    @JvmField var f12292f0 = false

    @JvmField var f12293g0 = false

    @JvmField var f12294h0 = 12

    @JvmField var f12295i0 = false

    @JvmField var f12296j0 = 10

    @JvmField var f12299m0 = false

    @JvmField var f12300n0 = true

    @JvmField var o0 = false

    @JvmField var f12302p0 = false

    @JvmField var f12305s0 = 45f

    internal val page: PlaybackFragment? get() = fragmentReference.get()

    internal val openPage: PlaybackFragment? get() = page?.takeIf { it.q() }

    internal var kind: MediaKind
        get() = MediaKind.entries[f12278V]
        set(value) {
            f12278V = value.ordinal
        }

    private val loader = MediaLoader(this)
    private val details = VideoDetails(this)

    private var preferredVideoCodec = VideoCodecEnum.HEVC
    private val failedVideoCodecs = mutableSetOf<VideoCodecEnum?>()
    private var streams: OfferedStreams? = null

    /** The viewer's pick, kept across quality changes and episodes: null none yet, "" off. */
    private var chosenSubtitle: String? = null

    fun network(): NetworkManager = AppController.network()

    fun loadPreferences() {
        val preferences = AppController.instance().getSharedPreferences("BLBL", 0)
        f12282Z = settings.continuationMode != ContinuationPlayEnum.Disable.order
        f12284a0 = preferences.getBoolean("exitPlayerAfterPlay", false)
        f12300n0 = preferences.getBoolean("showDebug", false)
        f12299m0 = preferences.getInt("showSubtitle", 0) == 1
        o0 = preferences.getBoolean("showFfRe", false)
        f12302p0 = preferences.getBoolean("showNextPrevious", false)
        f12271O = preferences.getFloat("defaultPlaySpeed", 1f)
        f12292f0 = preferences.getBoolean("showBottomProgressBar", false)
        f12293g0 = preferences.getBoolean("showDmSwitch", false)
        f12294h0 = preferences.getInt("dmFilterWeight", 12)
        f12295i0 = preferences.getBoolean("allowVipColorfulDm", false)
        f12296j0 = preferences.getInt("ffSeekSecond", 10)
        f12305s0 = settings.displayWidth / 1920f * preferences.getInt("subtitleTextSize", 45)
        val codec = defaultVideoCodec()
        VideoCodecEnum.entries.find { it.code == codec }?.let {
            preferredVideoCodec = it
            requestedVideoCodec = it
        }
        val quality = defaultResolution(context ?: AppController.instance())
        VideoQuality.entries.find { it.code == quality }?.let { f12268K = it }
        f12297k0 = f12268K
        val audio = preferences.getInt("defaultAudioTrack", AudioQuality.DolbyAtoms.code)
        AudioQuality.entries.find { it.code == audio }?.let { f12269L = it }
    }

    fun onPlayInfo(info: PlayInfoModel) {
        resumeLastPosition(info)
        val offered = OfferedStreams(info)
        PlaybackLog.print(
            "returned quality=${info.quality} tracks=" +
                info.dash?.video.orEmpty().filterNotNull().joinToString { "${it.id}:${it.codecs}" }
        )
        streams = offered
        failedVideoCodecs.clear()
        availableVideoCodecs = offered.videoCodecs
        videoSegments = info.durl
        page?.Y(info)
        page?.m0(kind == MediaKind.VIDEO)
        f12281Y = false
        details.load()
    }

    /** The stream answer knows the position in this part only. */
    private fun resumeLastPosition(info: PlayInfoModel) {
        if (!resume) return
        resume = false
        val started = info.lastPlayTime in 1 until info.durationMs - NEARLY_FINISHED_MS
        if (started && info.lastPlayCid == video?.cid) f12289d0 = info.lastPlayTime
    }

    fun selectedVideoUrl(): String {
        val chosen = streams?.chooseVideo(requestedVideoCodec, preferredVideoCodec)
        playingVideoCodec = chosen?.codec
        return chosen?.url.orEmpty()
    }

    /** Moves on to a codec that this video has not been tried with, or returns false. */
    fun tryNextVideoCodec(): Boolean {
        val offered = streams ?: return false
        val before = requestedVideoCodec
        failedVideoCodecs += playingVideoCodec
        for (video in offered.videos) {
            val codec = video.codec ?: continue
            if (codec in failedVideoCodecs || !DeviceDecoders.decodes(video.codecs)) continue
            requestedVideoCodec = codec
            selectedVideoUrl()
            if (playingVideoCodec == codec) return true
        }
        requestedVideoCodec = before
        return false
    }

    fun selectedAudioUrl(): String? {
        val (quality, url) = streams?.chooseAudio(f12288c0, f12271O == 1f) ?: return null
        f12288c0 = quality
        page?.d0(quality)
        return url
    }

    /** Applies a speed; true when the audio track has to change with it. */
    fun speedChangesAudio(speed: Float): Boolean {
        f12271O = speed
        if (streams == null) return false
        val playing = f12288c0
        f12288c0 = f12269L
        selectedAudioUrl()
        return f12288c0 != playing
    }

    fun mirrors(url: String): List<String> = streams?.mirrors(url) ?: listOf(url)

    fun chooseSubtitle(index: Int) {
        f12264G = index
        chosenSubtitle = f12291f?.getOrNull(index)?.lan.orEmpty()
        loadSubtitle()
    }

    fun showSubtitles(subtitles: List<SubtitleInfoModel>?) {
        if (subtitles.isNullOrEmpty()) {
            f12291f = null
            subtitleLines = null
            page?.n0(false)
            return
        }
        f12291f = subtitles
        f12264G = subtitleIndex(subtitles, chosenSubtitle, f12299m0)
        page?.i0(ArrayList(subtitles))
        openPage?.playerView?.selectSubtitle(f12264G)
        loadSubtitle()
    }

    private fun loadSubtitle() {
        val subtitles = f12291f ?: return
        val index = f12264G
        val url = subtitles.getOrNull(index)?.subtitle_url
        if (url.isNullOrEmpty()) {
            subtitleLines = null
            return
        }
        val requested = RequestedVideo(this)
        network().getSubtitle(
            url,
            answer<SubtitleResponse>({ requested.samePart() && f12264G == index }) { _, response ->
                response?.body?.let { subtitleLines = it }
            }
        )
    }

    fun loadCurrentMedia() = loader.loadStreams()

    fun requestVodPlayback() = loader.requestVideo()

    fun loadVideoDetails() = loader.load(video?.ugc_season)

    /** Asks for the same video again, within the same collection. */
    fun reload() = loader.load(d)

    /** The next video's answer can take long or fail, and the old one must not stand in for it. */
    fun leaveVideo() {
        page?.stopVideo()
        playInfo = null
        f12265H.clear()
        f12289d0 = 0
        resumeAnyPart = false
    }

    private val episodes get() = EpisodeList(kind, videoParts(), d, e.orEmpty())

    fun videoParts(): List<VideoPvModel> = f12287c.orEmpty()

    fun collectionEpisodes(): List<UgcEpisodeModel> = episodes.collectionEpisodes

    fun episodeGroups(partsTitle: String): LinkedHashMap<String, List<*>> =
        episodes.groups(partsTitle)

    fun episodeChoices(): List<*> = episodes.choices

    fun currentEpisodeIndex(entries: List<*>): Int = EpisodeList.indexOf(video, entries)

    fun adjacentEpisode(offset: Int): Any? = episodes.adjacent(video, offset)

    fun playEpisode(entry: Any?) {
        val current = video ?: return
        if (entry == null) return
        // Saves the progress, so the old numbers must still be there.
        leaveVideo()
        when (entry) {
            is UgcEpisodeModel -> {
                video = (entry.arc ?: VideoModel()).apply {
                    cid = entry.cid
                    bvid = entry.bvid
                    aid = entry.aid
                    title = entry.title
                }
                return reload()
            }

            is EpisodeModel -> {
                current.cid = entry.cid
                current.bvid = entry.bvid
                current.aid = entry.aid
                current.epid = entry.id
            }

            is VideoPvModel -> current.cid = entry.cid
        }
        page?.updateEpisodeHeader()
        subtitleLines = null
        f12291f = null
        loadCurrentMedia()
    }

    /** Plays what follows, unless the settings say to stop; [manual] when the viewer asked. */
    fun playNext(manual: Boolean) {
        if (page?.let { CastPlayback.playQueued(it.h()) } == true) return
        val mode = settings.continuationMode
        if (!manual && mode == ContinuationPlayEnum.Disable.order) return exitAfterPlay()
        if (f12306t0) return
        adjacentEpisode(1)?.let { return playEpisode(it) }
        if (kind == MediaKind.VIDEO && f12282Z) {
            val queued = f12273Q?.firstOrNull()
            if (queued != null && (manual || mode == ContinuationPlayEnum.CurrentList.order)) {
                f12273Q = f12273Q?.drop(1)?.ifEmpty { null }
                return playVideo(queued)
            }
            val related = f12272P?.firstOrNull()
            if (related != null && (manual || mode == ContinuationPlayEnum.Recommend.order)) {
                return playVideo(related)
            }
        }
        exitAfterPlay()
    }

    private fun playVideo(next: VideoModel) {
        leaveVideo()
        video = next
        loadVideoDetails()
        page?.l0(false)
    }

    private fun exitAfterPlay() {
        val page = page
        if (!f12284a0 || page == null) return
        page.f9697K0 = true
        @Suppress("DEPRECATION")
        page.h()?.onBackPressed()
    }

    companion object {
        @JvmStatic
        fun decodes8K() = DeviceDecoders.decodes8K()

        @JvmStatic
        fun defaultVideoCodec() = DeviceDecoders.defaultVideoCodec()

        @JvmStatic
        fun defaultResolution(context: Context) = DeviceDecoders.defaultResolution(context)

        /** The list size means off. Without the chosen language, the setting decides. */
        @JvmStatic
        fun subtitleIndex(
            list: List<SubtitleInfoModel>,
            chosen: String?,
            onByDefault: Boolean
        ): Int {
            if (chosen == "") return list.size
            val index = if (chosen == null) -1 else list.indexOfFirst { it.lan == chosen }
            return if (index >= 0) {
                index
            } else if (onByDefault) {
                0
            } else {
                list.size
            }
        }
    }
}
