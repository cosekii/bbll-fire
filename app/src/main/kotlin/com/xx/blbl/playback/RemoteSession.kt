package com.xx.blbl.playback

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util

/** Lets Alexa and Bluetooth remotes control the player for as long as it exists. */
class RemoteSession(
    context: Context,
    private val player: Player,
    private val next: Runnable,
    private val previous: Runnable,
    private val retry: Runnable
) : MediaSession.Callback(),
    Player.Listener {
    private val session = MediaSession(context, "BBLLFire")
    private var pausedAt = -1L
    private var title: String? = null
    private var owner: String? = null
    private var cover: String? = null
    private var duration = -1L

    init {
        // Required before Android 8.
        @Suppress("DEPRECATION")
        session.setFlags(
            MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
        )
        session.setCallback(this)
        player.addListener(this)
        update()
        session.isActive = true
    }

    fun release() {
        player.removeListener(this)
        session.release()
    }

    override fun onEvents(player: Player, events: Player.Events) {
        update()
        val lengthKnown = events.containsAny(
            Player.EVENT_TIMELINE_CHANGED,
            Player.EVENT_PLAYBACK_STATE_CHANGED
        )
        if (lengthKnown) publish()
    }

    /** What Alexa and the system show as playing. */
    fun describe(title: String?, owner: String?, cover: String?) {
        this.title = title
        this.owner = owner
        this.cover = cover
        duration = -1
        publish()
    }

    private fun publish() {
        // Live and unknown lengths are 0, which the system reads as no progress bar.
        val length = if (player.isCurrentMediaItemLive) 0 else player.duration.coerceAtLeast(0)
        if (length == duration) return
        duration = length
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, owner)
                .putString(MediaMetadata.METADATA_KEY_ART_URI, cover)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, length)
                .build()
        )
    }

    private fun update() {
        val seeking = if (player.isCurrentMediaItemSeekable) SEEKING else 0
        val speed = if (player.isPlaying) player.playbackParameters.speed else 0f
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(ALWAYS or seeking)
                .setState(state(), player.currentPosition, speed)
                .build()
        )
    }

    private fun state() = when {
        player.playerError != null -> PlaybackState.STATE_ERROR
        player.playbackState == Player.STATE_IDLE -> PlaybackState.STATE_NONE
        player.playbackState == Player.STATE_ENDED -> PlaybackState.STATE_STOPPED
        !player.playWhenReady -> PlaybackState.STATE_PAUSED
        player.playbackState == Player.STATE_BUFFERING -> PlaybackState.STATE_BUFFERING
        else -> PlaybackState.STATE_PLAYING
    }

    @OptIn(UnstableApi::class)
    override fun onPlay() {
        if (player.mediaItemCount == 0 || player.playerError != null) {
            retry.run()
        } else {
            Util.handlePlayButtonAction(player)
        }
    }

    override fun onPause() {
        if (player.playWhenReady) pausedAt = SystemClock.elapsedRealtime()
        player.pause()
    }

    /** Fire OS pauses the session itself just before Home hides the app. */
    fun justPaused() = pausedAt >= 0 && SystemClock.elapsedRealtime() - pausedAt < 500

    override fun onStop() = player.pause()

    override fun onSeekTo(position: Long) {
        if (!player.isCurrentMediaItemSeekable) return
        val end = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo(position.coerceIn(0, end))
    }

    override fun onFastForward() = onSeekTo(player.currentPosition + player.seekForwardIncrement)

    override fun onRewind() = onSeekTo(player.currentPosition - player.seekBackIncrement)

    override fun onSkipToNext() = next.run()

    override fun onSkipToPrevious() = previous.run()

    private companion object {
        const val ALWAYS = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS
        const val SEEKING = PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_FAST_FORWARD or
            PlaybackState.ACTION_REWIND
    }
}
