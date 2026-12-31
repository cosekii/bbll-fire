package com.xx.blbl.ui.playback

import androidx.core.view.isVisible
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import com.xx.blbl.playback.MediaKind

/** Player events of the playback page. */
internal class PlaybackListener(private val page: PlaybackFragment) : Player.Listener {
    override fun onIsPlayingChanged(playing: Boolean) {
        val view = page.playerView ?: return
        view.keepScreenOn = playing
        if (playing && page.isPlaybackActive) {
            page.danmaku.flush()
            view.startDm()
            view.seekDmTo(page.player?.currentPosition ?: 0)
        } else {
            view.pauseDm()
        }
        page.views?.showClock(!playing)
        page.progress.heartbeat(if (playing) 3 else 2)
    }

    override fun onPlaybackStateChanged(state: Int) {
        if (state == Player.STATE_READY) {
            page.ended = false
            page.recovery.onReady()
        } else if (state == Player.STATE_ENDED && !page.ended) {
            page.ended = true
            if (page.recovery.rejoinLive()) return
            page.player?.let(page.progress::keep)
            if (page.sleep.onEnded()) return
            if (page.views?.related?.isVisible != true) page.coordinator.playNext(false)
            if (page.coordinator.interactive) page.interaction?.askAtEnd()
        }
    }

    override fun onTracksChanged(tracks: Tracks) {
        if (tracks.isEmpty) return
        page.recovery.onTracks()
        page.loader.onTracks()
    }

    override fun onPlayerError(error: PlaybackException) = page.recovery.onError(error)

    override fun onPlaybackParametersChanged(parameters: PlaybackParameters) {
        // Live only speeds up to catch up; the next video does not.
        if (page.coordinator.kind == MediaKind.LIVE && parameters.speed != 1f) return
        if (!page.coordinator.speedChangesAudio(parameters.speed)) return
        // A reused audio output keeps timing Dolby by the previous speed.
        page.suspendPlayer()
        page.restoreVisibleSource()
    }

    override fun onVideoSizeChanged(size: VideoSize) {
        page.interaction?.setVideoViewport(size.width, size.height)
    }
}
