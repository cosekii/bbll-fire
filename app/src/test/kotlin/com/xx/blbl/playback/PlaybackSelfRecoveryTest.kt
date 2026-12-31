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
import java.net.SocketTimeoutException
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
    fun stopsReconnectingWhenTheNetworkStaysDownUntilPlayIsPressed() {
        start()
        val offline = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        val preparedAtStart = calls(player, "prepare").size
        repeat(10) {
            crash(offline)
            idle(3000)
        }
        assertEquals(text(R.string.playback_reconnecting), errors().last())
        val afterTries = calls(player, "prepare").size
        assertEquals(preparedAtStart + 10, afterTries)

        // The tenth reconnect failed too.
        crash(offline)
        idle(3000)
        assertEquals(afterTries, calls(player, "prepare").size)
        val failed = app.getString(
            R.string.playback_failed,
            text(R.string.playback_not_loading),
            offline
        )
        assertEquals(failed, errors().last())
        assertTrue(page.recovery.failed)

        val requests = asked("getVideoPlayInfoWbi").size
        buttons.onPlay()
        assertEquals(requests + 1, asked("getVideoPlayInfoWbi").size)
        assertNull(errors().last())
        assertFalse(page.recovery.failed)
        crash(offline)
        assertEquals(text(R.string.playback_reconnecting), errors().last())
    }

    @Test
    fun stopsRetryingTheAddressRequestWhenTimeoutsNeverEnd() {
        open()
        repeat(12) {
            fail("getVideoPlayInfoWbi", SocketTimeoutException())
            idle(3000)
        }
        assertEquals(text(R.string.playback_reconnecting), errors().last())
        val tried = asked("getVideoPlayInfoWbi").size
        assertEquals(13, tried)

        fail("getVideoPlayInfoWbi", SocketTimeoutException())
        idle(60_000)
        assertEquals(tried, asked("getVideoPlayInfoWbi").size)
        val told = app.getString(
            R.string.press_play_to_retry,
            text(R.string.playback_request_failed).replace("，请稍后重试", "")
        )
        assertEquals(told, errors().last())
        assertTrue(page.recovery.failed)

        buttons.onPlay()
        assertEquals(tried + 1, asked("getVideoPlayInfoWbi").size)
        assertNull(errors().last())
        assertFalse(page.recovery.failed)
        fail("getVideoPlayInfoWbi", SocketTimeoutException())
        assertEquals(text(R.string.playback_reconnecting), errors().last())
    }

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
