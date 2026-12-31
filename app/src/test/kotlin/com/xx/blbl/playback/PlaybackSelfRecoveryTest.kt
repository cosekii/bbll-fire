package com.xx.blbl.playback

import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlaybackException
import com.xx.blbl.R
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
