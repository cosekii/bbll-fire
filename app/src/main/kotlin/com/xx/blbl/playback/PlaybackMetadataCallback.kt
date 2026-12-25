package com.xx.blbl.playback

import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.model.dm.DmModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.PlaybackLog
import com.xx.blbl.network.chat.WebSocketEcho
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.ChatRoomWrapper
import com.xx.blbl.ui.playback.PlaybackFragment

/**
 * Connects to the chat of a live room. The name and the unused number are for PlaybackFragment,
 * which is still Java.
 */
class PlaybackMetadataCallback(
    private val state: PlaybackCoordinator,
    video: VideoModel,
    @Suppress("UNUSED_PARAMETER") number: Int
) : NetResultCallback<BaseResponse<ChatRoomWrapper>> {
    private val room = video.aid
    private val generation = state.page?.liveChatGeneration() ?: -1

    override fun onFailure(error: Throwable?) {
        state.openPage?.liveChatLost(generation, room)
    }

    override fun onResponse(value: BaseResponse<ChatRoomWrapper>?) {
        val page = state.openPage?.takeIf { it.acceptsLiveChat(generation, room) } ?: return
        PlaybackLog.print("live chat code=${value?.code ?: "none"}")
        val chat = value?.data ?: return
        val host = chat.host_list?.firstOrNull() ?: return
        if (chat.token.isNullOrEmpty()) return
        state.liveChat?.release()
        val address = "wss://${host.host}:${host.wss_port}/sub"
        state.liveChat =
            WebSocketEcho.build(address, chat.token, room, state.settings.userId).also {
                it.setOnDmListener { line -> show(page, line) }
                it.setOnLost { page.liveChatLost(generation, room) }
            }
    }

    /** The socket calls from its own thread. */
    private fun show(page: PlaybackFragment, line: DmModel) = page.playbackHandler.post {
        val player = page.playerView
        if (player == null || !page.acceptsLiveChat(generation, room)) return@post
        line.progress = (player.currentDmTimeMs + SHOW_AFTER_MS).toInt()
        player.addOneDm(
            DanmakuItemData(
                System.currentTimeMillis(),
                line.progress.toLong(),
                line.content,
                danmakuMode(line.mode),
                25,
                line.color,
                0,
                DanmakuItemData.DANMAKU_STYLE_NONE,
                0,
                null,
                0
            )
        )
    }

    private companion object {
        const val SHOW_AFTER_MS = 500
    }
}
