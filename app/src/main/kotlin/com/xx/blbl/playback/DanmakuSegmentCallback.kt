package com.xx.blbl.playback

import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.DanmakuItem
import com.xx.blbl.network.DanmakuSegment
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.platform.Blocked

/** Shows one segment of danmaku, or the old complete list when the segment fails. */
class DanmakuSegmentCallback(private val state: PlaybackCoordinator, video: VideoModel) :
    NetResultCallback<DanmakuSegment> {
    private val cid = video.cid
    private val firstSegment = state.danmakuSegment == 1

    override fun onFailure(error: Throwable?) {
        if (state.page?.isPlaybackActive != true || state.video?.cid != cid) return
        state.requests.start { page ->
            val lines = state.requests.ask<List<DanmakuItem>> { state.network().getDm(cid, it) }
            lines.getOrNull()?.let { page.showDanmaku(DanmakuBridge.convert(allowed(it)), true) }
        }
        state.danmakuComplete = true
    }

    override fun onResponse(value: DanmakuSegment?) {
        if (value == null || state.video?.cid != cid) return
        val page = state.page ?: return
        val filtered = state.danmakuWeight in 1..10
        val lines =
            allowed(value.lines).filter { !filtered || it.weight >= state.danmakuWeight }
        page.showDanmaku(DanmakuBridge.convert(lines, state.colorfulDanmaku), firstSegment)
    }

    private fun allowed(lines: List<DanmakuItem>) =
        lines.filterNot { Blocked.hasAny(it.content, state.blockedDanmaku) }
}
