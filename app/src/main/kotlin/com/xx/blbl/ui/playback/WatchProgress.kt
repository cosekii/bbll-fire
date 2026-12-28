package com.xx.blbl.ui.playback

import android.util.Log
import androidx.media3.exoplayer.ExoPlayer
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.ContinueWatching
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.playback.NEARLY_FINISHED_MS
import com.xx.blbl.ui.screen.ScreenEvents

/** Bilibili reports a video watched to its end as -1 second. */
private const val FINISHED_MS = -1000L

/** Remembers how far a video was watched: on the TV, on its card and in the account. */
internal class WatchProgress(private val page: PlaybackFragment) {
    fun save() {
        val state = page.coordinator
        val video = state.video
        val player = page.player
        if (video != null && player != null && page.loaded()) {
            val left = player.duration - player.currentPosition
            val finished = player.duration > 0 && left <= NEARLY_FINISHED_MS
            val progress = if (finished) FINISHED_MS else player.currentPosition + 1
            keep(player)
            val episode = state.seriesEpisodes?.getOrNull(state.shownEpisode)
            if (state.kind == MediaKind.SERIES && episode != null) {
                ScreenEvents.post("playEpisode|${video.epid}|$progress|${episode.title}")
            } else if (state.kind == MediaKind.VIDEO) {
                ScreenEvents.post("playUgc|${video.aid}|${video.cid}|$progress")
            }
        }
        heartbeat(2)
    }

    fun keep(player: ExoPlayer) {
        if (page.coordinator.kind == MediaKind.LIVE) return
        ContinueWatching.save(page.coordinator.video, player.currentPosition + 1, player.duration)
    }

    /** Tells the account the position: 0 plays on, 2 paused, 3 started. */
    fun heartbeat(action: Int) {
        val state = page.coordinator
        val player = page.player ?: return
        val video = state.video ?: return
        if (!page.loaded() || state.kind == MediaKind.LIVE) return
        state.network().playHeartbeat(
            video,
            state.settings.userId,
            player.currentPosition / 1000,
            action,
            state.openedAt,
            state.seriesType,
            object : NetResultCallback<BaseResponse<String>> {
                override fun onFailure(error: Throwable?) {
                    Log.d("BBLL", "Heartbeat failed", error)
                }

                override fun onResponse(value: BaseResponse<String>?) = Unit
            }
        )
    }
}
