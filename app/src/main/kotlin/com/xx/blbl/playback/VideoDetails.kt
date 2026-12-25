package com.xx.blbl.playback

import android.annotation.SuppressLint
import android.view.View
import com.xx.blbl.model.interaction.InteractionModel
import com.xx.blbl.model.player.WatchingTotalNumberModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.PlayerInfoDataWrapper
import com.xx.blbl.ui.playback.PlaybackFragment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive

/** What the player asks for once it has the streams: details, subtitles, viewers, choices. */
internal class VideoDetails(private val state: PlaybackCoordinator) {
    private val network get() = state.network()
    private val requests get() = state.requests

    /** The video that the last choice was made in. */
    private var interactiveVideo: VideoModel? = null

    fun load() {
        val video = state.video ?: return
        requests.start { page ->
            requests.ask<BaseResponse<VideoDetailModel>> {
                network.getVideoDetail(video.aid, video.bvid, it)
            }.onSuccess { onDetails(page, video, it?.data) }
                .onFailure { page.showRelatedButton(false) }
        }
        requests.start { loadPlayerInfo(video) }
        requests.start { page ->
            val answer = requests.ask<BaseResponse<WatchingTotalNumberModel>> {
                network.getWatchingNumber(video.aid, video.bvid, video.cid, it)
            }
            answer.getOrNull()?.data?.total?.let {
                state.watching = it
                page.showDetails()
            }
        }
    }

    private fun onDetails(page: PlaybackFragment, video: VideoModel, details: VideoDetailModel?) {
        details?.related?.let { related ->
            if (related.isNotEmpty()) showRelated(page, related)
            page.showRelatedButton(related.isNotEmpty())
        }
        val known = details?.view ?: return page.showRelatedButton(false)
        if (state.parts.isNullOrEmpty()) known.pages?.let { state.parts = it }
        if (!known.ugc_season?.sections.isNullOrEmpty()) state.collection = known.ugc_season
        // A video from a phone starts with nothing but its number.
        if (video.title.isNullOrEmpty()) video.title = known.title
        if (video.pic.isNullOrEmpty()) video.pic = known.pic
        video.owner = known.owner
        video.stat = known.stat
        video.pubdate = known.pubdate
        video.desc = known.desc
        page.updateEpisodeHeader()
        page.playerView?.setShowHideOwnerInfo(!known.owner?.mid.isNullOrEmpty())
    }

    @SuppressLint("NotifyDataSetChanged") // It is another list.
    private fun showRelated(page: PlaybackFragment, related: List<VideoModel>) {
        state.related = related
        val adapter = page.relatedAdapter ?: return
        adapter.f10350a.clear()
        adapter.f10350a.addAll(related)
        adapter.notifyDataSetChanged()
    }

    private suspend fun CoroutineScope.loadPlayerInfo(video: VideoModel) {
        val answer = requests.ask<BaseResponse<PlayerInfoDataWrapper>> {
            network.getPlayerInfoWbi(video.aid, video.bvid, video.cid, it)
        }
        val response = answer.getOrElse { return }
        response?.data?.let { resumeLastPart(it.lastPlayCid) }
        // The last watched part has just been started, and asks for itself.
        ensureActive()
        showPlayerInfo(video, response?.data)
        if (response?.code == 0) return
        requests.ask<BaseResponse<PlayerInfoDataWrapper>> {
            network.getPlayerInfo(video.aid, video.bvid, video.cid, it)
        }.onSuccess { showPlayerInfo(video, it?.data) }
    }

    private fun resumeLastPart(cid: Long) {
        // Episodes of a series can share one video number, so it may be another episode.
        if (state.kind != MediaKind.VIDEO || !state.resumeAnyPart) return
        state.resumeAnyPart = false
        if (cid == state.video?.cid) return
        val part = state.videoParts().firstOrNull { it.cid == cid } ?: return
        state.playEpisode(part)
        state.resume = true
        state.page?.toast("接着放上次看的分 P")
    }

    private fun showPlayerInfo(video: VideoModel, info: PlayerInfoDataWrapper?) {
        state.showSubtitles(info?.subtitle?.subtitles)
        val story = info?.interaction?.graph_version
        if (story.isNullOrEmpty()) return
        state.interactive = true
        state.page?.player?.seekTo(0)
        // A choice belongs to the video it was made in.
        if (interactiveVideo !== video) state.lastChoice = 0
        interactiveVideo = video
        requests.start { page ->
            val answer = requests.ask<BaseResponse<InteractionModel>> {
                network.getInteractionVideoInfo(
                    video.aid,
                    video.bvid,
                    story,
                    state.lastChoice,
                    it
                )
            }
            val interaction = answer.getOrNull()?.data ?: return@start
            page.interaction?.run {
                visibility = View.VISIBLE
                setCurrentCid(video.cid)
                setModel(interaction)
            }
        }
    }
}
