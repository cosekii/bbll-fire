package com.xx.blbl.playback

import android.os.Bundle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlaybackException
import com.xx.blbl.R
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.network.response.BaseResponse
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

/** Self-recovery from playback interruptions. */
class PlaybackSelfRecoveryTest : PageTest() {
    private fun failure(code: Int) = PlaybackException("test", null, code)

    private fun crash(code: Int) {
        fake.error = mock(ExoPlaybackException::class.java)
        fake.each { onPlayerError(failure(code)) }
    }

    @Test
    fun reconnectsForThreeMinutesAndPlaysWhenNetworkReturns() {
        start()
        fake.position = 42_000
        val failedLoad = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        val timedOut = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        val preparedAtStart = calls(player, "prepare").size
        val requestedAtStart = asked("getVideoPlayInfoWbi").size
        repeat(60) {
            crash(if (it % 2 == 0) failedLoad else timedOut)
            idle(3000)
        }
        assertEquals(text(R.string.playback_reconnecting), errors().last())
        assertFalse(page.recovery.failed)
        assertEquals(preparedAtStart + 60, calls(player, "prepare").size)

        // The network comes back for the next in-place prepare, without pressing play.
        fake.error = null
        fake.ready()
        assertNull(errors().last())
        assertFalse(page.recovery.failed)
        assertTrue(player.playWhenReady)
        assertEquals(requestedAtStart, asked("getVideoPlayInfoWbi").size)
        assertEquals(42_000L, player.currentPosition)
    }

    @Test
    fun retriesTheAddressRequestForThreeMinutesUntilItPlays() {
        open()
        val offline = listOf(
            SocketTimeoutException(),
            SocketException("offline"),
            UnknownHostException("offline")
        )
        repeat(60) { round ->
            assertEquals("before failure ${round + 1}", round + 1, askedQualityCount())
            fail("getVideoPlayInfoWbi", offline[round % offline.size])
            idle(3000)
        }
        assertEquals(text(R.string.playback_reconnecting), errors().last())
        assertFalse(page.recovery.failed)
        assertEquals(61, askedQualityCount())

        // The network comes back and the pending retry's next answer starts playback.
        answer(
            "getVideoPlayInfoWbi",
            json<BaseResponse<PlayInfoModel>>(
                """{"code":0,"data":{"quality":80,"timelength":600000,
                    "dash":{"video":[${track(80, "avc1.640032", "https://v/avc")}],
                    "audio":[${track(30280, "mp4a.40.2", "https://a/192")}]}}}"""
            )
        )
        idle(100)
        fake.ready()
        assertTrue(page.loaded())
        assertEquals(1, calls(player, "setMediaSource").size)
        assertNull(errors().last())
        assertFalse(page.recovery.failed)
        idle(60_000)
        assertEquals(61, askedQualityCount())
    }

    private fun askedQualityCount() = asked("getVideoPlayInfoWbi").size

    @Test
    fun playRetriesWhenDecoderStallRunsOutOfCodecs() {
        Decoders.add("video/hevc")
        Decoders.add("video/avc")
        val both = listOf(track(80, "hev1.1", "https://v/hevc"), track(80, "avc1", "https://v/avc"))
        start(playInfo(video = both))
        fake.state = Player.STATE_BUFFERING
        fake.buffered = 10_000
        idle(11_000)
        assertEquals(VideoCodecEnum.AVC, state.playingVideoCodec)
        idle(11_000)
        assertEquals(text(R.string.decoder_stuck), errors().last())
        assertTrue(page.recovery.failed)

        fake.position = 42_000
        val requests = asked("getVideoPlayInfoWbi").size
        val sources = calls(player, "setMediaSource").size
        buttons.onPlay()
        assertEquals(requests + 1, asked("getVideoPlayInfoWbi").size)
        assertNull(errors().last())
        assertFalse(page.recovery.failed)

        answer(
            "getVideoPlayInfoWbi",
            json<BaseResponse<PlayInfoModel>>(
                """{"code":0,"data":{"quality":80,"timelength":600000,
                    "dash":{"video":[${both.joinToString()}],"audio":[${track(
                    30280,
                    "mp4a.40.2",
                    "https://a/192"
                )}]}}}"""
            )
        )
        idle(100)
        assertEquals(sources + 1, calls(player, "setMediaSource").size)
        assertTrue(calls(player, "seekTo").any { it.single() == 42_000L })
    }

    private fun askedQuality() = asked("getVideoPlayInfoWbi").last()[3]

    @Test
    fun failedQualitySwitchKeepsPlayingQualityForLaterReloads() {
        start(playInfo(quality = 80, more = ""","accept_quality":[80,64]"""))
        fake.position = 7000
        panel.onVideoQualityChange(1)
        assertEquals(64, askedQuality())
        assertEquals(VideoQuality.Q720P, state.requestedQuality)

        fail("getVideoPlayInfoWbi", IOException())
        assertEquals(text(R.string.playback_request_failed), errors().last())
        assertEquals(VideoQuality.Q1080P, state.requestedQuality)
        assertEquals(VideoQuality.Q1080P, state.videoQuality)

        state.loadCurrentMedia()
        assertEquals(80, askedQuality())
    }

    @Test
    fun timedOutQualitySwitchRetriesThePlayingQuality() {
        start(playInfo(quality = 80, more = ""","accept_quality":[80,64]"""))
        panel.onVideoQualityChange(1)
        assertEquals(64, askedQuality())
        val before = asked("getVideoPlayInfoWbi").size

        fail("getVideoPlayInfoWbi", SocketTimeoutException())
        assertEquals(text(R.string.playback_reconnecting), errors().last())
        idle(3000)
        assertTrue(asked("getVideoPlayInfoWbi").size > before)
        assertEquals(80, askedQuality())
    }

    @Test
    fun qualityRestoreSkipsLiveUnknownAndUnstarted() {
        open()
        page.showPlaybackRequestError("还没开始")
        assertEquals(app.getString(R.string.press_play_to_retry, "还没开始"), errors().last())

        startLive()
        page.showPlaybackRequestError("请求太频繁")
        assertEquals("请求太频繁", errors().last())

        open()
        state.onPlayInfo(playInfo(quality = 999))
        fake.ready()
        val videoBefore = state.videoQuality
        val requestedBefore = state.requestedQuality
        page.showPlaybackRequestError("请求太频繁")
        assertEquals(videoBefore, state.videoQuality)
        assertEquals(requestedBefore, state.requestedQuality)
    }

    @Test
    fun playsFromStartWhenTheResumePositionIsPastTheEnd() {
        open(
            Bundle().apply {
                putSerializable("model", video(more = ""","progress":700000"""))
            }
        )
        assertEquals(700_000L, state.startPosition)
        state.onPlayInfo(playInfo())
        fake.ready()
        assertEquals(0L, state.startPosition)
        assertTrue(calls(player, "seekTo").isEmpty())

        open(
            Bundle().apply {
                putSerializable("model", video())
                putLong("progress", 600_000)
            }
        )
        state.onPlayInfo(playInfo())
        fake.ready()
        assertTrue(calls(player, "seekTo").isEmpty())

        open()
        state.startPosition = 900_000
        state.resume = true
        state.onPlayInfo(playInfo())
        fake.ready()
        assertFalse(state.resume)
        assertEquals(0L, state.startPosition)
        assertTrue(calls(player, "seekTo").isEmpty())
    }

    @Test
    fun keepsTheStartPositionWhenItFitsOrTheLengthIsUnknown() {
        start(playInfo(), position = 7000)
        assertTrue(calls(player, "seekTo").any { it.single() == 7000L })

        open()
        state.startPosition = 5000
        state.onPlayInfo(
            json(
                """{"quality":80,"timelength":0,"dash":{
                    "video":[${track(80, "avc1.640032", "https://v/avc")}],
                    "audio":[${track(30280, "mp4a.40.2", "https://a/192")}]}}"""
            )
        )
        fake.ready()
        assertTrue(calls(player, "seekTo").any { it.single() == 5000L })
    }

    @Test
    fun cancelsAPendingReconnectWhenStoppingTheVideo() {
        start()
        val offline = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        crash(offline)
        val prepared = calls(player, "prepare").size
        page.stopVideo()
        idle(10_000)
        assertEquals(prepared, calls(player, "prepare").size)
    }
}
