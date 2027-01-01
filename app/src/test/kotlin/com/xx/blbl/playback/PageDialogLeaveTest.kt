package com.xx.blbl.playback

import android.app.Dialog
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.ui.dialog.CommentsPanel
import com.xx.blbl.ui.dialog.VideoActionsDialog
import com.xx.blbl.ui.dialog.VideoInfoDialog
import com.xx.blbl.ui.dialog.promptField
import com.xx.blbl.ui.playback.CastPlayback
import com.xx.blbl.ui.playback.SleepTimer
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowDialog

/** Dialogs opened over the player close with its page, however the page leaves. */
class PageDialogLeaveTest : PageTest() {
    @After
    fun resetDialogs() {
        ShadowDialog.reset()
        AppController.state().signedIn = false
    }

    private fun latest(): Dialog = checkNotNull(ShadowDialog.getLatestDialog())

    private fun textView(root: View, text: String): TextView? {
        if (root is TextView && root.text.toString() == text) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                textView(root.getChildAt(i), text)?.let { return it }
            }
        }
        return null
    }

    @Test
    fun infoDialogClosesWhenEpisodeSleepLeavesAtEnd() {
        start()
        ShadowDialog.reset()
        buttons.onButtonClick(-1)
        val info = latest()
        assertTrue(info is VideoInfoDialog && info.isShowing)
        assertTrue("video plays under the info dialog", fake.playWhenReady)

        page.sleep.select(SleepTimer.EPISODE)
        fake.end()
        idle()

        assertFalse("player page left", page.isOpen)
        assertFalse("info dialog closed with the page", info.isShowing)
    }

    @Test
    fun infoDialogClosesWhenTimedSleepExpires() {
        start()
        var now = 1_000_000L
        page.sleep.clock = { now }
        ShadowDialog.reset()
        buttons.onButtonClick(-1)
        val info = latest()
        assertTrue(info is VideoInfoDialog && info.isShowing)

        page.sleep.select(15)
        now += 15 * 60_000L
        page.sleep.tick()
        idle()

        assertFalse("player page left", page.isOpen)
        assertFalse("info dialog closed with the page", info.isShowing)
    }

    @Test
    fun commentsPanelClosesWhenEpisodeSleepLeavesAtEnd() {
        start()
        ShadowDialog.reset()
        buttons.onButtonClick(6)
        val comments = latest()
        assertTrue(comments is CommentsPanel && comments.isShowing)
        assertTrue("video plays under comments", fake.playWhenReady)

        page.sleep.select(SleepTimer.EPISODE)
        fake.end()
        idle()

        assertFalse("player page left", page.isOpen)
        assertFalse("comments closed with the page", comments.isShowing)
    }

    @Test
    fun commentsPanelClosesWhenCastStopLeavesPage() {
        start()
        ShadowDialog.reset()
        buttons.onButtonClick(6)
        val comments = latest()
        assertTrue(comments is CommentsPanel && comments.isShowing)

        CastPlayback(activity).castStop()
        idle()

        assertFalse("player page left", page.isOpen)
        assertFalse("comments closed with the page", comments.isShowing)
    }

    @Test
    fun moreDialogClosesWhenCastStopLeavesPage() {
        start()
        ShadowDialog.reset()
        buttons.onButtonClick(2)
        val more = latest()
        assertTrue(more is VideoActionsDialog && more.isShowing)
        assertFalse("more dialog pauses playback", fake.playWhenReady)

        CastPlayback(activity).castStop()
        idle()

        assertFalse("player page left", page.isOpen)
        assertFalse("more dialog closed with the page", more.isShowing)
        assertFalse("closing more on exit does not restart playback", fake.playWhenReady)
    }

    @Test
    fun danmakuPromptClosesWhenTimedSleepExpires() {
        start()
        state.settings.signedIn = true
        ShadowDialog.reset()
        buttons.onButtonClick(2)
        val more = latest()
        more.requireViewById<View>(R.id.button_send_danmaku).performClick()
        idle()
        val prompt = latest()
        assertTrue(prompt is AlertDialog && prompt !== more && prompt.isShowing)
        assertNotNull(promptField)

        var now = 1_000_000L
        page.sleep.clock = { now }
        page.sleep.select(15)
        now += 15 * 60_000L
        page.sleep.tick()
        idle()

        assertFalse("player page left", page.isOpen)
        assertFalse("more dialog closed", more.isShowing)
        assertFalse("danmaku prompt closed with the page", prompt.isShowing)
    }

    @Test
    fun commentPromptClosesWhenTimedSleepExpires() {
        start()
        state.settings.signedIn = true
        ShadowDialog.reset()
        buttons.onButtonClick(6)
        val comments = latest()
        val root = checkNotNull(comments.window).decorView
        val write = textView(root, activity.getString(R.string.write_comment))
        checkNotNull(write).performClick()
        idle()
        val prompt = latest()
        assertTrue(prompt is AlertDialog && prompt !== comments && prompt.isShowing)

        var now = 1_000_000L
        page.sleep.clock = { now }
        page.sleep.select(15)
        now += 15 * 60_000L
        page.sleep.tick()
        idle()

        assertFalse("player page left", page.isOpen)
        assertFalse("comments closed", comments.isShowing)
        assertFalse("comment prompt closed with the page", prompt.isShowing)
    }
}
