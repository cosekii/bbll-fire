package com.xx.blbl.playback

import android.view.KeyEvent
import android.view.View
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focus after the settings of the real player page close on a real key dispatch. */
class PlayerSettingsReturnTest : PageTest() {
    private fun startReal() {
        open(android.os.Bundle().apply { putSerializable("model", video()) }, useFakeView = false)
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

    @Test
    fun menuTwiceThenBackStillLeavesThePictureClear() {
        startReal()
        val view = checkNotNull(page.playerView)
        view.hideController()
        idle(1000)
        assertFalse(view.appController.isShown)

        key(KeyEvent.KEYCODE_MENU)
        assertTrue(view.settings().isShowing)
        assertFalse(view.appController.isShown)

        key(KeyEvent.KEYCODE_MENU)
        assertTrue(view.settings().isShowing)
        key(KeyEvent.KEYCODE_BACK)
        idle(400)

        assertFalse(view.settings().isShowing)
        assertFalse(
            "controls stay hidden after menu-opened settings close",
            view.appController.isShown
        )
        assertTrue("focus returns to the picture, not a control", view.isFocused)
    }

    @Test
    fun menuOverRelatedReturnsFocusToRelatedWithoutControls() {
        startReal()
        val view = checkNotNull(page.playerView)
        state.related = listOf(video(7), video(8))
        page.relatedAdapter?.replaceItems(checkNotNull(state.related))
        page.showRelated(true)
        idle(500)

        val related = find<android.view.View>(R.id.view_related)
        assertTrue(related.isShown)
        assertFalse(view.appController.isShown)
        assertTrue("related has focus", related.hasFocus() && related.findFocus() != null)

        key(KeyEvent.KEYCODE_MENU)
        assertTrue(view.settings().isShowing)
        key(KeyEvent.KEYCODE_BACK)
        idle(400)

        assertFalse(view.settings().isShowing)
        assertTrue("related row is still on screen", related.isShown)
        assertFalse("controls stay hidden behind related", view.appController.isShown)
        assertTrue("focus goes back to related", related.hasFocus() && related.findFocus() != null)
    }

    @Test
    fun backAgainWhileSettingsSlidesOutStaysInThePlayer() {
        startReal()
        val view = checkNotNull(page.playerView)
        state.related = listOf(video(7), video(8))
        page.relatedAdapter?.replaceItems(checkNotNull(state.related))
        page.showRelated(true)
        idle(500)
        val related = find<View>(R.id.view_related)
        assertTrue(related.isShown)

        view.showHideSettingView(true)
        idle(400)
        assertTrue(view.settings().isShowing)

        backNow()
        assertFalse(view.settings().isShowing)
        backNow()
        assertTrue("player stays while settings slides out", page.isAdded)
        assertTrue("related underneath stays put", related.isShown)

        idle(400)
        assertFalse(view.settings().isVisible)
        backNow()
        idle(400)
        assertFalse(related.isShown)
        assertTrue(page.isAdded)
    }

    private fun backNow() {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
    }
}
