package com.xx.blbl.playback

import android.app.Dialog
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.view.isVisible
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.ContinuationPlayEnum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Hold-OK quick reactions stay off the next-part preview and out of a seek in progress. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class QuickReactionGuardTest : PageTest() {
    private val writeMethods = listOf("like", "giveCoin", "collection")
    private var writesBefore = emptyList<Int>()

    private fun pv() = checkNotNull(page.playerView)

    private fun bar() = pv().appController

    private fun nextBanner() = find<View>(R.id.view_next)

    private fun topDialog(): Dialog? = ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }

    private fun isQuickOpen() = ShadowDialog.getShownDialogs().any { d ->
        d.isShowing && d.findViewById<View>(R.id.button_like) != null &&
            d.findViewById<View>(R.id.button_comments) != null
    }

    private fun tick(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(80L, left)
            if (players.isNotEmpty() && fake.playWhenReady) fake.position += step
            idle(step)
            left -= step
        }
    }

    private fun dispatch(key: Int, action: Int) = activity.dispatchKeyEvent(KeyEvent(action, key))

    private fun startCleanVod() {
        AppController.state().signedIn = true
        AppController.state().userId = 123L
        val extra = ",\"owner\":{\"mid\":\"3\",\"name\":\"UP\"}"
        val args = Bundle().apply { putSerializable("model", video(101, 1011, extra)) }
        open(args, useFakeView = false)
        state.startPosition = 50_000L
        state.onPlayInfo(playInfo())
        fake.ready()
        fake.position = 50_000L
        fake.playWhenReady = true
        tick(600)
        cleanPicture()
        writesBefore = writeMethods.map { asked(it).size }
    }

    private fun activityFocus(): View? = activity.currentFocus ?: pv().findFocus()

    private fun isClean(): Boolean = !pv().settings().isShowing && !bar().isShown &&
        ShadowDialog.getShownDialogs().none { it.isShowing } &&
        activityFocus() === pv() && page.isAdded

    private fun dialogKey(d: Dialog, key: Int) {
        d.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        d.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        tick(120)
    }

    private fun cleanPicture() {
        var guard = 0
        while (!isClean() && guard++ < 12) {
            val d = topDialog()
            when {
                d != null -> dialogKey(d, KeyEvent.KEYCODE_BACK)
                pv().settings().isShowing -> pv().settings().onBack()
                else -> pv().hideController()
            }
            tick(300)
        }
        bar().show()
        tick(500)
        bar().findViewById<View>(R.id.button_play).requestFocus()
        bar().navigate(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        tick(100)
        pv().hideController()
        tick(1100)
        if (activityFocus() !== pv()) pv().requestFocus()
        tick(100)
        assertTrue("prep did not reach clean picture: bar=${bar().isShown}", isClean())
    }

    private fun holdOk(key: Int = KeyEvent.KEYCODE_DPAD_CENTER) {
        dispatch(key, KeyEvent.ACTION_DOWN)
        tick(ViewConfiguration.getLongPressTimeout() + 100L)
        assertFalse("quick panel opened while OK still held", isQuickOpen())
        dispatch(key, KeyEvent.ACTION_UP)
        tick(200)
        assertFalse("quick panel opened after OK release", isQuickOpen())
        assertEquals(writesBefore, writeMethods.map { asked(it).size })
    }

    @Test
    fun cleanPictureLongPressStillOpensQuickPanel() {
        startCleanVod()
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN)
        tick(ViewConfiguration.getLongPressTimeout() + 100L)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)
        tick(200)
        assertTrue("clean-picture hold should open quick panel", isQuickOpen())
    }

    @Test
    fun longPressOkWhileNextPreviewVisibleDoesNotOpenQuickPanel() {
        startCleanVod()
        state.autoplay = true
        state.settings.continuationMode = ContinuationPlayEnum.PlayEpisode.order
        state.parts = json("""[{"cid":1011,"part":"P1"},{"cid":1012,"part":"P2"}]""")
        fake.position = 588_000L
        tick(600)
        assertTrue("next preview banner should be showing", nextBanner().isVisible)
        assertTrue("bar stays hidden behind preview", !bar().isShown)

        holdOk()

        assertTrue("next preview still showing afterwards", nextBanner().isVisible)
    }

    @Test
    fun longPressOkDuringSeekLayerDoesNotOpenQuickPanel() {
        startCleanVod()
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_UP)
        tick(150)
        assertTrue("seek layer active 150ms after RIGHT", pv().isSeekLayerShowing)

        holdOk()

        cleanPicture()
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_UP)
        tick(150)
        assertTrue("seek layer active again for ENTER", pv().isSeekLayerShowing)
        holdOk(KeyEvent.KEYCODE_ENTER)
    }
}
