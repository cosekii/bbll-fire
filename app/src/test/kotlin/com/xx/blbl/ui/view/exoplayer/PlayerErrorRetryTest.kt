package com.xx.blbl.ui.view.exoplayer

import android.view.KeyEvent.KEYCODE_MEDIA_PLAY
import androidx.media3.exoplayer.ExoPlaybackException
import org.junit.Test
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify

/** Play and media-play keys on a player whose media item is still attached after an error. */
class PlayerErrorRetryTest : PlayerViewTest() {
    @Test
    fun playButtonRetriesInsteadOfPausingABrokenPlayer() {
        play()
        fake.error = mock(ExoPlaybackException::class.java)
        clearInvocations(fake.player, buttons)

        view.appController.dispatchPlayPause()

        verify(buttons).onPlay()
        verify(fake.player, never()).pause()
        verify(fake.player, never()).play()
        verify(fake.player, never()).prepare()
    }

    @Test
    fun mediaPlayRetriesInsteadOfPreparingOrPlayingABrokenPlayer() {
        play()
        fake.error = mock(ExoPlaybackException::class.java)
        clearInvocations(fake.player, buttons)

        press(KEYCODE_MEDIA_PLAY)

        verify(buttons).onPlay()
        verify(fake.player, never()).play()
        verify(fake.player, never()).prepare()
    }

    @Test
    fun aPlayerWithoutAnErrorStillPausesAndResumesNormally() {
        play()
        clearInvocations(fake.player, buttons)
        view.appController.dispatchPlayPause()
        verify(fake.player).pause()
        verify(buttons, never()).onPlay()
    }
}
