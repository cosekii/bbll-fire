package com.xx.blbl.playback

import android.util.Log
import android.view.View
import com.xx.blbl.R
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.live.LiveRoomModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.VideoPlayResponse
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.fillIds
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.playback.PlaybackFragment
import java.net.MalformedURLException
import java.net.URL
import kotlinx.coroutines.Job
import kotlinx.coroutines.yield

/** DASH, HDR, 4K, Dolby Atmos, Dolby Vision, 8K and AV1, whatever quality is asked for. */
private const val ALL_FORMATS = 4048
private const val WITH_4K = 1

/** Which streams to ask for. Without an [epid] they are an ordinary video's. */
private data class Wanted(
    val aid: Long,
    val bvid: String?,
    val epid: Long,
    val cid: Long,
    val quality: Int
)

/** The requests between choosing a video and having its streams. */
internal class MediaLoader(private val state: PlaybackCoordinator) {
    private val network get() = state.network()

    private val requests get() = state.requests

    /** Only the last stream request may start the player. */
    private var streams: Job? = null

    /** The streams of what plays next, which came while the current one was ending. */
    private var early: Pair<Wanted, PlayInfoModel>? = null

    private fun wanted(video: VideoModel) =
        Wanted(video.aid, video.bvid, video.epid, video.cid, state.requestedQuality.code)

    /** Asks for the streams of [next], a part, an episode or a video, before it plays. */
    fun prepare(next: Any?) {
        val current = wanted(state.video ?: return)
        val wanted = when (next) {
            is EpisodeModel ->
                current.copy(aid = next.aid, bvid = next.bvid, epid = next.id, cid = next.cid)

            is VideoPvModel -> current.copy(cid = next.cid)

            is UgcEpisodeModel -> current.copy(aid = next.aid, bvid = next.bvid, cid = next.cid)

            is VideoModel -> wanted(next)

            else -> return
        }
        if (wanted.cid <= 0) return
        MediaHosts.connect()
        requests.start {
            // Any other outcome is left to the request that starts the video.
            val info = if (wanted.epid != 0L) {
                val answer = askForEpisode(wanted).getOrNull()
                val playable = VideoPlayResponse.classifyPgc(answer) == VideoPlayResponse.PLAYABLE
                answer?.result.takeIf { playable }
            } else {
                val answer = askForStreams(wanted).getOrNull()
                val playable = VideoPlayResponse.classify(answer) == VideoPlayResponse.PLAYABLE
                answer?.data.takeIf { playable }
            }
            early = info?.let { wanted to it }
        }
    }

    private suspend fun playEarly(wanted: Wanted): Boolean {
        val info = early?.takeIf { it.first == wanted }?.second
        early = null
        if (info == null) return false
        // The player may still be telling its listeners that the last video ended.
        yield()
        state.onPlayInfo(info)
        return true
    }

    fun load(collection: UgcSeriesModel?) {
        val video = state.video
        requests.cancel()
        state.page?.showWaiting()
        state.page?.interaction?.visibility = View.GONE
        state.collection = collection
        state.parts = video?.pages
        state.interactive = false
        state.showSubtitles(null)
        state.page?.showChapters(null)
        state.kind = video?.let(::kindOf) ?: MediaKind.VIDEO
        if (video == null) return
        video.fillIds()
        if (state.kind != MediaKind.LIVE) MediaHosts.connect()
        when (state.kind) {
            MediaKind.VIDEO -> {
                // A known part need not wait for the list of them.
                val known = video.cid > 0
                if (known) loadStreams()
                state.partsRequest = loadParts(video, known)
            }

            MediaKind.SERIES -> loadSeries(video)

            MediaKind.LIVE -> loadLive(video)
        }
    }

    private fun kindOf(video: VideoModel): MediaKind {
        val link = link(video)
        val page = pageOf(link)
        return when {
            video.epid != 0L || video.sid != 0L -> MediaKind.SERIES
            page.startsWith("ss") || page.startsWith("ep") -> MediaKind.SERIES
            link?.host.orEmpty().startsWith("live") -> MediaKind.LIVE
            else -> MediaKind.VIDEO
        }
    }

    private fun link(video: VideoModel): URL? = try {
        video.redirect_url?.takeIf { it.isNotEmpty() }?.let(::URL)
    } catch (_: MalformedURLException) {
        null
    }

    private fun pageOf(link: URL?) = link?.path.orEmpty().substringAfterLast('/')

    /** Asks for the streams of the current part or episode. */
    fun loadStreams() {
        state.page?.showWaiting()
        val video = state.video ?: return
        if (video.epid == 0L && video.sid == 0L) return requestVideo()
        streams?.cancel()
        streams = requests.start { page ->
            val wanted = wanted(video)
            if (playEarly(wanted)) return@start
            askForEpisode(wanted).onSuccess { response ->
                val outcome = VideoPlayResponse.classifyPgc(response)
                onStreams(page, outcome, response?.result) {
                    val failure = ApiFailure.fromResponse(response)
                    RequestMessages.error(page.requireContext(), failure)
                }
            }.onFailure { error ->
                if (!page.retryStart(error)) {
                    val message = RequestMessages.error(page.requireContext(), error)
                    page.showPlaybackRequestError(message)
                }
            }
        }
    }

    private suspend fun askForEpisode(wanted: Wanted): Result<Base2Response<PlayInfoModel>?> {
        val (aid, bvid, epid, cid, quality) = wanted
        return requests.ask<Base2Response<PlayInfoModel>> {
            network.getVideoPlayPgcInfo(aid, bvid, epid, cid, quality, ALL_FORMATS, WITH_4K, it)
        }
    }

    private fun loadParts(video: VideoModel, known: Boolean) = requests.start { page ->
        requests.ask<BaseResponse<List<VideoPvModel>>> {
            network.getVideoPv(video.aid, video.bvid, it)
        }.onSuccess { onParts(page, it, known) }.onFailure { error ->
            // The details of a video that plays bring the list too.
            if (!known && !page.retryStart(error)) {
                page.showPlaybackRequestError(RequestMessages.error(page.requireContext(), error))
            }
        }
    }

    private fun onParts(
        page: PlaybackFragment,
        response: BaseResponse<List<VideoPvModel>>?,
        known: Boolean
    ) {
        val video = state.video ?: return
        ApiFailure.fromResponse(response)?.let { failure ->
            if (!known) {
                val message = RequestMessages.error(page.requireContext(), failure)
                return page.showPlaybackRequestError(message)
            }
            toastInApp(failure)
        }
        val parts = response?.data.orEmpty()
        if (parts.isNotEmpty()) {
            state.parts = parts
            // Search and dynamic feeds omit the part; history knows which one it was.
            val asked = parts.getOrNull(state.startEpisode)?.takeIf { state.startEpisode > 0 }
            state.startEpisode = 0
            if (!known) {
                val part = asked?.takeIf { it.cid > 0 } ?: parts.firstOrNull { it.cid > 0 }
                part?.let { video.cid = it.cid }
            }
            page.updateEpisodeHeader()
        }
        if (known) return
        if (video.cid > 0) {
            loadStreams()
        } else {
            page.showPlaybackRequestError(page.getString(R.string.playback_no_stream))
        }
    }

    private fun loadSeries(video: VideoModel) {
        if (video.epid == 0L && video.sid == 0L) {
            val page = pageOf(link(video))
            val id = page.drop(2).toLongOrNull() ?: 0
            if (page.startsWith("ss")) video.sid = id else video.epid = id
        }
        // A known episode need not wait for the list of them.
        val named = video.aid != 0L || !video.bvid.isNullOrEmpty()
        val known = video.epid != 0L && video.cid > 0 && named
        if (known) loadStreams()
        requests.start { page ->
            requests.ask<Base2Response<EpisodesDetailModel>> { answer ->
                val season = video.sid.takeIf { it != 0L }
                network.getVideoEpisodes(season, video.epid.takeIf { it != 0L }, answer)
            }.onSuccess {
                onSeries(page, video, it)
                if (!known) loadStreams()
            }.onFailure { error ->
                if (known) {
                    toastInApp(error)
                } else if (!page.retryStart(error)) {
                    toastInApp(error)
                    loadStreams()
                }
            }
        }
    }

    private fun onSeries(
        page: PlaybackFragment,
        video: VideoModel,
        response: Base2Response<EpisodesDetailModel>?
    ) {
        ApiFailure.fromResponse(response)?.let(::toastInApp)
        response?.result?.let { series ->
            video.sid = series.season_id
            series.title?.let {
                video.title = it
                if (video.pic.isNullOrEmpty()) video.pic = series.cover
            }
            state.seriesType = series.type
            val episodes = episodesAround(video, series)
            if (episodes.isNotEmpty()) {
                state.seriesEpisodes = episodes
                val unnamed = video.bvid.isNullOrEmpty() && video.aid == 0L
                if (unnamed || video.cid == 0L) {
                    val episode = chooseEpisode(series, episodes, video)
                    video.bvid = episode.bvid
                    video.aid = episode.aid
                    video.cid = episode.cid
                }
            }
        }
        page.updateEpisodeHeader()
    }

    /** The list with this video: the series itself, or a section with trailers or clips. */
    private fun episodesAround(video: VideoModel, series: EpisodesDetailModel): List<EpisodeModel> {
        val lists = listOf(series.episodes) + series.section.orEmpty().map { it.episodes }

        // Uploads by users have no part here, and their ids are of another kind.
        fun EpisodeModel.isPlaying() = cid != 0L && (id == video.epid || cid == video.cid)
        return lists.firstOrNull { list -> list.orEmpty().any { it.isPlaying() } }
            ?: series.episodes.orEmpty()
    }

    private fun chooseEpisode(
        series: EpisodesDetailModel,
        episodes: List<EpisodeModel>,
        video: VideoModel
    ): EpisodeModel {
        val chosen = episodes.lastOrNull { video.epid != 0L && it.id == video.epid }
            ?: episodes.getOrNull(state.startEpisode).takeIf { state.startEpisode > 0 }
            ?: episodes.last()
        if (!state.resume) return chosen
        state.resume = false
        val resumed = resumeEpisode(series, episodes, chosen.takeIf { video.epid != 0L })
        // Without it the account would not learn which episode is playing.
        video.epid = resumed.id
        return resumed
    }

    /**
     * Without an [asked] episode, goes on with the last watched one or starts at the first.
     * The position counts only in the episode it belongs to.
     */
    private fun resumeEpisode(
        series: EpisodesDetailModel,
        episodes: List<EpisodeModel>,
        asked: EpisodeModel?
    ): EpisodeModel {
        val last = series.user_status?.progress
        val index = episodes.indexOfFirst { it.id == last?.last_ep_id }
        if (last == null || index < 0) return asked ?: episodes[0]
        val watched = episodes[index]
        val position = last.last_time * 1000
        // Bilibili reports a finished episode as -1.
        val finished = position < 0 ||
            (watched.durationMs > 0 && position > watched.durationMs - NEARLY_FINISHED_MS)
        if (!finished && (asked == null || asked === watched)) state.startPosition = position
        return asked ?: episodes.getOrNull(index + 1).takeIf { finished } ?: watched
    }

    fun requestVideo() {
        state.page?.showWaiting()
        val video = state.video ?: return
        streams?.cancel()
        streams = requests.start { page ->
            page.clearPlaybackVerification()
            val failure = page.getString(R.string.playback_request_failed)
            val wanted = wanted(video)
            if (playEarly(wanted)) return@start
            askForStreams(wanted).onSuccess { response ->
                val outcome = VideoPlayResponse.classify(response)
                onStreams(page, outcome, response?.data) {
                    response?.message?.ifEmpty { null } ?: failure
                }
            }.onFailure { if (!page.retryStart(it)) page.showPlaybackRequestError(failure) }
        }
    }

    /** Some videos have streams only in the old interface. */
    private suspend fun askForStreams(wanted: Wanted): Result<BaseResponse<PlayInfoModel>?> {
        val (aid, bvid, _, cid, quality) = wanted
        val answer = requests.ask<BaseResponse<PlayInfoModel>> {
            network.getVideoPlayInfoWbi(aid, bvid, cid, quality, ALL_FORMATS, WITH_4K, it)
        }
        val outcome = answer.map(VideoPlayResponse::classify).getOrNull()
        Log.d("BBLLPlayback", "primary $outcome")
        if (outcome != VideoPlayResponse.MISSING_STREAMS) return answer
        return requests.ask<BaseResponse<PlayInfoModel>> {
            network.getVideoPlayInfo(aid, bvid, cid, quality, ALL_FORMATS, WITH_4K, it)
        }
    }

    private fun onStreams(
        page: PlaybackFragment,
        outcome: VideoPlayResponse,
        info: PlayInfoModel?,
        failure: () -> String
    ) {
        when {
            outcome == VideoPlayResponse.PLAYABLE && info != null -> state.onPlayInfo(info)

            outcome == VideoPlayResponse.VERIFICATION_REQUIRED -> page.showPlaybackVerification()

            outcome == VideoPlayResponse.MISSING_STREAMS ->
                page.showPlaybackRequestError(page.getString(R.string.playback_no_stream))

            else -> page.showPlaybackRequestError(failure())
        }
    }

    /** Bilibili gives out addresses for rooms that are off air too, and those never load. */
    private fun loadLive(room: VideoModel) {
        val asked = requests.start { page ->
            val answer = requests.ask<BaseResponse<LiveRoomModel>> {
                network.getLiveRoom(room.aid, it)
            }
            val info = answer.getOrNull()?.data
            if (info != null && room.title.isNullOrEmpty()) room.title = info.title
            if (info == null || info.status == 1) return@start
            state.liveRequest?.cancel()
            page.showLiveOffAir()
        }
        state.loadLiveStreams(asked)
    }

    private fun toastInApp(error: Throwable?) {
        val activity = state.context as? MainActivity ?: return
        if (activity.isFinishing) return
        UiSupport.toast(activity, RequestMessages.error(activity, error))
    }
}
