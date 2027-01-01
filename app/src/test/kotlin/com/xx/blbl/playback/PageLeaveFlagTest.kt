package com.xx.blbl.playback

import androidx.core.view.isVisible
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A failed leave must not leave exiting on for the page that stayed open. */
class PageLeaveFlagTest : PageTest() {
    @Test
    fun leaveWithStateSavedKeepsBackHandlingForPage() {
        start()
        home()
        assertTrue(activity.supportFragmentManager.isStateSaved)

        page.leave()

        assertTrue("state saved keeps the page", page.isOpen)
        assertFalse("page did not leave, so it is not exiting", page.exiting)

        comeBack()
        idle()
        val next = checkNotNull(page.views).next
        next.isVisible = true

        activity.back()
        idle()

        assertFalse("back closes the next preview first", next.isVisible)
        assertTrue("page stays open after closing the preview", page.isOpen)
    }

    @Test
    fun exitAfterPlayInBackgroundKeepsBackHandlingForPage() {
        start()
        state.exitAfterPlay = true
        state.autoplay = false
        state.related = null
        home()
        assertTrue(activity.supportFragmentManager.isStateSaved)

        state.playNext(false)

        assertTrue("background end cannot pop state-saved page", page.isOpen)
        assertFalse("page did not leave, so it is not exiting", page.exiting)

        comeBack()
        idle()
        val next = checkNotNull(page.views).next
        next.isVisible = true

        activity.back()
        idle()

        assertFalse("back closes the next preview first", next.isVisible)
        assertTrue("page stays open after closing the preview", page.isOpen)
    }
}
