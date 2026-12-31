package com.xx.blbl.playback

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import com.xx.blbl.R
import com.xx.blbl.ui.dialog.CommentsPanel
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Where focus and the control bar go after the comments dialog closes over the player. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class CommentsReturnTest : PageTest() {
    private fun startReal() {
        open(Bundle().apply { putSerializable("model", video()) }, useFakeView = false)
        state.startPosition = 0
        state.onPlayInfo(playInfo())
        fake.ready()
        idle(500)
    }

    private fun key(code: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        idle(400)
    }

    private fun commentsButton(view: MyPlayerView): View =
        view.appController.findViewById(R.id.button_comments)

    private fun openCommentsFromButton(view: MyPlayerView): View {
        key(KeyEvent.KEYCODE_DPAD_UP)
        assertTrue("control bar is shown by UP", view.appController.isShown)
        val button = commentsButton(view)
        assertTrue("comments button is on screen", button.isShown)
        assertTrue("comments button can take focus", button.requestFocus())
        idle(100)
        assertTrue(button.isFocused)
        assertTrue(button.performClick())
        idle(500)
        assertTrue(checkNotNull(ShadowDialog.getLatestDialog()).isShowing)
        return button
    }

    @Suppress("DEPRECATION")
    private fun dismissLatestDialog() {
        val dialog = checkNotNull(ShadowDialog.getLatestDialog())
        check(dialog is CommentsPanel)
        dialog.onBackPressed()
        idle(500)
    }

    @Test
    fun backAfterControlsHidUnderCommentsBringsBackBarAndCommentsFocus() {
        startReal()
        val view = checkNotNull(page.playerView)
        val button = openCommentsFromButton(view)
        assertTrue(fake.playWhenReady)

        // More than the controller timeout passes behind the open dialog.
        view.hideController()
        idle(1000)
        assertFalse(view.appController.isShown)

        dismissLatestDialog()

        assertTrue("control bar is shown again", view.appController.isShown)
        assertTrue("focus is back on comments button", button.isFocused)
        assertTrue("video kept playing", fake.playWhenReady)

        // Next BACK only hides the bar; the page stays open.
        key(KeyEvent.KEYCODE_BACK)
        assertFalse("next BACK hides the bar only", view.appController.isShown)
        assertTrue("next BACK stays in the player", page.isAdded)
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun backWhileControlsStillVisibleKeepsFocusOnCommentsButton() {
        startReal()
        val view = checkNotNull(page.playerView)
        val button = openCommentsFromButton(view)

        dismissLatestDialog()

        assertTrue(view.appController.isShown)
        assertTrue("focus stays on comments button when bar stayed up", button.isFocused)
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun commentsOpenedWithoutControlBarDoNotPopTheBarOpenOnClose() {
        startReal()
        val view = checkNotNull(page.playerView)
        view.hideController()
        idle(1000)
        view.requestFocus()
        idle(100)

        buttons.onButtonClick(6)
        idle(300)
        check(ShadowDialog.getLatestDialog() is CommentsPanel)
        dismissLatestDialog()

        assertFalse("bar was not involved in opening comments", view.appController.isShown)
        assertTrue(view.isFocused)
    }
}
