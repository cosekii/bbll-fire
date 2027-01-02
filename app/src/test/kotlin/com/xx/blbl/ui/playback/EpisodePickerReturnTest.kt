package com.xx.blbl.ui.playback

import android.app.Dialog
import android.os.Bundle
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.playback.PageTest
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.doAnswer
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Control bar and focus while the episode picker is open and after it closes. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
@Suppress("DEPRECATION")
class EpisodePickerReturnTest : PageTest() {
    private val parts =
        """[{"cid":11,"part":"one"},{"cid":12,"part":"two"},{"cid":13,"part":"three"}]"""

    private lateinit var playerView: MyPlayerView

    private fun startReal() {
        open(Bundle().apply { putSerializable("model", video()) }, useFakeView = false)
        state.startPosition = 0
        state.onPlayInfo(playInfo())
        fake.ready()
        state.parts = json(parts)
        idle(500)
        playerView = checkNotNull(page.playerView)
        playerView.showHideEpisodeButton(true)
    }

    private fun episodeButton(): View =
        playerView.appController.findViewById(R.id.button_choose_episode)

    private fun latestPicker(): Dialog = checkNotNull(ShadowDialog.getLatestDialog())

    @Test
    fun hidesBarWhileOpenAndReturnsFocusToEpisodeButtonOnBack() {
        startReal()
        playerView.showController()
        val button = episodeButton()
        assertTrue(button.requestFocus())
        idle(100)
        assertTrue(button.performClick())
        idle(1000)
        val picker = latestPicker()
        assertTrue(picker.isShowing)
        assertFalse("control bar hidden behind the picker", playerView.appController.isShown)
        assertFalse("episode button not a second lit block", button.isShown)

        picker.onBackPressed()
        idle(500)
        assertFalse(picker.isShowing)
        assertTrue("bar back when focus came from it", playerView.appController.isShown)
        assertTrue("episode button shown again", button.isShown)
        assertTrue("focus back on episode button", button.isFocused)
        assertTrue("playing again", fake.playWhenReady)
    }

    @Test
    fun barStaysHiddenWhenPauseCallbackFiresWhilePickerOpens() {
        startReal()
        // ExoPlayer reports onIsPlayingChanged(false) synchronously inside pause().
        doAnswer {
            fake.playWhenReady = false
            fake.each { onIsPlayingChanged(false) }
            null
        }.`when`(fake.player).pause()

        playerView.showController()
        val button = episodeButton()
        assertTrue(button.requestFocus())
        idle(500)
        assertTrue(playerView.appController.isShown)
        assertTrue(button.performClick())

        assertFalse("paused for the picker", fake.playWhenReady)
        val picker = latestPicker()
        assertTrue(picker.isShowing)
        idle(500)
        assertFalse("bar still hidden after pause callback", playerView.appController.isShown)
        idle(5000)
        assertFalse("bar stays hidden behind the picker", playerView.appController.isShown)

        picker.onBackPressed()
        idle(500)
        assertFalse(picker.isShowing)
        assertTrue("bar back on close when opened from it", playerView.appController.isShown)
        assertTrue(button.isFocused)
        assertTrue("resumes after close", fake.playWhenReady)
    }

    @Test
    fun menuOpenedPickerLeavesBarHiddenAndFocusOnPictureOnBack() {
        startReal()
        state.kind = MediaKind.SERIES
        state.seriesEpisodes = json(
            """[{"cid":11,"title":"1","long_title":"one","show_title":"1"},
            {"cid":12,"title":"2","long_title":"two","show_title":"2"}]"""
        )
        playerView.hideController()
        idle(1000)
        assertTrue(playerView.requestFocus())
        idle(100)
        assertFalse(playerView.appController.isShown)

        buttons.onMenuDown()
        idle(1000)
        val picker = latestPicker()
        assertTrue(picker.isShowing)
        assertFalse(playerView.appController.isShown)

        picker.onBackPressed()
        idle(500)
        assertFalse(picker.isShowing)
        assertFalse("bar stays hidden when it was hidden before", playerView.appController.isShown)
        assertTrue("focus returns to the picture", playerView.isFocused)
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun choosingAnEpisodeKeepsBarHiddenAndLeavesNoOldResume() {
        startReal()
        playerView.showController()
        assertTrue(episodeButton().requestFocus())
        idle(100)
        assertTrue(episodeButton().performClick())
        idle(1000)
        val picker = latestPicker()
        assertFalse(playerView.appController.isShown)

        val list = picker.findViewById<RecyclerView>(R.id.recyclerView)
        val size = View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)
        list.measure(size, size)
        list.layout(0, 0, 2000, 2000)
        val row = checkNotNull(list.findViewHolderForAdapterPosition(1)).itemView
        row.requireViewById<View>(R.id.click_view).performClick()
        idle(500)

        assertFalse(picker.isShowing)
        assertEquals(12L, state.video?.cid)
        assertFalse("bar does not pop back up after choosing", playerView.appController.isShown)
        assertTrue("focus on the picture", playerView.isFocused)
        assertFalse("old part does not resume", fake.playWhenReady)
    }

    @Test
    fun fallsBackToBarWhenOriginButtonCannotTakeFocusOnClose() {
        startReal()
        playerView.showController()
        val button = episodeButton()
        assertTrue(button.requestFocus())
        idle(100)
        assertTrue(button.performClick())
        idle(1000)
        val picker = latestPicker()

        button.visibility = View.GONE
        picker.onBackPressed()
        idle(500)

        assertFalse(picker.isShowing)
        assertTrue(playerView.appController.isShown)
        assertTrue("focus falls back to another bar button", playerView.appController.hasFocus())
    }

    @Test
    fun staysPausedOnCloseWhenItWasPausedBeforeOpening() {
        startReal()
        playerView.showController()
        page.player?.pause()
        idle(100)
        buttons.onButtonClick(0)
        idle(500)
        val picker = latestPicker()
        assertFalse(playerView.appController.isShown)

        picker.onBackPressed()
        idle(500)
        assertFalse(picker.isShowing)
        assertFalse("stays paused after closing", fake.playWhenReady)
    }
}
