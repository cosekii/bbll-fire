package com.xx.blbl.playback

import android.text.TextUtils
import android.util.Log
import android.view.View
import com.xx.blbl.R
import com.xx.blbl.model.episode.EpisodeModel
import com.xx.blbl.model.live.LiveRoomModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.model.video.quality.FnvalGenerator
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.VideoPlayResponse
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.VideoIdConverter
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.dialog.VideoActionPresenter
import com.xx.blbl.ui.playback.PlaybackFragment
import java.net.MalformedURLException
import java.net.URL

/** The requests between choosing a video and having its streams. */
internal class MediaLoader(private val state: PlaybackCoordinator) {
    private val network get() = state.network()

    /** Counts the stream requests: only the last one may start the player. */
    private var streamRequests = 0L

    fun load(collection: UgcSeriesModel?) {
        val video = state.video
        state.page?.showWaiting()
        state.page?.interaction?.visibility = View.GONE
        state.collection = collection
        state.parts = video?.pages
        state.interactive = false
        state.subtitleLines = null
        state.kind = video?.let(::kindOf) ?: MediaKind.VIDEO
        if (video == null) return
        when (state.kind) {
            MediaKind.VIDEO -> network.getVideoPv(video.aid, video.bvid, partsAnswer())
            MediaKind.SERIES -> loadSeries(video)
            MediaKind.LIVE -> loadLive(video)
        }
        if (video.aid == 0L && !video.bvid.isNullOrEmpty()) {
            video.aid = VideoIdConverter.toAid(video.bvid) ?: 0
        } else if (video.aid != 0L && video.bvid.isNullOrEmpty()) {
            video.bvid = VideoIdConverter.toBvid(video.aid)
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
        val quality = state.requestedQuality
        network.getVideoPlayPgcInfo(
            video.aid,
            video.bvid,
            video.epid,
            video.cid,
            quality.code,
            FnvalGenerator.INSTANCE.getFnval(quality),
            FnvalGenerator.INSTANCE.getFourk(quality),
            episodeStreamsAnswer()
        )
    }

    private fun partsAnswer(): NetResultCallback<BaseResponse<List<VideoPvModel>>> {
        val requested = RequestedVideo(state)
        return state.answer(
            requested::samePart,
            failed = { page, error ->
                val context = page.requireContext()
                when {
                    page.retryStart(error) -> Unit

                    requested.cid <= 0 ->
                        page.showPlaybackRequestError(RequestMessages.error(context, error))

                    else -> {
                        VideoActionPresenter.toast(context, RequestMessages.error(context, error))
                        loadStreams()
                    }
                }
            },
            done = ::onParts
        )
    }

    private fun onParts(page: PlaybackFragment, response: BaseResponse<List<VideoPvModel>>?) {
        val video = state.video ?: return
        ApiFailure.fromResponse(response)?.let { failure ->
            if (video.cid <= 0) {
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
            if (video.cid <= 0) {
                val part = asked?.takeIf { it.cid > 0 } ?: parts.firstOrNull { it.cid > 0 }
                part?.let { video.cid = it.cid }
            }
            page.updateEpisodeHeader()
        }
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
        val requested = RequestedVideo(state)
        network.getVideoEpisodes(
            video.sid.takeIf { it != 0L },
            video.epid.takeIf { it != 0L },
            state.answer(
                requested::sameVideo,
                failed = { page, error ->
                    if (!page.retryStart(error)) {
                        toastInApp(error)
                        loadStreams()
                    }
                },
                done = { page, response -> onSeries(page, video, response) }
            )
        )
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
            val episodes = series.episodes.orEmpty()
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
        loadStreams()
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

    private fun episodeStreamsAnswer(): NetResultCallback<Base2Response<PlayInfoModel>> {
        val requested = RequestedVideo(state)
        return state.answer(
            requested::samePart,
            failed = { page, error ->
                if (!page.retryStart(error)) {
                    val message = RequestMessages.error(page.requireContext(), error)
                    page.showPlaybackRequestError(message)
                }
            },
            done = { page, response ->
                val outcome = VideoPlayResponse.classifyPgc(response)
                onStreams(page, outcome, response?.result) {
                    val failure = ApiFailure.fromResponse(response)
                    RequestMessages.error(page.requireContext(), failure)
                }
            }
        )
    }

    fun requestVideo() {
        state.page?.showWaiting()
        val video = state.video ?: return
        val page = state.openPage ?: return
        page.clearPlaybackVerification()
        requestVideo(video, ++streamRequests, legacy = false)
    }

    private fun requestVideo(video: VideoModel, request: Long, legacy: Boolean) {
        val aid = video.aid
        val cid = video.cid
        val answer = state.answer<BaseResponse<PlayInfoModel>>(
            { request == streamRequests && state.video?.aid == aid && state.video?.cid == cid },
            failed = { page, error ->
                if (!page.retryStart(error)) {
                    page.showPlaybackRequestError(page.getString(R.string.playback_request_failed))
                }
            },
            done = { page, response ->
                val outcome = VideoPlayResponse.classify(response)
                Log.d("BBLLPlayback", (if (legacy) "legacy " else "primary ") + outcome)
                if (outcome == VideoPlayResponse.MISSING_STREAMS && !legacy) {
                    requestVideo(video, request, legacy = true)
                } else {
                    onStreams(page, outcome, response?.data) {
                        response?.message?.takeUnless(TextUtils::isEmpty)
                            ?: page.getString(R.string.playback_request_failed)
                    }
                }
            }
        )
        val quality = state.requestedQuality
        val fnval = FnvalGenerator.INSTANCE.getFnval(quality)
        val fourk = FnvalGenerator.INSTANCE.getFourk(quality)
        if (legacy) {
            network.getVideoPlayInfo(aid, video.bvid, cid, quality.code, fnval, fourk, answer)
        } else {
            network.getVideoPlayInfoWbi(aid, video.bvid, cid, quality.code, fnval, fourk, answer)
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
        val requested = RequestedVideo(state)

        fun play() = network.getLiveUrl(room.aid, state.liveQuality, state.liveUrlAnswer())
        network.getLiveRoom(
            room.aid,
            state.answer<BaseResponse<LiveRoomModel>>(
                requested::sameVideo,
                failed = { _, _ -> play() },
                done = { page, response ->
                    val info = response?.data
                    if (info != null && room.title.isNullOrEmpty()) room.title = info.title
                    if (info == null || info.status == 1) play() else page.showLiveOffAir()
                }
            )
        )
    }

    private fun toastInApp(error: Throwable?) {
        val activity = state.context as? MainActivity ?: return
        if (activity.isFinishing) return
        VideoActionPresenter.toast(activity, RequestMessages.error(activity, error))
    }
}
