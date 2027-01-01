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
import com.xx.blbl.platform.Blocked
import com.xx.blbl.state.AppState
import com.xx.blbl.ui.playback.CastPlayback
import com.xx.blbl.ui.playback.PlaybackFragment
import java.lang.ref.WeakReference
import kotlinx.coroutines.Job

internal enum class MediaKind { VIDEO, SERIES, LIVE }

/** A position this close to the end counts as finished. */
internal const val NEARLY_FINISHED_MS = 10_000

/** What the player page plays, and what comes next. */
class PlaybackCoordinator(page: PlaybackFragment) {
    val fragmentReference = WeakReference(page)

    val settings: AppState = AppController.state()

    var context: Context? = null

    internal val requests = PlaybackRequests(this)

    internal var kind = MediaKind.VIDEO

    // What plays.

    var video: VideoModel? = null
        set(value) {
            if (value !== field) requests.cancel()
            field = value
        }

    /** The parts of [video]. */
    var parts: List<VideoPvModel>? = null

    /** The collection that [video] belongs to. */
    var collection: UgcSeriesModel? = null

    /** The episodes of a series, and its type. */
    var seriesEpisodes: List<EpisodeModel>? = null

    var seriesType = 0

    /** Ends once the list of parts is known. */
    var partsRequest: Job? = null

    /** The part or episode to start with. */
    var startEpisode = 0

    /** The index of the episode whose title the page shows. */
    var shownEpisode = 0

    /** Related videos, and the list this video was opened from. */
    var related: List<VideoModel>? = null

    var playlist: List<VideoModel>? = null

    /** Whether the next video may start by itself. */
    var autoplay = true

    /** Where to start, in milliseconds. */
    var startPosition = 0L

    /** Start where the account stopped, and with [resumeAnyPart] in the part it stopped in. */
    var resume = false

    var resumeAnyPart = false

    /** An interactive video, and the choice made in it. */
    var interactive = false

    var lastChoice = 0L

    val openedAt = System.currentTimeMillis()

    /** How many people are watching, as Bilibili writes it. */
    var watching = ""

    // Streams.

    var playInfo: PlayInfoModel? = null

    /** The files of a video without separate tracks. */
    var videoSegments: List<VideoSegmentModel>? = null

    /** The qualities and the audio tracks on offer. */
    val qualities = ArrayList<VideoQuality>()

    var audioQualities = emptyList<AudioQuality>()

    /** The video quality: the playing one, and the one to ask for. */
    var videoQuality = VideoQuality.Q1080P

    var requestedQuality = VideoQuality.Q1080P

    /** The audio track: the one from the settings, and the playing one. */
    var preferredAudio = AudioQuality.Q192K

    var playingAudio = AudioQuality.Q192K

    var availableVideoCodecs: List<VideoCodecEnum> = emptyList()

    var requestedVideoCodec = VideoCodecEnum.HEVC

    var playingVideoCodec: VideoCodecEnum? = null

    /** The playback speed. */
    var speed = 1f

    // Live rooms.

    /** Asked for; the room may answer with another one. 10000 is the original. */
    var liveQuality = 10000

    var liveQualityPicked = false

    /** Only the last one may start the player. */
    internal var liveRequest: Job? = null

    var liveQualities: List<LiveQualityModel>? = null

    var liveStreams: List<LiveDUrlModel>? = null

    var liveChat: WebSocketEcho? = null

    // Subtitles and danmaku.

    /** The subtitle languages and pairs, and the index of the chosen one. The size means off. */
    var subtitles: List<SubtitleInfoModel>? = null

    var subtitle = 0

    var subtitleLines: List<SubtitleModel>? = null

    /** The next danmaku segment, whether one is loading, and whether the old list is in use. */
    var danmakuSegment = 1

    var nextPreviewed = false

    var autoNextCancelled = false
        private set

    var danmakuComplete = false

    // Settings, see loadPreferences().

    var exitAfterPlay = false

    var showProgressBar = false

    var showDanmakuSwitch = true

    var danmakuWeight = 12
    var blockedDanmaku = emptyList<String>()

    var colorfulDanmaku = false

    var seekSeconds = 10

    var subtitlesByDefault = false

    var showDebug = true

    var showSeekButtons = false

    var showNextPrevious = false

    var subtitleSize = 45f

    internal val page: PlaybackFragment? get() = fragmentReference.get()

    internal val openPage: PlaybackFragment? get() = page?.takeIf { it.isOpen }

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
        autoplay = settings.continuationMode != ContinuationPlayEnum.Disable.order
        exitAfterPlay = preferences.getBoolean("exitPlayerAfterPlay", false)
        showDebug = preferences.getBoolean("showDebug", false)
        subtitlesByDefault = preferences.getInt("showSubtitle", 0) == 1
        showSeekButtons = preferences.getBoolean("showFfRe", false)
        showNextPrevious = preferences.getBoolean("showNextPrevious", false)
        speed = preferences.getFloat("defaultPlaySpeed", 1f)
        showProgressBar = preferences.getBoolean("showBottomProgressBar", false)
        showDanmakuSwitch = preferences.getBoolean("showDmSwitch", true)
        danmakuWeight = preferences.getInt("dmFilterWeight", 12)
        blockedDanmaku = Blocked.danmakuWords
        colorfulDanmaku = preferences.getBoolean("allowVipColorfulDm", false)
        seekSeconds = preferences.getInt("ffSeekSecond", 10)
        subtitleSize = settings.displayWidth / 1920f * preferences.getInt("subtitleTextSize", 45)
        val codec = defaultVideoCodec()
        VideoCodecEnum.entries.find { it.code == codec }?.let {
            preferredVideoCodec = it
            requestedVideoCodec = it
        }
        val quality = defaultResolution(context ?: AppController.instance())
        VideoQuality.entries.find { it.code == quality }?.let { videoQuality = it }
        requestedQuality = videoQuality
        val audio = preferences.getInt("defaultAudioTrack", AudioQuality.DolbyAtoms.code)
        AudioQuality.entries.find { it.code == audio }?.let { preferredAudio = it }
    }

    fun onPlayInfo(info: PlayInfoModel) {
        resumeLastPosition(info)
        // A position past the end would only end at once and skip to the next video.
        if (info.durationMs > 0 && startPosition >= info.durationMs) startPosition = 0
        val offered = OfferedStreams(info)
        PlaybackLog.print(
            "returned quality=${info.quality} tracks=" +
                info.dash?.video.orEmpty().filterNotNull().joinToString { "${it.id}:${it.codecs}" }
        )
        streams = offered
        failedVideoCodecs.clear()
        availableVideoCodecs = offered.videoCodecs
        videoSegments = info.durl
        page?.playVideo(info)
        page?.showRelatedButton(kind == MediaKind.VIDEO)
        nextPreviewed = false
        details.load()
    }

    /** The stream answer knows the position in this part only. */
    private fun resumeLastPosition(info: PlayInfoModel) {
        if (!resume) return
        resume = false
        val started = info.lastPlayTime in 1 until info.durationMs - NEARLY_FINISHED_MS
        if (started && info.lastPlayCid == video?.cid) startPosition = info.lastPlayTime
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
        val (quality, url) = streams?.chooseAudio(playingAudio, speed == 1f) ?: return null
        playingAudio = quality
        page?.selectAudio(quality)
        return url
    }

    /** Applies a speed; true when the audio track has to change with it. */
    fun speedChangesAudio(speed: Float): Boolean {
        this.speed = speed
        if (streams == null) return false
        val playing = playingAudio
        playingAudio = preferredAudio
        selectedAudioUrl()
        return playingAudio != playing
    }

    fun mirrors(url: String): List<String> = streams?.mirrors(url) ?: listOf(url)

    fun chooseSubtitle(index: Int) {
        // The menu can still be open while the next video starts.
        val subtitles = subtitles ?: return
        subtitle = index
        chosenSubtitle = subtitles.getOrNull(index)?.lan.orEmpty()
        loadSubtitle()
    }

    fun showSubtitles(subtitles: List<SubtitleInfoModel>?) {
        if (subtitles.isNullOrEmpty()) {
            this.subtitles = null
            subtitleLines = null
            page?.showSubtitles(null)
            return
        }
        val offered = withPairs(subtitles)
        this.subtitles = offered
        subtitle = subtitleIndex(offered, chosenSubtitle, subtitlesByDefault)
        page?.showSubtitles(offered)
        openPage?.playerView?.selectSubtitle(subtitle)
        loadSubtitle()
    }

    private fun loadSubtitle() {
        val subtitles = subtitles ?: return
        val index = subtitle
        val chosen = subtitles.getOrNull(index)
        val urls = listOfNotNull(chosen, chosen?.second)
            .mapNotNull { it.subtitle_url?.ifEmpty { null } }
        if (urls.isEmpty()) {
            subtitleLines = null
            return
        }
        requests.start {
            val lines = urls.mapNotNull { url ->
                requests.ask<SubtitleResponse> { network().getSubtitle(url, it) }.getOrNull()?.body
            }
            if (subtitle == index && lines.isNotEmpty()) subtitleLines = lines.flatten()
        }
    }

    fun loadCurrentMedia() = loader.loadStreams()

    fun prepareNext(next: Any?) = loader.prepare(next)

    fun requestVodPlayback() = loader.requestVideo()

    fun loadVideoDetails() = loader.load(video?.ugc_season)

    /** Asks for the same video again, within the same collection. */
    fun reload() = loader.load(collection)

    /** The next video's answer can take long or fail, and the old one must not stand in for it. */
    fun leaveVideo() {
        requests.cancel()
        page?.stopVideo()
        playInfo = null
        qualities.clear()
        startPosition = 0
        resumeAnyPart = false
        autoNextCancelled = false
    }

    private val episodes get() = EpisodeList(
        kind,
        videoParts(),
        collection,
        seriesEpisodes.orEmpty()
    )

    fun videoParts(): List<VideoPvModel> = parts.orEmpty()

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
        showSubtitles(null)
        page?.showChapters(null)
        loadCurrentMedia()
    }

    /** Stops this part's auto-next after the viewer pressed BACK on the preview. */
    fun cancelAutoNext() {
        autoNextCancelled = true
        nextPreviewed = true
    }

    /** Plays what follows, unless the settings say to stop; [manual] when the viewer asked. */
    fun playNext(manual: Boolean) {
        if (page?.let { CastPlayback.playQueued(it.mainActivity) } == true) return
        val mode = settings.continuationMode
        if (!manual &&
            (autoNextCancelled || mode == ContinuationPlayEnum.Disable.order)
        ) {
            return finish()
        }
        if (interactive) return
        adjacentEpisode(1)?.let { return playEpisode(it) }
        if (kind == MediaKind.VIDEO && autoplay) {
            val queued = playlist?.firstOrNull()
            if (queued != null && (manual || mode == ContinuationPlayEnum.CurrentList.order)) {
                playlist = playlist?.drop(1)?.ifEmpty { null }
                return playVideo(queued)
            }
            val related = related?.firstOrNull()
            if (related != null && (manual || mode == ContinuationPlayEnum.Recommend.order)) {
                return playVideo(related)
            }
        }
        finish()
    }

    private fun playVideo(next: VideoModel) {
        leaveVideo()
        video = next
        loadVideoDetails()
        page?.showRelated(false)
    }

    private fun finish() {
        val page = page ?: return
        val stateSaved = page.mainActivity?.supportFragmentManager?.isStateSaved == true
        if (!exitAfterPlay || stateSaved) return
        page.exiting = true
        @Suppress("DEPRECATION")
        page.mainActivity?.goBack()
    }

    companion object {
        fun decodes8K() = DeviceDecoders.decodes8K()

        fun defaultVideoCodec() = DeviceDecoders.defaultVideoCodec()

        fun defaultResolution(context: Context) = DeviceDecoders.defaultResolution(context)

        /** The languages, then Chinese above each other one. Without Chinese, the first is on top. */
        fun withPairs(list: List<SubtitleInfoModel>): List<SubtitleInfoModel> {
            fun chinese(it: SubtitleInfoModel) = "zh" in it.lan.orEmpty()
            val top = list.firstOrNull(::chinese) ?: list.first()
            return list + list.filter { it !== top && !chinese(it) }.map {
                SubtitleInfoModel().apply {
                    lan = "${top.lan}+${it.lan}"
                    lan_doc = "${top.lan_doc} + ${it.lan_doc}"
                    subtitle_url = top.subtitle_url
                    second = it
                }
            }
        }

        /** The list size means off. Without the chosen language, the setting decides. */
        fun subtitleIndex(
            list: List<SubtitleInfoModel>,
            chosen: String?,
            onByDefault: Boolean
        ): Int {
            if (chosen == "") return list.size
            // The next video may have only one language of a pair.
            val wanted = chosen?.let { listOf(it) + it.split('+') }.orEmpty()
            return wanted.map { language -> list.indexOfFirst { it.lan == language } }
                .firstOrNull { it >= 0 } ?: if (onByDefault) 0 else list.size
        }
    }
}
