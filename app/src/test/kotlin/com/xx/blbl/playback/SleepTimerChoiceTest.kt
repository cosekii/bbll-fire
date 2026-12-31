package com.xx.blbl.playback

import android.view.View
import android.widget.TextView
import com.xx.blbl.R
import com.xx.blbl.ui.dialog.SleepTimerDialog
import com.xx.blbl.ui.dialog.VideoActionsDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowDialog

/** Closing the sleep choice dialog refreshes the "more" panel row once. */
class SleepTimerChoiceTest : PageTest() {
    private var now = 1_000_000L

    @Test
    fun choiceDialogRefreshesMoreRemainingOnCloseInsteadOfWhileOpen() {
        start()
        now = 1_000_000L
        page.sleep.clock = { now }
        page.sleep.select(30)
        buttons.onButtonClick(2)
        val more = ShadowDialog.getLatestDialog() as VideoActionsDialog
        val row = checkNotNull(more.findViewById<View>(R.id.button_sleep_timer))
        val value = checkNotNull(more.findViewById<TextView>(R.id.text_sleep_value))
        assertEquals("剩 30 分钟", value.text.toString())

        row.performClick()
        idle()
        val choice = ShadowDialog.getLatestDialog() as SleepTimerDialog
        assertTrue(choice.isShowing)
        assertFalse("more panel stays paused under choice dialog", fake.playWhenReady)

        now += 10 * 60_000L
        page.sleep.tick()
        assertEquals(
            "more panel is not pushed while choice is open",
            "剩 30 分钟",
            value.text.toString()
        )

        choice.cancel()
        idle()
        assertFalse(choice.isShowing)
        assertEquals("refreshed once on choice close", "剩 20 分钟", value.text.toString())
        assertTrue(row.hasFocus() || more.currentFocus === row)
        assertFalse("closing choice does not resume while more is open", fake.playWhenReady)

        more.dismiss()
        idle()
        assertTrue("closing more resumes playback", fake.playWhenReady)
    }
}
