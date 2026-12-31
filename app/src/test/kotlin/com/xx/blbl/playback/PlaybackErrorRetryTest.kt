package com.xx.blbl.playback

import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlaybackException
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.network.response.BaseResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

/** Pressing play on a failure that happened after the video had loaded. */
class PlaybackErrorRetryTest : PageTest() {
    private fun failure(code: Int) = PlaybackException("test", null, code)

    private fun crash(code: Int) {
        fake.error = mock(ExoPlaybackException::class.java)
        fake.each { onPlayerError(failure(code)) }
    }

    @Test
    fun playAfterLoadedVideoFailureReloadsStreamsFromFailurePosition() {
        start()
        fake.position = 42_000
        val before = asked("getVideoPlayInfoWbi").size
        val sources = calls(player, "setMediaSource").size
        crash(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED)
        assertTrue(page.recovery.failed)
        assertNotNull(errors().last())

        buttons.onPlay()

        assertFalse(page.recovery.failed)
        assertNull("clears the failure message", errors().last())
        assertEquals("asks for a fresh address", before + 1, asked("getVideoPlayInfoWbi").size)
        answer(
            "getVideoPlayInfoWbi",
            json<BaseResponse<PlayInfoModel>>(
                """{"code":0,"data":{"quality":80,"timelength":600000,
                    "dash":{"video":[${track(80, "avc1.640032", "https://v/avc")}],
                    "audio":[${track(30280, "mp4a.40.2", "https://a/192")}]}}}"""
            )
        )
        idle(100)
        assertEquals(
            "replaces the broken stream",
            sources + 1,
            calls(player, "setMediaSource").size
        )
        assertTrue(
            "keeps playing from where it stopped",
            calls(player, "seekTo").any { it.single() == 42_000L }
        )
    }

    @Test
    fun playDoesNotReloadALoadedVideoWhenThePlayerHasNoError() {
        start()
        val before = asked("getVideoPlayInfoWbi").size
        page.showPlaybackRequestError("请求太频繁")
        buttons.onPlay()
        assertEquals("an old stream is still usable", before, asked("getVideoPlayInfoWbi").size)
        assertEquals("请求太频繁", errors().last())
    }

    @Test
    fun playAfterLiveStoppedAsksForALiveStreamAgain() {
        startLive()
        fake.ready()
        fake.error = mock(ExoPlaybackException::class.java)
        repeat(13) { fake.each { onPlayerError(failure(1000)) } }
        assertTrue(page.recovery.failed)
        assertEquals(0, asked("getLiveUrl").size)

        buttons.onPlay()

        assertFalse(page.recovery.failed)
        assertNull(errors().last())
        assertEquals("asks the live server again", 1, asked("getLiveUrl").size)
    }
}
