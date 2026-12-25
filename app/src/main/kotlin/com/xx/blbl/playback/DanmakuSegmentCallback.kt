package com.xx.blbl.playback

import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.model.proto.Dm
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.DanmakuItem
import com.xx.blbl.network.NetResultCallback

/** Shows one segment of danmaku, or the old complete list when the segment fails. */
class DanmakuSegmentCallback(private val state: PlaybackCoordinator, video: VideoModel) :
    NetResultCallback<Dm.DmSegMobileReply> {
    private val cid = video.cid
    private val firstSegment = state.f12277U == 1

    override fun onFailure(error: Throwable?) {
        if (state.page?.isPlaybackActive != true || state.video?.cid != cid) return
        val requested = RequestedVideo(state)
        state.network().getDm(
            cid,
            state.answer<List<DanmakuItem>>(requested::sameCid) { page, lines ->
                lines?.let { page.e0(DanmakuBridge.convert(it), true) }
            }
        )
        state.f12315y0 = true
    }

    override fun onResponse(value: Dm.DmSegMobileReply?) {
        if (value == null || state.video?.cid != cid) return
        val page = state.page ?: return
        val filtered = state.f12294h0 in 1..10
        val lines = value.elemsList
            .filter { !filtered || it.weight >= state.f12294h0 }
            .map(::item)
        page.e0(lines, firstSegment)
    }

    private fun item(line: Dm.DanmakuElem): DanmakuItemData {
        val colorful = state.f12295i0 && line.colorful == Dm.DmColorfulType.VipGradualColor
        return DanmakuItemData(
            line.id,
            line.progress.toLong(),
            line.content,
            danmakuMode(line.mode),
            line.fontsize,
            line.color,
            0,
            DanmakuItemData.DANMAKU_STYLE_NONE,
            if (colorful) 1 else 0,
            null,
            0
        )
    }
}

/** Bottom and top lines stay where they are; everything else scrolls. */
internal fun danmakuMode(mode: Int) = when (mode) {
    DanmakuItemData.DANMAKU_MODE_CENTER_BOTTOM, DanmakuItemData.DANMAKU_MODE_CENTER_TOP -> mode
    else -> DanmakuItemData.DANMAKU_MODE_ROLLING
}
