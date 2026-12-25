package com.xx.blbl.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.PrintStream
import java.util.Collections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackDiagnosticsTest {
    private val signed = Uri.parse("https://cdn/v.m4s?mid=123&sign=secret")
    private val time = EventTime(0, Timeline.EMPTY, 0, null, 0, Timeline.EMPTY, 0, null, 1500, 900)
    private val data = MediaLoadData(C.DATA_TYPE_MEDIA)

    private fun load(spec: DataSpec) = LoadEventInfo(
        1,
        spec,
        signed,
        // Java's HTTP client keeps the status line under null.
        Collections.singletonMap(null, listOf("HTTP/1.1 206")),
        0,
        40,
        5000
    )

    private fun printed(report: PlaybackDiagnostics.() -> Unit): String {
        val before = System.out
        val bytes = ByteArrayOutputStream()
        System.setOut(PrintStream(bytes))
        try {
            PlaybackDiagnostics().report()
        } finally {
            System.setOut(before)
        }
        val text = bytes.toString().trim()
        assertFalse("the address names the account", "secret" in text || "123" in text)
        return text.removePrefix("BBLLDiag ")
    }

    private fun refused(spec: DataSpec) = HttpDataSource.InvalidResponseCodeException(
        403,
        "Forbidden",
        null,
        mapOf("Server" to listOf("edge")),
        spec,
        ByteArray(0)
    )

    @Test
    fun saysWhichRequestFailed() {
        val spec = DataSpec(signed, 10, 20)
        assertEquals(
            "load ok host=cdn status=[HTTP/1.1 206] bytes=5000 ms=40",
            printed { onLoadCompleted(time, load(spec), data) }
        )
        val error = IOException("outer", refused(spec))
        assertEquals(
            "load error canceled=false http=403 host=cdn position=10 length=20 server=[edge]",
            printed { onLoadError(time, load(spec), data, error, false) }
        )
        assertEquals(
            "load error canceled=true host=cdn cause=java.io.IOException",
            printed { onLoadError(time, load(spec), data, IOException("secret"), true) }
        )
    }

    @Test
    fun saysWhyThePlayerStopped() {
        fun failure(cause: Throwable?) = PlaybackException("secret", cause, 2004)
        assertEquals(
            "player error ERROR_CODE_IO_BAD_HTTP_STATUS " +
                "http=403 host=cdn position=0 length=unset server=[edge]",
            printed { onPlayerError(time, failure(refused(DataSpec(signed)))) }
        )
        assertEquals(
            "player error ERROR_CODE_IO_BAD_HTTP_STATUS host=null cause=null",
            printed { onPlayerError(time, failure(null)) }
        )
    }

    @Test
    fun namesFormatsAndDecoders() {
        val video = Format.Builder().setCodecs("hvc1").setWidth(3840).setHeight(2160)
            .setFrameRate(60f).setSampleMimeType("video/hevc").build()
        assertEquals(
            "video format codecs=hvc1 3840x2160 fps=60.0 mime=video/hevc color=null",
            printed { onVideoInputFormatChanged(time, video, null) }
        )
        val audio = Format.Builder().setCodecs("mp4a").setSampleRate(48000).setChannelCount(2)
            .setSampleMimeType("audio/mp4a-latm").build()
        assertEquals(
            "audio format codecs=mp4a mime=audio/mp4a-latm 48000Hz channels=2",
            printed { onAudioInputFormatChanged(time, audio, null) }
        )
        assertEquals("audio decoder=a", printed { onAudioDecoderInitialized(time, "a", 1, 2) })
        assertEquals("video decoder=v", printed { onVideoDecoderInitialized(time, "v", 1, 2) })
    }

    @Test
    fun followsThePlayer() {
        assertEquals("first frame position=1500", printed { onRenderedFirstFrame(time, "", 1) })
        assertEquals("dropped frames=3 in ms=70", printed { onDroppedVideoFrames(time, 3, 70) })
        val states = mapOf(
            Player.STATE_IDLE to "idle",
            Player.STATE_BUFFERING to "buffering",
            Player.STATE_READY to "ready",
            Player.STATE_ENDED to "ended"
        )
        for ((state, name) in states) {
            assertEquals(
                "state=$name position=1500 bufferedMs=900",
                printed { onPlaybackStateChanged(time, state) }
            )
        }
    }
}
