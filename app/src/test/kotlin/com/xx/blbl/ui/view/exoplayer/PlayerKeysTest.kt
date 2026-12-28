package com.xx.blbl.ui.view.exoplayer

import android.view.KeyEvent.ACTION_UP
import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
import android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
import android.view.KeyEvent.KEYCODE_MEDIA_PLAY
import android.view.KeyEvent.KEYCODE_MEDIA_REWIND
import android.view.KeyEvent.KEYCODE_MENU
import android.view.KeyEvent.KEYCODE_VOLUME_UP
import androidx.media3.common.C
import androidx.media3.common.Player
import com.xx.blbl.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

/** The remote on the player view. */
class PlayerKeysTest : PlayerViewTest() {
    private fun showControls() {
        press(KEYCODE_DPAD_UP)
        idle(500)
        assertTrue(controls.isShown)
    }

    @Test
    fun okShowsTheControlsAndPauses() {
        play()
        assertFalse(controls.isShown)
        press(KEYCODE_DPAD_CENTER)
        assertTrue(controls.isShown)
        assertFalse(fake.playWhenReady)
        idle(500)
        assertEquals(R.id.button_play, focusedId())
        press(KEYCODE_DPAD_CENTER)
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun upShowsTheControlsOnly() {
        play()
        showControls()
        assertTrue(fake.playWhenReady)
        assertEquals(R.id.button_play, focusedId())
    }

    @Test
    fun walksThroughTheButtonsAndTheTimeBar() {
        play()
        showControls()
        press(KEYCODE_DPAD_LEFT)
        assertEquals(R.id.button_play, focusedId())
        press(KEYCODE_DPAD_RIGHT)
        assertEquals(R.id.button_previous, focusedId())
        press(KEYCODE_DPAD_RIGHT)
        assertEquals(R.id.button_next, focusedId())
        press(KEYCODE_DPAD_UP)
        assertEquals(R.id.exo_progress, focusedId())
        press(KEYCODE_DPAD_UP)
        assertEquals(R.id.exo_progress, focusedId())
        press(KEYCODE_DPAD_DOWN)
        assertEquals(R.id.button_next, focusedId())
        view.showHideNextPrevious(false)
        press(KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN)
        assertEquals(R.id.button_play, focusedId())
    }

    @Test
    fun aKeyOnTheTimeBarMovesTheVideo() {
        play()
        view.setSeekSecond(15)
        showControls()
        press(KEYCODE_DPAD_UP)
        down(KEYCODE_DPAD_RIGHT)
        up(KEYCODE_DPAD_RIGHT)
        press(KEYCODE_DPAD_CENTER)
        idle(1500)
        assertEquals(75_000L, fake.position)
    }

    @Test
    fun downOpensRelatedVideos() {
        play()
        view.showHideRelatedButton(true)
        showControls()
        press(KEYCODE_DPAD_DOWN)
        verify(buttons).onButtonClick(3)
        view.appController.relatedShortcut = false
        press(KEYCODE_DPAD_DOWN)
        view.appController.relatedShortcut = true
        view.showHideLiveSettingButton(true)
        press(KEYCODE_DPAD_DOWN)
        view.showHideLiveSettingButton(false)
        view.showHideRelatedButton(false)
        press(KEYCODE_DPAD_DOWN)
        verify(buttons).onButtonClick(3)
    }

    @Test
    fun quickPressesAddUpToOneSeek() {
        play()
        press(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_RIGHT)
        assertEquals("+20 秒", textOf(R.id.seek_moved))
        assertEquals("01:20 / 10:00", textOf(R.id.seek_time))
        assertFalse(controls.isShown)
        assertEquals(60_000L, fake.position)
        idle(420)
        assertEquals(80_000L, fake.position)
        verify(fake.player, times(1)).seekTo(80_000)
        assertTrue(shows(R.id.seek_moved))
        idle(1200)
        assertFalse(shows(R.id.seek_moved))
        verify(fake.player, times(1)).seekTo(80_000)
    }

    @Test
    fun turningBackCountsFromZero() {
        play()
        press(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_LEFT)
        assertEquals("−10 秒", textOf(R.id.seek_moved))
        assertEquals("01:00 / 10:00", textOf(R.id.seek_time))
        press(*IntArray(5) { KEYCODE_DPAD_LEFT })
        assertEquals("−01:00", textOf(R.id.seek_moved))
        press(KEYCODE_DPAD_LEFT)
        idle(500)
        assertEquals(0L, fake.position)
    }

    @Test
    fun aHeldKeySpeedsUpAndStopsAtTheEnd() {
        play(540_000)
        fake.duration = 6_000_000
        down(KEYCODE_DPAD_RIGHT)
        down(KEYCODE_DPAD_RIGHT, 20)
        assertEquals("+25 秒", textOf(R.id.seek_moved))
        repeat(200) { down(KEYCODE_DPAD_RIGHT, 50) }
        up(KEYCODE_DPAD_RIGHT)
        idle(500)
        assertEquals(6_000_000L, fake.position)
    }

    @Test
    fun anotherKeyFinishesTheSeekAtOnce() {
        play()
        press(KEYCODE_DPAD_RIGHT)
        press(KEYCODE_DPAD_UP)
        assertEquals(70_000L, fake.position)
        assertTrue(controls.isShown)
    }

    @Test
    fun aLiveStreamCannotBeSought() {
        play()
        fake.duration = C.TIME_UNSET
        press(KEYCODE_DPAD_RIGHT, KEYCODE_MEDIA_REWIND)
        idle(500)
        verify(fake.player, never()).seekTo(org.mockito.ArgumentMatchers.anyLong())
        assertFalse(shows(R.id.seek_moved))
    }

    @Test
    fun mediaKeysSkipByTheChosenStep() {
        play()
        view.setSeekSecond(30)
        press(KEYCODE_MEDIA_FAST_FORWARD)
        idle(1500)
        assertEquals(90_000L, fake.position)
        showControls()
        press(KEYCODE_MEDIA_REWIND)
        idle(500)
        assertEquals(60_000L, fake.position)
    }

    @Test
    fun mediaKeysPlayAndPause() {
        play()
        press(KEYCODE_MEDIA_PAUSE)
        assertFalse(fake.playWhenReady)
        press(KEYCODE_MEDIA_PLAY)
        assertTrue(fake.playWhenReady)
        verify(buttons, never()).onPlay()
        fake.items = 0
        press(KEYCODE_MEDIA_PLAY)
        verify(buttons).onPlay()
        assertFalse(down(KEYCODE_VOLUME_UP))
    }

    @Test
    fun playWithoutAVideoAsksForOne() {
        view.requestFocus()
        press(KEYCODE_DPAD_CENTER)
        verify(buttons).onPlay()
    }

    @Test
    fun menuOpensTheSettingsAndBackLeavesThem() {
        play()
        press(KEYCODE_MENU)
        idle(400)
        assertTrue(settings.isShown)
        press(KEYCODE_DPAD_RIGHT)
        idle(500)
        assertEquals(60_000L, fake.position)
        down(KEYCODE_BACK)
        assertTrue(up(KEYCODE_BACK))
        idle(400)
        assertFalse(settings.isShown)
        assertFalse(up(KEYCODE_BACK))
    }

    @Test
    fun backEndsASeekAndStays() {
        play()
        view.setSeekSecond(15)
        press(KEYCODE_DPAD_RIGHT)
        assertTrue(down(KEYCODE_BACK))
        assertTrue(up(KEYCODE_BACK))
        idle(1500)
        assertEquals(75_000L, fake.position)
        assertFalse(down(KEYCODE_BACK))
        assertFalse(up(KEYCODE_BACK))
    }

    @Test
    fun aHeldBackKeyClosesOnePageOnly() {
        play()
        view.showHideSettingView(true)
        settings.showPlaybackSpeed()
        down(KEYCODE_BACK)
        repeat(5) { down(KEYCODE_BACK, it + 1) }
        up(KEYCODE_BACK)
        idle(400)
        assertTrue(settings.isShown)
        assertTrue(view.dismissSettingsOnBack())
        idle(400)
        assertFalse(settings.isShown)
        assertFalse(view.dismissSettingsOnBack())
    }

    @Test
    fun keysOfAnAdvertisementGoToThePlayer() {
        play()
        `when`(fake.player.isPlayingAd).thenReturn(true)
        press(KEYCODE_DPAD_RIGHT)
        idle(500)
        assertEquals(60_000L, fake.position)
    }

    @Test
    fun controlsLeaveWhilePlayingAndStayWhilePaused() {
        play()
        showControls()
        idle(8000)
        assertFalse(controls.isShown)
        press(KEYCODE_DPAD_CENTER)
        fake.each { onIsPlayingChanged(false) }
        idle(20_000)
        assertTrue(controls.isShown)
        press(KEYCODE_DPAD_CENTER)
        fake.each { onIsPlayingChanged(true) }
        idle(8000)
        assertFalse(controls.isShown)
        showControls()
        fake.state = Player.STATE_ENDED
        fake.each { onPlaybackStateChanged(Player.STATE_ENDED) }
        idle(20_000)
        assertTrue(controls.isShown)
    }
}
