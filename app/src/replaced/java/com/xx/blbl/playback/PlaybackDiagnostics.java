package com.xx.blbl.playback;

import android.net.Uri;

import androidx.annotation.OptIn;
import androidx.media3.common.Format;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.DecoderReuseEvaluation;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.source.LoadEventInfo;
import androidx.media3.exoplayer.source.MediaLoadData;

import com.xx.blbl.network.PlaybackLog;

import java.io.IOException;
import java.util.List;

/** Logs which layer failed: CDN HTTP status, transport, or decoder. */
@OptIn(markerClass = UnstableApi.class)
public final class PlaybackDiagnostics implements AnalyticsListener {
    @Override
    public void onLoadCompleted(EventTime time, LoadEventInfo load, MediaLoadData data) {
        List<String> status = load.responseHeaders.get(null);
        PlaybackLog.print("load ok host=" + load.uri.getHost() + " status=" + status
                + " bytes=" + load.bytesLoaded + " ms=" + load.loadDurationMs);
    }

    @Override
    public void onLoadError(
            EventTime time, LoadEventInfo load, MediaLoadData data, IOException error, boolean canceled) {
        PlaybackLog.print("load error canceled=" + canceled + " " + describe(error, load.uri));
    }

    @Override
    public void onPlayerError(EventTime time, PlaybackException error) {
        PlaybackLog.print("player error " + error.getErrorCodeName() + " "
                + describe(error.getCause(), null));
    }

    @Override
    public void onVideoInputFormatChanged(
            EventTime time, Format format, DecoderReuseEvaluation evaluation) {
        PlaybackLog.print("video format codecs=" + format.codecs + " " + format.width + "x"
                + format.height + " fps=" + format.frameRate + " mime=" + format.sampleMimeType
                + " color=" + format.colorInfo);
    }

    @Override
    public void onAudioInputFormatChanged(
            EventTime time, Format format, DecoderReuseEvaluation evaluation) {
        PlaybackLog.print("audio format codecs=" + format.codecs + " mime=" + format.sampleMimeType
                + " " + format.sampleRate + "Hz channels=" + format.channelCount);
    }

    @Override
    public void onAudioDecoderInitialized(
            EventTime time, String decoder, long initializedMs, long durationMs) {
        PlaybackLog.print("audio decoder=" + decoder);
    }

    @Override
    public void onVideoDecoderInitialized(
            EventTime time, String decoder, long initializedMs, long durationMs) {
        PlaybackLog.print("video decoder=" + decoder);
    }

    @Override
    public void onRenderedFirstFrame(EventTime time, Object output, long renderTimeMs) {
        PlaybackLog.print("first frame position=" + time.currentPlaybackPositionMs);
    }

    @Override
    public void onPlaybackStateChanged(EventTime time, int state) {
        PlaybackLog.print("state=" + (state == Player.STATE_BUFFERING ? "buffering"
                : state == Player.STATE_READY ? "ready" : state == Player.STATE_ENDED ? "ended" : "idle")
                + " position=" + time.currentPlaybackPositionMs
                + " bufferedMs=" + time.totalBufferedDurationMs);
    }

    @Override
    public void onDroppedVideoFrames(EventTime time, int count, long elapsedMs) {
        PlaybackLog.print("dropped frames=" + count + " in ms=" + elapsedMs);
    }

    private static String describe(Throwable error, Uri fallback) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpDataSource.InvalidResponseCodeException) {
                HttpDataSource.InvalidResponseCodeException http =
                        (HttpDataSource.InvalidResponseCodeException) cause;
                return "http=" + http.responseCode + " " + request(http.dataSpec)
                        + " server=" + http.headerFields.get("Server");
            }
        }
        return "host=" + (fallback == null ? null : fallback.getHost()) + " cause="
                + (error == null ? null : error.getClass().getName());
    }

    /** The signed URL carries the account id, so only the host and byte range are printed. */
    private static String request(DataSpec spec) {
        return "host=" + spec.uri.getHost() + " position=" + spec.position + " length="
                + (spec.length < 0 ? "unset" : String.valueOf(spec.length));
    }
}
