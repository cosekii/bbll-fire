package com.xx.blbl.playback

import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import androidx.media3.common.FlagSet
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteSessionTest {
    private val player = mock(Player::class.java).also {
        `when`(it.playbackParameters).thenReturn(PlaybackParameters(1.5f))
        `when`(it.isCurrentMediaItemSeekable).thenReturn(true)
        `when`(it.mediaItemCount).thenReturn(1)
        `when`(it.playbackState).thenReturn(Player.STATE_READY)
        `when`(it.playWhenReady).thenReturn(true)
        `when`(it.duration).thenReturn(60_000)
        `when`(it.currentPosition).thenReturn(20_000)
        `when`(it.seekForwardIncrement).thenReturn(10_000)
        `when`(it.seekBackIncrement).thenReturn(30_000)
    }
    private val asked = mutableListOf<String>()
    private val sessions = mockConstruction(MediaSession::class.java)
    private val remote = RemoteSession(
        RuntimeEnvironment.getApplication(),
        player,
        { asked += "next" },
        { asked += "previous" },
        { asked += "retry" }
    )
    private val session = sessions.constructed().single()

    @After
    fun close() = sessions.close()

    private fun changed(vararg events: Int) =
        remote.onEvents(player, Player.Events(FlagSet.Builder().addAll(*events).build()))

    private fun state(): PlaybackState {
        val states = ArgumentCaptor.forClass(PlaybackState::class.java)
        verify(session, atLeastOnce()).setPlaybackState(states.capture())
        return states.value
    }

    private fun metadata(): List<MediaMetadata> {
        val all = ArgumentCaptor.forClass(MediaMetadata::class.java)
        verify(session, atLeastOnce()).setMetadata(all.capture())
        return all.allValues
    }

    @Test
    fun opensAndClosesTheSession() {
        verify(session).setCallback(remote)
        verify(session).isActive = true
        verify(player).addListener(remote)
        remote.release()
        verify(player).removeListener(remote)
        verify(session).release()
    }

    @Test
    fun reportsTheStateOfThePlayer() {
        fun reported(playing: Boolean = false): Int {
            `when`(player.isPlaying).thenReturn(playing)
            changed(Player.EVENT_IS_PLAYING_CHANGED)
            assertEquals(if (playing) 1.5f else 0f, state().playbackSpeed)
            assertEquals(20_000, state().position)
            return state().state
        }
        assertEquals(PlaybackState.STATE_PLAYING, reported(playing = true))
        `when`(player.playbackState).thenReturn(Player.STATE_BUFFERING)
        assertEquals(PlaybackState.STATE_BUFFERING, reported())
        `when`(player.playWhenReady).thenReturn(false)
        assertEquals(PlaybackState.STATE_PAUSED, reported())
        `when`(player.playbackState).thenReturn(Player.STATE_ENDED)
        assertEquals(PlaybackState.STATE_STOPPED, reported())
        `when`(player.playbackState).thenReturn(Player.STATE_IDLE)
        assertEquals(PlaybackState.STATE_NONE, reported())
        `when`(player.playerError).thenReturn(PlaybackException("", null, 1000))
        assertEquals(PlaybackState.STATE_ERROR, reported())
    }

    @Test
    fun offersSeekingOnlyWhereItWorks() {
        val seeking = PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_FAST_FORWARD or
            PlaybackState.ACTION_REWIND
        val always = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS
        assertEquals(always or seeking, state().actions)
        `when`(player.isCurrentMediaItemSeekable).thenReturn(false)
        changed(Player.EVENT_TIMELINE_CHANGED)
        assertEquals(always, state().actions)
        remote.onSeekTo(5)
        verify(player, never()).seekTo(anyLong())
    }

    @Test
    fun describesTheVideoOnceItsLengthIsKnown() {
        `when`(player.duration).thenReturn(Long.MIN_VALUE + 1)
        remote.describe("title", "owner", "https://cover")
        val first = metadata().single()
        assertEquals("title", first.getString(MediaMetadata.METADATA_KEY_TITLE))
        assertEquals("owner", first.getString(MediaMetadata.METADATA_KEY_ARTIST))
        assertEquals("https://cover", first.getString(MediaMetadata.METADATA_KEY_ART_URI))
        assertEquals(0, first.getLong(MediaMetadata.METADATA_KEY_DURATION))
        `when`(player.duration).thenReturn(60_000)
        changed(Player.EVENT_IS_PLAYING_CHANGED)
        assertEquals("other events do not change the length", 1, metadata().size)
        changed(Player.EVENT_TIMELINE_CHANGED)
        changed(Player.EVENT_PLAYBACK_STATE_CHANGED)
        assertEquals(2, metadata().size)
        assertEquals(60_000, metadata()[1].getLong(MediaMetadata.METADATA_KEY_DURATION))
        `when`(player.isCurrentMediaItemLive).thenReturn(true)
        remote.describe("live", null, null)
        assertEquals(0, metadata()[2].getLong(MediaMetadata.METADATA_KEY_DURATION))
    }

    @Test
    fun obeysTheRemote() {
        remote.onSkipToNext()
        remote.onSkipToPrevious()
        assertEquals(listOf("next", "previous"), asked)
        remote.onStop()
        verify(player).pause()
        remote.onFastForward()
        verify(player).seekTo(30_000)
        remote.onRewind()
        verify(player).seekTo(0)
        remote.onSeekTo(70_000)
        verify(player).seekTo(60_000)
        `when`(player.duration).thenReturn(Long.MIN_VALUE + 1)
        remote.onSeekTo(70_000)
        verify(player).seekTo(70_000)
    }

    @Test
    fun playStartsWhatIsThereOrAsksAgain() {
        `when`(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)).thenReturn(true)
        `when`(player.playWhenReady).thenReturn(false)
        remote.onPlay()
        verify(player).play()
        assertTrue(asked.isEmpty())
        `when`(player.mediaItemCount).thenReturn(0)
        remote.onPlay()
        assertEquals(listOf("retry"), asked)
    }

    @Test
    fun playAfterAnErrorAsksForRetry() {
        `when`(player.playerError).thenReturn(PlaybackException("err", null, 1000))
        remote.onPlay()
        assertEquals(listOf("retry"), asked)
        verify(player, never()).play()
        verify(player, never()).prepare()
    }

    @Test
    fun remembersThatTheSystemJustPaused() {
        assertFalse(remote.justPaused())
        `when`(player.playWhenReady).thenReturn(false)
        remote.onPause()
        assertFalse("it was paused before", remote.justPaused())
        `when`(player.playWhenReady).thenReturn(true)
        remote.onPause()
        verify(player, times(2)).pause()
        assertTrue(remote.justPaused())
        ShadowSystemClock.advanceBy(Duration.ofMillis(500))
        assertFalse(remote.justPaused())
    }
}
