package com.xx.blbl.playback

import android.app.ActivityManager
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import com.xx.blbl.ui.playback.MediaSources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/**
 * On a link barely fast enough, resuming on two seconds of video stalled again and again. A video
 * waits longer after a stall,
 * and still starts on one second.
 */
class RebufferTest : PageTest() {
    /** Without this Robolectric reports no memory, so the buffer is full from the start. */
    @Before
    fun memory() {
        val info = ActivityManager.MemoryInfo().apply { totalMem = 2L shl 30 }
        shadowOf(app.getSystemService(ActivityManager::class.java)).setMemoryInfo(info)
    }

    private fun starts(bufferedMs: Long, rebuffering: Boolean): Boolean {
        if (players.isEmpty()) start()
        val control = MediaSources(app, state).loadControl()
        control.onPrepared(PlayerId.UNSET)
        return control.shouldStartPlayback(
            LoadControl.Parameters(
                PlayerId.UNSET,
                Timeline.EMPTY,
                MediaSource.MediaPeriodId(Any()),
                0,
                bufferedMs * 1000,
                1f,
                true,
                rebuffering,
                C.TIME_UNSET
            )
        )
    }

    /** Whether fifteen seconds of waiting with this much buffered was taken for the decoder. */
    private fun blamesDecoder(bufferedMs: Long): Boolean {
        start()
        fake.state = Player.STATE_BUFFERING
        fake.playWhenReady = true
        fake.buffered = bufferedMs
        repeat(30) { page.recovery.watchDecoder() }
        return page.recovery.failed
    }

    @Test
    fun videoStartsOnOneSecondAndResumesOnFifteen() {
        assertTrue("opening and seeking are as fast as before", starts(1_000, false))
        assertFalse("two seconds runs dry again", starts(2_000, true))
        assertFalse(starts(14_900, true))
        assertTrue(starts(15_000, true))
    }

    @Test
    fun liveStillResumesOnTwo() {
        start()
        state.kind = MediaKind.LIVE
        assertTrue(starts(2_000, true))
    }

    @Test
    fun waitingForTheNetworkIsNotAStuckDecoder() {
        assertFalse(blamesDecoder(14_900))
    }

    @Test
    fun aFullBufferThatStandsStillIsAStuckDecoder() {
        assertTrue(blamesDecoder(60_000))
    }
}
