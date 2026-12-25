package com.xx.blbl.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import com.xx.blbl.network.PlaybackLog
import java.io.IOException

/** Logs which layer failed: CDN HTTP status, transport, or decoder. */
@OptIn(UnstableApi::class)
class PlaybackDiagnostics : AnalyticsListener {
    override fun onLoadCompleted(time: EventTime, load: LoadEventInfo, data: MediaLoadData) {
        // Java's HTTP client keeps the status line under null.
        val headers: Map<out String?, List<String>> = load.responseHeaders
        PlaybackLog.print(
            "load ok host=${load.uri.host} status=${headers[null]} bytes=${load.bytesLoaded} " +
                "ms=${load.loadDurationMs}"
        )
    }

    override fun onLoadError(
        time: EventTime,
        load: LoadEventInfo,
        data: MediaLoadData,
        error: IOException,
        canceled: Boolean
    ) = PlaybackLog.print("load error canceled=$canceled ${describe(error, load.uri)}")

    override fun onPlayerError(time: EventTime, error: PlaybackException) =
        PlaybackLog.print("player error ${error.errorCodeName} ${describe(error.cause, null)}")

    override fun onVideoInputFormatChanged(
        time: EventTime,
        format: Format,
        evaluation: DecoderReuseEvaluation?
    ) = PlaybackLog.print(
        "video format codecs=${format.codecs} ${format.width}x${format.height} " +
            "fps=${format.frameRate} mime=${format.sampleMimeType} color=${format.colorInfo}"
    )

    override fun onAudioInputFormatChanged(
        time: EventTime,
        format: Format,
        evaluation: DecoderReuseEvaluation?
    ) = PlaybackLog.print(
        "audio format codecs=${format.codecs} mime=${format.sampleMimeType} " +
            "${format.sampleRate}Hz channels=${format.channelCount}"
    )

    override fun onAudioDecoderInitialized(
        time: EventTime,
        decoder: String,
        initializedMs: Long,
        durationMs: Long
    ) = PlaybackLog.print("audio decoder=$decoder")

    override fun onVideoDecoderInitialized(
        time: EventTime,
        decoder: String,
        initializedMs: Long,
        durationMs: Long
    ) = PlaybackLog.print("video decoder=$decoder")

    override fun onRenderedFirstFrame(time: EventTime, output: Any, renderTimeMs: Long) =
        PlaybackLog.print("first frame position=${time.currentPlaybackPositionMs}")

    override fun onPlaybackStateChanged(time: EventTime, state: Int) {
        val name = when (state) {
            Player.STATE_BUFFERING -> "buffering"
            Player.STATE_READY -> "ready"
            Player.STATE_ENDED -> "ended"
            else -> "idle"
        }
        PlaybackLog.print(
            "state=$name position=${time.currentPlaybackPositionMs} " +
                "bufferedMs=${time.totalBufferedDurationMs}"
        )
    }

    override fun onDroppedVideoFrames(time: EventTime, count: Int, elapsedMs: Long) =
        PlaybackLog.print("dropped frames=$count in ms=$elapsedMs")

    /** The signed URL carries the account id, so only the host and byte range are printed. */
    private fun describe(error: Throwable?, uri: Uri?): String {
        val http = generateSequence(error) { it.cause }
            .firstNotNullOfOrNull { it as? InvalidResponseCodeException }
            ?: return "host=${uri?.host} cause=${error?.javaClass?.name}"
        val spec = http.dataSpec
        val length = if (spec.length < 0) "unset" else spec.length
        return "http=${http.responseCode} host=${spec.uri.host} position=${spec.position} " +
            "length=$length server=${http.headerFields["Server"]}"
    }
}
