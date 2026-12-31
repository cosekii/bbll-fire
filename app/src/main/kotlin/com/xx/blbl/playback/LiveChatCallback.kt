package com.xx.blbl.playback

import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.model.dm.DmModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.PlaybackLog
import com.xx.blbl.network.chat.WebSocketEcho
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.ChatRoomWrapper
import com.xx.blbl.network.response.SuperChatModel
import com.xx.blbl.network.shownMode
import com.xx.blbl.platform.Blocked
import com.xx.blbl.ui.playback.PlaybackFragment

/** Connects to the chat of a live room. */
class LiveChatCallback(private val state: PlaybackCoordinator, video: VideoModel) :
    NetResultCallback<BaseResponse<ChatRoomWrapper>> {
    private val room = video.aid
    private val generation = state.page?.liveChatGeneration() ?: -1

    /** Many lines come in one moment, and the engine skips an id that it has seen. */
    private var nextId = System.currentTimeMillis()

    override fun onFailure(error: Throwable?) {
        state.openPage?.liveChatLost(generation, room)
    }

    override fun onResponse(value: BaseResponse<ChatRoomWrapper>?) {
        val page = state.openPage?.takeIf { it.acceptsLiveChat(generation, room) } ?: return
        PlaybackLog.print("live chat code=${value?.code ?: "none"}")
        if (value != null && value.code != 0) {
            page.liveChatLost(generation, room)
            return
        }
        val chat = value?.data ?: return
        val host = chat.host_list?.firstOrNull() ?: return
        val token = chat.token?.ifEmpty { null } ?: return
        state.liveChat?.release()
        val address = "wss://${host.host}:${host.wss_port}/sub"
        state.liveChat =
            WebSocketEcho().apply {
                onDmListener = WebSocketEcho.DmListener { line -> show(page, line) }
                onSuperChat = { item -> superChat(page, item) }
                onSuperChatDelete = { ids -> superChatDelete(page, ids) }
                onLost = Runnable { page.liveChatLost(generation, room) }
                run(address, token, room, state.settings.userId)
            }
    }

    /** The socket calls from its own thread. */
    private fun show(page: PlaybackFragment, line: DmModel) = page.playbackHandler.post {
        val player = page.playerView
        if (player == null || !page.acceptsLiveChat(generation, room)) return@post
        if (Blocked.hasAny(line.content, state.blockedDanmaku)) return@post
        line.progress = (player.currentDmTimeMs + SHOW_AFTER_MS).toInt()
        player.addOneDm(
            DanmakuItemData(
                nextId++,
                line.progress.toLong(),
                line.content,
                shownMode(line.mode),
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

    private fun superChat(page: PlaybackFragment, item: SuperChatModel) =
        page.playbackHandler.post {
            if (page.acceptsLiveChat(generation, room)) page.chat.superChat(item)
        }

    private fun superChatDelete(page: PlaybackFragment, ids: List<Long>) =
        page.playbackHandler.post {
            if (page.acceptsLiveChat(generation, room)) page.chat.superChatDelete(ids)
        }

    private companion object {
        const val SHOW_AFTER_MS = 500
    }
}
