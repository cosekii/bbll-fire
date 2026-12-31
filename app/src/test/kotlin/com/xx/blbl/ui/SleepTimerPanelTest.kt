package com.xx.blbl.ui

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.test.platform.app.InstrumentationRegistry
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.playback.AppTest
import com.xx.blbl.ui.dialog.SleepTimerDialog
import com.xx.blbl.ui.dialog.VideoActionsDialog
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.playback.SleepTimer
import java.io.File
import java.io.FileOutputStream
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** The sleep timer rows in the VOD "more" panel and the choice dialog. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class SleepTimerPanelTest : AppTest() {
    @Before
    fun noTouchMode() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
    }

    private fun newSleep() = SleepTimer(PlaybackFragment())

    private fun <T : View> Dialog.part(id: Int): T = checkNotNull(findViewById(id))

    private fun moreDialog(sleep: SleepTimer?): VideoActionsDialog =
        VideoActionsDialog(app, video(), 1000, sleep) { _, _ -> }.apply {
            show()
            idle()
        }

    private fun assertTextSizesAtLeast29(view: View) {
        if (view is TextView && view.isShown) {
            assertTrue(
                "text '${view.text}' is ${view.textSize}px, below 29px",
                view.textSize >= 29f
            )
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) assertTextSizesAtLeast29(view.getChildAt(i))
        }
    }

    private fun rowTitle(dialog: Dialog): String {
        val row = dialog.part<ViewGroup>(R.id.button_sleep_timer)
        return (0 until row.childCount)
            .mapNotNull { row.getChildAt(it) as? TextView }
            .first { it.text.isNotEmpty() }
            .text.toString()
    }

    @Test
    fun morePanelShowsRemainingWithoutSignInAndStopsUpdatingAfterClose() {
        AppController.state().signedIn = false
        val sleep = newSleep()
        sleep.select(15)
        val dialog = moreDialog(sleep)
        val row = dialog.part<View>(R.id.button_sleep_timer)
        val value = dialog.part<TextView>(R.id.text_sleep_value)
        assertTrue(row.isShown)
        assertTrue(value.isVisible)
        assertEquals("剩 15 分钟", value.text.toString())
        assertEquals("定时关闭", rowTitle(dialog))
        assertTextSizesAtLeast29(dialog.part(android.R.id.content))

        // listen/unlisten removed: an already-open more panel refreshes when its choice dialog
        // closes (covered on the real page in SleepTimerChoiceTest), not on every select.
        sleep.select(30)
        idle()
        assertEquals("剩 15 分钟", value.text.toString())
        assertFalse(
            "sleep row works without sign-in toast",
            lastToast() == text(R.string.need_sign_in)
        )

        dialog.dismiss()
        idle()
        sleep.select(60)
        idle()
        assertEquals("no refresh after the more panel closes", "剩 15 分钟", value.text.toString())
    }

    @Test
    fun moreDialogWithoutSleepStillOpens() {
        val dialog = moreDialog(null)
        assertTrue(dialog.part<View>(R.id.button_sleep_timer).isVisible)
        assertFalse(dialog.part<TextView>(R.id.text_sleep_value).isVisible)
        dialog.part<View>(R.id.button_sleep_timer).performClick()
        idle()
        assertTrue(dialog.isShowing)
        assertFalse(ShadowDialog.getLatestDialog() is SleepTimerDialog)
        dialog.dismiss()
        idle()
        assertFalse(dialog.isShowing)
    }

    @Test
    fun choiceDialogListsOptionsSelectsAndHandlesBack() {
        val sleep = newSleep()
        val closed = mutableListOf<String>()
        val dialog = SleepTimerDialog(app, sleep, live = false) { closed += "closed" }
        dialog.show()
        idle()
        val box: ViewGroup = dialog.part(R.id.sleep_choices)
        assertEquals(6, box.childCount)
        val texts = (0 until box.childCount).map {
            (box.getChildAt(it) as TextView).text.toString()
        }
        assertEquals(
            listOf("关闭", "15 分钟", "30 分钟", "60 分钟", "90 分钟", "播完这一集"),
            texts
        )
        assertTextSizesAtLeast29(dialog.part(android.R.id.content))

        box.getChildAt(2).performClick()
        idle()
        assertEquals(30, sleep.minutes)
        assertFalse(dialog.isShowing)
        assertEquals(listOf("closed"), closed)

        val backDialog = SleepTimerDialog(app, sleep, live = true) { closed += "back" }
        backDialog.show()
        idle()
        val liveBox: ViewGroup = backDialog.part(R.id.sleep_choices)
        assertEquals(5, liveBox.childCount)
        assertFalse(
            (0 until liveBox.childCount).any {
                (liveBox.getChildAt(it) as TextView).text.toString() == "播完这一集"
            }
        )
        backDialog.cancel()
        idle()
        assertEquals(30, sleep.minutes)
        assertFalse(backDialog.isShowing)
        assertEquals(listOf("closed", "back"), closed)
    }

    @Test
    fun onCloseRunsOncePerDialogLifetime() {
        val sleep = newSleep()
        var closes = 0
        val dialog = SleepTimerDialog(app, sleep, live = true) { closes++ }
        dialog.show()
        dialog.dismiss()
        dialog.show()
        dialog.dismiss()
        idle()
        assertEquals(1, closes)
    }

    @Test
    fun sleepDialogWithoutTrackingOpensAndCloses() {
        val dialog = SleepTimerDialog(app, newSleep(), live = true)
        dialog.show()
        idle()
        assertTrue(dialog.isShowing)
        dialog.dismiss()
        idle()
        assertFalse(dialog.isShowing)
    }

    private fun windowBitmap(dialog: Dialog, focus: View): Bitmap {
        assertTextSizesAtLeast29(dialog.part(android.R.id.content))
        assertTrue(focus.requestFocus())
        assertTrue("focus target is focused", focus.isFocused)
        val decor = checkNotNull(dialog.window).decorView
        val w = decor.width.takeIf { it > 0 } ?: decor.measuredWidth
        val h = decor.height.takeIf { it > 0 } ?: decor.measuredHeight
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF1C222E.toInt())
        val canvas = Canvas(bmp)
        canvas.translate(((1920 - w) / 2).toFloat(), ((1080 - h) / 2).toFloat())
        decor.draw(canvas)
        return bmp
    }

    private fun save(name: String, bmp: Bitmap) {
        val dir = File("build/sleep-timer-samples")
        dir.mkdirs()
        val file = File(dir, name)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(file.length() > 10_000L)
    }

    @Test
    fun rendersCompareSamplesForAfterMoreAndChoices() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val sleep = newSleep()
        sleep.select(30)

        val after = VideoActionsDialog(activity, video(), 1000, sleep) { _, _ -> }
        after.show()
        idle()
        val afterRow = after.part<View>(R.id.button_sleep_timer)
        save("after.png", windowBitmap(after, afterRow))
        after.dismiss()

        val choices = SleepTimerDialog(activity, sleep, live = false)
        choices.show()
        idle()
        val choiceBox: ViewGroup = choices.part(R.id.sleep_choices)
        assertEquals(6, choiceBox.childCount)
        save("choices.png", windowBitmap(choices, choiceBox.getChildAt(2)))
        choices.dismiss()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
}
