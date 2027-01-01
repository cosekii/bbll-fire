package com.xx.blbl.ui.playback

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.content.getSystemService
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import com.xx.blbl.network.PlaybackLog
import com.xx.blbl.playback.DashVideoExtractor
import com.xx.blbl.playback.MediaHosts
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.playback.MediaRetries
import com.xx.blbl.playback.ParallelRangeDataSource
import com.xx.blbl.playback.PlaybackCoordinator
import com.xx.blbl.playback.RewindableSource
import java.net.CookieHandler

/** Builds the player and what it plays. */
@OptIn(UnstableApi::class)
internal class MediaSources(private val context: Context, private val state: PlaybackCoordinator) {
    fun player(): ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(plain()))
        .setLoadControl(loadControl())
        .setSeekParameters(NEAR_KEYFRAME)
        .setSeekBackIncrementMs(state.seekSeconds * 1000L)
        .setSeekForwardIncrementMs(state.seekSeconds * 1000L)
        .setAudioAttributes(MOVIE_SOUND, true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    fun live(url: String): MediaSource = source(url, DefaultMediaSourceFactory(plain()))

    /** Separate files for picture and sound. */
    fun dash(videoUrl: String, audioUrl: String?): MediaSource {
        MediaHosts.remember(state.mirrors(videoUrl))
        val video = dashTrack(videoUrl, VIDEO_CONNECTIONS)
        if (audioUrl.isNullOrEmpty()) return rewindable(video)
        return rewindable(MergingMediaSource(video, dashTrack(audioUrl, AUDIO_CONNECTIONS)))
    }

    @Suppress("DEPRECATION")
    fun segments(urls: List<String>): MediaSource {
        val sources = urls.map {
            val factory = DefaultMediaSourceFactory(ranged(it, VIDEO_CONNECTIONS))
            rewindable(source(it, retrying(factory)))
        }
        return androidx.media3.exoplayer.source.ConcatenatingMediaSource(*sources.toTypedArray())
    }

    private fun dashTrack(url: String, connections: Int) = source(
        url,
        retrying(
            DefaultMediaSourceFactory(ranged(url, connections), DashVideoExtractor.FACTORY)
        )
    )

    private fun rewindable(source: MediaSource) = RewindableSource(source, bufferBytes())

    private fun retrying(factory: MediaSource.Factory) =
        factory.setLoadErrorHandlingPolicy(MediaRetries)

    private fun source(url: String, factory: MediaSource.Factory) =
        factory.createMediaSource(MediaItem.fromUri(url))

    private fun plain() = DefaultDataSource.Factory(context, http())

    /** Video on demand only: a live stream has no end, so it cannot be split into ranges. */
    private fun ranged(url: String, connections: Int): DataSource.Factory =
        ParallelRangeDataSource.factory(state.mirrors(url), connections, http())

    private fun http(): DefaultHttpDataSource.Factory {
        val live = state.kind == MediaKind.LIVE
        val site = if (live) "https://live.bilibili.com/" else "https://www.bilibili.com/"
        val video = state.video
        val page = if (live) {
            video?.redirect_url?.ifEmpty { null }
        } else {
            video?.bvid?.ifEmpty { null }?.let { "${site}video/$it" }
        }
        val headers = mapOf("Origin" to site, "Referer" to (page ?: site))
        val agent = state.network().currentUA
        val cookies = if (CookieHandler.getDefault() == null) "none" else "handler"
        PlaybackLog.print("cdn request headers=$headers cookie=$cookies ua=$agent")
        return DefaultHttpDataSource.Factory()
            .setUserAgent(agent)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(headers)
    }

    /**
     * Up to five minutes ahead within 1/32 of the TV's memory. With 128 MB of buffer, Android
     * killed the app during 4K on a TV with 1.7 GB.
     */
    private fun bufferBytes(): Int {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService<ActivityManager>()?.getMemoryInfo(memory)
        val heap = Runtime.getRuntime().maxMemory()
        return minOf(128L shl 20, memory.totalMem / 32, heap / 3).toInt()
    }

    internal fun loadControl(): DefaultLoadControl {
        val live = state.kind == MediaKind.LIVE
        val kept = if (live) 0 else RewindableSource.KEPT_MS
        val resume = if (live) LIVE_RESUME_MS else VIDEO_RESUME_MS
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(300_000, 300_000, 1_000, resume)
            .setTargetBufferBytes(bufferBytes())
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(kept, kept > 0)
            .build()
    }

    companion object {
        /**
         * A seek may land on a keyframe up to 2.5 s away: the TV takes 0.35 s to decode each
         * second of 4K60 in between. The range is under the 5 s step, so a step always moves.
         */
        val NEAR_KEYFRAME = SeekParameters(2_500_000, 2_500_000)

        private val MOVIE_SOUND = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        /**
         * Buffered before playing on after a stall. On a link barely fast enough two seconds of
         * video ran dry again at once. `watchDecoder` counts from this on.
         */
        const val VIDEO_RESUME_MS = 15_000
        private const val LIVE_RESUME_MS = 2_000

        private const val VIDEO_CONNECTIONS = 8
        private const val AUDIO_CONNECTIONS = 2
    }
}
