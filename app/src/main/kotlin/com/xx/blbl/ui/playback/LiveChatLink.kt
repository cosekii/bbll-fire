package com.xx.blbl.ui.playback

import com.xx.blbl.playback.LiveChatCallback
import com.xx.blbl.playback.MediaKind

/** Keeps the chat of a live room connected while the room is on the screen. */
internal class LiveChatLink(private val page: PlaybackFragment) {
    private val state get() = page.coordinator

    var generation = 0L
        private set

    fun accepts(generation: Long, room: Long) =
        generation == this.generation && canRun() && state.video?.aid == room

    private fun canRun() = page.isPlaybackActive && state.kind == MediaKind.LIVE

    fun close() {
        generation++
        state.liveChat?.release()
        state.liveChat = null
    }

    fun request() {
        val room = state.video
        if (!canRun() || room == null) return
        close()
        state.network().getLiveChatRoomUrl(room.aid, LiveChatCallback(state, room))
    }

    /** Called on any thread. A closed or replaced chat has another generation. */
    fun lost(generation: Long, room: Long) {
        page.playbackHandler.postDelayed(
            { if (accepts(generation, room)) request() },
            5000
        )
    }
}
