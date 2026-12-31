package com.xx.blbl.ui.playback

import android.view.ViewGroup
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.SuperChatModel
import com.xx.blbl.network.response.SuperChatWrapper
import com.xx.blbl.playback.LiveChatCallback
import com.xx.blbl.playback.MediaKind

/** Keeps the chat of a live room connected while the room is on the screen. */
internal class LiveChatLink(private val page: PlaybackFragment) {
    private val state get() = page.coordinator
    private var overlay: SuperChatOverlay? = null

    var generation = 0L
        private set

    fun accepts(generation: Long, room: Long) =
        generation == this.generation && canRun() && state.video?.aid == room

    private fun canRun() = page.isPlaybackActive && state.kind == MediaKind.LIVE

    fun close() {
        generation++
        state.liveChat?.release()
        state.liveChat = null
        overlay?.clear()
        overlay = null
    }

    fun request() {
        val room = state.video
        if (!canRun() || room == null) return
        close()
        state.network().getLiveChatRoomUrl(room.aid, LiveChatCallback(state, room))
        state.network().getSuperChatList(room.aid, History(generation, room.aid))
        cards()
    }

    fun superChat(item: SuperChatModel) {
        cards()?.add(item)
    }

    fun superChatDelete(ids: List<Long>) {
        overlay?.remove(ids)
    }

    /** Called on any thread. A closed or replaced chat has another generation. */
    fun lost(generation: Long, room: Long) {
        page.playbackHandler.postDelayed(
            { if (accepts(generation, room)) request() },
            5000
        )
    }

    private fun cards(): SuperChatOverlay? {
        val container = page.views?.superChat ?: return null
        overlay?.let { return it }
        val lp = container.layoutParams as ViewGroup.MarginLayoutParams
        lp.topMargin = page.resources.getDimensionPixelSize(
            if (page.views?.debug?.isVisible == true) R.dimen.px224 else R.dimen.px56
        )
        container.layoutParams = lp
        return SuperChatOverlay(container) { page.playerView?.settings()?.dmEnable != false }
            .also { overlay = it }
    }

    private inner class History(private val generation: Long, private val room: Long) :
        NetResultCallback<BaseResponse<SuperChatWrapper>> {
        override fun onFailure(error: Throwable?) = Unit

        override fun onResponse(value: BaseResponse<SuperChatWrapper>?) {
            page.playbackHandler.post {
                if (value?.code == 0 && accepts(generation, room)) {
                    cards()?.addHistory(value.data?.list)
                }
            }
        }
    }
}
