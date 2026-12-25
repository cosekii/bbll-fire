package com.xx.blbl.playback

import android.annotation.SuppressLint
import com.xx.blbl.model.player.WatchingTotalNumberModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.PlayerInfoDataWrapper
import com.xx.blbl.ui.playback.PlaybackFragment

/** What the player asks for once it has the streams: details, subtitles, viewers, choices. */
internal class VideoDetails(private val state: PlaybackCoordinator) {
    private val network get() = state.network()

    /** The video that the last choice was made in. */
    private var interactiveVideo: VideoModel? = null

    fun load() {
        val video = state.video ?: return
        val requested = RequestedVideo(state)
        network.getVideoDetail(
            video.aid,
            video.bvid,
            state.answer<BaseResponse<VideoDetailModel>>(
                requested::sameVideo,
                failed = { page, _ -> page.showRelatedButton(false) },
                done = { page, response -> onDetails(page, video, response?.data) }
            )
        )
        network.getPlayerInfoWbi(
            video.aid,
            video.bvid,
            video.cid,
            state.answer<BaseResponse<PlayerInfoDataWrapper>>(requested::samePart) { _, response ->
                onPlayerInfo(video, requested, response)
            }
        )
        network.getWatchingNumber(
            video.aid,
            video.bvid,
            video.cid,
            state.answer<BaseResponse<WatchingTotalNumberModel>>(
                requested::samePart
            ) { page, response ->
                response?.data?.total?.let {
                    state.watching = it
                    page.showDetails()
                }
            }
        )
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

    private fun onPlayerInfo(
        video: VideoModel,
        requested: RequestedVideo,
        response: BaseResponse<PlayerInfoDataWrapper>?
    ) {
        response?.data?.let { resumeLastPart(it.lastPlayCid) }
        // The last watched part has just been started, and asks for itself.
        if (!requested.samePart()) return
        showPlayerInfo(video, response?.data)
        if (response?.code == 0) return
        network.getPlayerInfo(
            video.aid,
            video.bvid,
            video.cid,
            state.answer<BaseResponse<PlayerInfoDataWrapper>>(requested::samePart) { _, fallback ->
                showPlayerInfo(video, fallback?.data)
            }
        )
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
        val answer = InteractionCallback(state, video)
        network.getInteractionVideoInfo(video.aid, video.bvid, story, state.lastChoice, answer)
    }
}
