package com.xx.blbl.ui.view.exoplayer

import android.os.Handler
import android.os.Looper
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.doAnswer

/** Auto-hide of the controls during playback on a fake clock. */
class PlayerControllerTimeoutTest : PlayerViewTest() {
    /** ExoPlayer tells listeners after play() returns, on the main looper. */
    private fun resumeReportsLikePlayer() {
        val main = Handler(Looper.getMainLooper())
        doAnswer {
            fake.playWhenReady = true
            main.post {
                fake.each { onIsPlayingChanged(true) }
                fake.each { onPlaybackStateChanged(fake.state) }
            }
            null
        }.`when`(fake.player).play()
    }

    private fun pauseHiddenControls() {
        play()
        view.showController()
        idle(500)
        fake.playWhenReady = false
        fake.each { onIsPlayingChanged(false) }
        view.hideController()
        idle(1000)
        assertFalse(view.appController.isVisible)
    }

    @Test
    fun okOnHiddenPausedBarResumesAndStillAutoHides() {
        pauseHiddenControls()
        resumeReportsLikePlayer()
        press(KEYCODE_DPAD_CENTER)
        assertTrue(fake.playWhenReady)
        idle(20_000)
        assertFalse(
            "controls must hide after resuming with OK on a hidden bar",
            view.appController.isVisible
        )
    }

    @Test
    fun resumeReportedBeforeShowAnimationEndsStillAutoHides() {
        pauseHiddenControls()
        view.showController()
        fake.playWhenReady = true
        fake.each { onIsPlayingChanged(true) }
        idle(20_000)
        assertFalse(
            "controls must hide when resume lands inside the show animation",
            view.appController.isVisible
        )
    }

    @Test
    fun resumedControlsDoNotStayForFiftySecondsOfPlayback() {
        pauseHiddenControls()
        resumeReportsLikePlayer()
        press(KEYCODE_DPAD_CENTER)
        idle(28_000)
        fake.position = 88_000
        assertFalse("still shown after 28s of playback", view.appController.isVisible)
        idle(22_000)
        assertFalse("still shown after 50s of playback", view.appController.isVisible)
    }

    @Test
    fun showWhilePlayingHidesNormallyAndPauseStaysShown() {
        play()
        view.showController()
        idle(10_000)
        assertFalse(view.appController.isVisible)
        view.showController()
        fake.playWhenReady = false
        fake.each { onIsPlayingChanged(false) }
        idle(20_000)
        assertTrue(view.appController.isVisible)
    }
}
