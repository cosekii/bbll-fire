package com.xx.blbl.ui.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.view.isVisible
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
import androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED
import androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
import androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
import androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED
import androidx.media3.common.PlaybackException.ERROR_CODE_DRM_UNSPECIFIED
import androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
import androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
import androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
import androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED
import androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import com.xx.blbl.R
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.playback.loadLiveStreams
import com.xx.blbl.ui.view.exoplayer.PlayerUiLogic
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.UnknownHostException

/** Gets a video going again after a failure, or says what is wrong with it. */
@OptIn(UnstableApi::class)
internal class PlaybackRecovery(private val page: PlaybackFragment) {
    private val state get() = page.coordinator
    private val handler get() = page.playbackHandler
    private val live get() = state.kind == MediaKind.LIVE

    /** Nothing more happens until someone presses play. */
    var failed = false
        private set

    private val stall = StallWatch()
    private var stallShown = false
    private var liveTries = 0
    private var reconnectTries = 0
    private var startTries = 0
    private var decoderStuck = false
    private var addressRenewedAt = -RENEW_ADDRESS_EVERY_MS
    private var decoderLostAt = -DECODER_AGAIN_EVERY_MS
    private var caughtUpAt = -CATCH_UP_EVERY_MS

    private val reconnect = Runnable { page.player?.run { if (playerError != null) prepare() } }

    private val restart = Runnable { if (page.isOpen) state.reload() }

    /** Some decoders take a stream that is too large for them and never return a picture. */
    private val liveStuck = Runnable {
        val waiting = page.player?.playbackState == Player.STATE_BUFFERING
        if (page.isPlaybackActive && live && waiting) lowerLiveQuality()
    }

    /** Forgets the failures of the video before. */
    fun reset(newVideo: Boolean = true) {
        handler.removeCallbacks(restart)
        handler.removeCallbacks(reconnect)
        failed = false
        reconnectTries = 0
        startTries = 0
        decoderStuck = false
        stallShown = false
        stall.reset()
        if (newVideo) decoderLostAt = -DECODER_AGAIN_EVERY_MS
    }

    fun onReady() {
        liveTries = 0
        reconnectTries = 0
        startTries = 0
        decoderStuck = false
        handler.removeCallbacks(liveStuck)
        page.showError(null)
    }

    fun onTracks() {
        if (live) again(liveStuck, 8000)
    }

    /** Goes on from the same position once the network is back or the address is renewed. */
    fun onError(error: PlaybackException) {
        val now = SystemClock.elapsedRealtime()
        failed = false
        decoderStuck = false
        when {
            error.errorCode == ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> {
                if (reconnectTries >= RECONNECT_TRIES) {
                    failed = true
                    page.showError(message(error))
                } else {
                    reconnectTries++
                    page.showError(page.getString(R.string.playback_reconnecting))
                    again(reconnect, RECONNECT_AFTER_MS)
                }
            }

            live -> if (error.errorCode in TOO_MUCH) lowerLiveQuality() else rejoinLive()

            // Bilibili's media addresses expire, for example during a long pause.
            error.errorCode == ERROR_CODE_IO_BAD_HTTP_STATUS &&
                now - addressRenewedAt > RENEW_ADDRESS_EVERY_MS -> {
                addressRenewedAt = now
                state.startPosition = page.player?.currentPosition ?: 0
                state.loadCurrentMedia()
            }

            // Android takes decoders away for other apps, and its decoder process can crash.
            error.errorCode in DECODER_LOST && now - decoderLostAt > DECODER_AGAIN_EVERY_MS -> {
                decoderLostAt = now
                again(reconnect, DECODER_AGAIN_AFTER_MS)
            }

            !pictureFailed(error) || !changeCodec() -> {
                failed = true
                page.showError(message(error))
            }
        }
    }

    /** What to do about it, and the code for a report. Pressing play tries again. */
    private fun message(error: PlaybackException): String {
        val advice = when {
            pictureFailed(error) -> R.string.decoder_stuck
            error.errorCode in LOADING -> R.string.playback_not_loading
            error.errorCode in DECODING_AND_SOUND -> R.string.sound_failed
            else -> R.string.playback_interrupted
        }
        return page.getString(R.string.playback_failed, page.getString(advice), error.errorCode)
    }

    private fun pictureFailed(error: PlaybackException) =
        MimeTypes.isVideo((error as? ExoPlaybackException)?.rendererFormat?.sampleMimeType) &&
            error.errorCode in DECODING

    /** Not every device decodes every codec it lists; Bilibili offers most videos in three. */
    private fun changeCodec(): Boolean {
        if (!state.tryNextVideoCodec()) return false
        page.toast("画面放不出来，已换一种编码")
        page.loader.changeTracks()
        return true
    }

    /** Rooms stream up to 4K as their original quality, which small devices cannot decode. */
    private fun lowerLiveQuality() {
        val lower = PlayerUiLogic.lowerLiveQuality(state.liveQualities, state.liveQuality)
        if (lower == null) return showRequestError(page.getString(R.string.live_too_large))
        page.toast("这个画质放不出来，换成${lower.desc}")
        askLive(lower.qn)
    }

    fun askLive(quality: Int) {
        state.liveQuality = quality
        state.loadLiveStreams()
    }

    /** A live stream stops when its server or the streamer reconnects. Tries for two minutes. */
    fun rejoinLive(): Boolean {
        if (!live) return false
        val more = liveTries < LIVE_TRIES
        failed = !more
        page.showError(
            page.getString(if (more) R.string.live_reconnecting else R.string.live_stopped)
        )
        handler.removeCallbacks(restart)
        if (more) handler.postDelayed(restart, if (liveTries++ == 0) 0 else REJOIN_AFTER_MS)
        return more
    }

    /** After a pause or a slow network the picture stays behind the chat, which is not delayed. */
    fun followLive(player: ExoPlayer) {
        if (!live) return
        val behind = player.totalBufferedDuration
        val now = SystemClock.elapsedRealtime()
        if (behind > FAR_BEHIND_MS && now - caughtUpAt >= CATCH_UP_EVERY_MS) {
            caughtUpAt = now
            askLive(state.liveQuality)
        } else if (behind > BEHIND_MS) {
            player.setPlaybackSpeed(1.05f)
        } else if (behind <= NEAR_MS) {
            // Faster than live runs out of video and stops every few seconds.
            player.setPlaybackSpeed(1f)
        }
    }

    fun showLiveOffAir() {
        showRequestError(page.getString(R.string.live_off_air))
        if (liveTries == 0 || liveTries >= LIVE_TRIES) return
        liveTries++
        again(restart, REJOIN_AFTER_MS)
    }

    fun retryStart(failure: Throwable?): Boolean {
        restorePlayingQuality()
        val offline = failure is SocketException ||
            failure is UnknownHostException ||
            failure is InterruptedIOException
        if (!offline || startTries >= START_TRIES) return false
        startTries++
        page.views?.progress?.isVisible = false
        page.showError(page.getString(R.string.playback_reconnecting))
        again(restart, RECONNECT_AFTER_MS)
        return true
    }

    /** A quality switch that failed leaves the old quality playing; do not ask for it again. */
    private fun restorePlayingQuality() {
        if (live || !page.loaded()) return
        val playing = VideoQuality.entries.find { it.code == state.playInfo?.quality } ?: return
        state.videoQuality = playing
        state.requestedQuality = playing
    }

    fun showRequestError(message: String) {
        restorePlayingQuality()
        page.views?.progress?.isVisible = false
        failed = true
        val shown = if (page.loaded()) {
            message
        } else {
            page.getString(R.string.press_play_to_retry, message.replace("，请稍后重试", ""))
        }
        page.showError(shown)
    }

    fun retry() {
        val player = page.player
        if (!failed || (page.loaded() && player?.playerError == null && !decoderStuck)) return
        failed = false
        decoderStuck = false
        reconnectTries = 0
        startTries = 0
        handler.removeCallbacks(restart)
        handler.removeCallbacks(reconnect)
        page.showError(null)
        if (!page.loaded()) {
            state.reload()
        } else if (live) {
            state.loadLiveStreams()
        } else {
            state.startPosition = player?.currentPosition ?: 0
            state.loadCurrentMedia()
        }
    }

    /** A TV whose audio output hangs keeps saying "playing" while the picture stands still. */
    fun watchStall(position: Long) {
        val stuck = stall.stuck(position)
        if (stuck == stallShown) return
        stallShown = stuck
        page.showError(if (stuck) page.getString(R.string.playback_stuck) else null)
    }

    /** Some decoders take a stream and stop returning pictures, without an error. */
    fun watchDecoder() {
        val player = page.player ?: return
        val waiting = player.playWhenReady &&
            player.playbackState == Player.STATE_BUFFERING &&
            !live &&
            player.totalBufferedDuration >= 10_000
        if (!waiting || !stall.stuck(player.currentPosition)) return
        stall.reset()
        if (!changeCodec()) {
            decoderStuck = true
            failed = true
            page.showError(page.getString(R.string.decoder_stuck))
        }
    }

    private fun again(action: Runnable, delay: Long) {
        handler.removeCallbacks(action)
        handler.postDelayed(action, delay)
    }

    private companion object {
        const val RECONNECT_AFTER_MS = 3000L
        const val RECONNECT_TRIES = 10
        const val START_TRIES = 12
        const val REJOIN_AFTER_MS = 10_000L
        const val RENEW_ADDRESS_EVERY_MS = 60_000L
        const val DECODER_AGAIN_AFTER_MS = 1000L
        const val DECODER_AGAIN_EVERY_MS = 60_000L
        const val LIVE_TRIES = 12

        const val CATCH_UP_EVERY_MS = 60_000L
        const val FAR_BEHIND_MS = 30_000
        const val BEHIND_MS = 12_000
        const val NEAR_MS = 6000

        val TOO_MUCH = setOf(
            ERROR_CODE_DECODER_INIT_FAILED,
            ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        )
        val LOADING = ERROR_CODE_IO_UNSPECIFIED until
            ERROR_CODE_PARSING_CONTAINER_MALFORMED
        val DECODER_LOST =
            setOf(ERROR_CODE_DECODING_FAILED, ERROR_CODE_DECODING_RESOURCES_RECLAIMED)
        val DECODING = ERROR_CODE_DECODER_INIT_FAILED..ERROR_CODE_DECODING_RESOURCES_RECLAIMED
        val DECODING_AND_SOUND = ERROR_CODE_DECODER_INIT_FAILED until
            ERROR_CODE_DRM_UNSPECIFIED
    }
}
