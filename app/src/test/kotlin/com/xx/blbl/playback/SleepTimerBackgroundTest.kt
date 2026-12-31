package com.xx.blbl.playback

import com.xx.blbl.ui.playback.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowToast

/** Sleep timer expiring while the playback page is not in the foreground. */
class SleepTimerBackgroundTest : PageTest() {
    private var now = 1_000_000L

    private fun fakeClock() {
        now = 1_000_000L
        page.sleep.clock = { now }
    }

    @Test
    fun expiryAfterHomeOnlyCancelsTimerWithoutLeavingAndReturnsNormally() {
        start()
        fakeClock()
        page.sleep.select(15)
        home()
        assertNull(page.player)
        assertFalse(page.isPlaybackActive)
        ShadowToast.reset()

        now += 14 * 60_000L
        page.sleep.tick()
        assertNull("no warning toast while on home", lastToast())
        assertEquals(15, page.sleep.minutes)

        now += 60_000L
        idle(2_000)
        page.sleep.tick()
        assertEquals(0, page.sleep.minutes)
        assertEquals("", page.sleep.status)
        assertFalse("background expiry must not set exiting", page.exiting)
        assertTrue("page stays open in background", page.isOpen)
        assertNull("no toast in background", lastToast())

        comeBack()
        idle()
        assertTrue(page.isPlaybackActive)
        assertTrue("playback resumes after coming back", fake.playWhenReady)
        activity.back()
        idle()
        assertFalse("one back press leaves after returning", page.isOpen)
    }

    @Test
    fun expiryWhileCoveredByAnotherPageOnlyCancelsTimer() {
        start()
        fakeClock()
        page.sleep.select(15)
        hide(true)
        assertTrue(page.isHidden)
        assertFalse(page.isPlaybackActive)
        ShadowToast.reset()

        now += 14 * 60_000L
        page.sleep.tick()
        assertNull(lastToast())
        assertEquals(15, page.sleep.minutes)

        now += 60_000L
        page.sleep.tick()
        assertEquals(0, page.sleep.minutes)
        assertFalse(page.exiting)
        assertTrue(page.isOpen)
        assertNull(lastToast())

        hide(false)
        idle()
        assertTrue(page.isPlaybackActive)
        assertTrue(page.player != null)
    }

    @Test
    fun episodeEndInBackgroundOnlyCancelsEpisodeTimer() {
        start()
        fakeClock()
        page.sleep.select(SleepTimer.EPISODE)
        hide(true)
        assertFalse(page.isPlaybackActive)
        assertFalse(page.sleep.onEnded())
        assertEquals(0, page.sleep.minutes)
        assertFalse(page.exiting)
        assertTrue(page.isOpen)
        hide(false)
        idle()
        assertTrue(page.isPlaybackActive)
    }
}
