package com.xx.blbl.playback

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.TextView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveDUrlModel
import com.xx.blbl.model.video.VideoModel
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

/** Hints for the clean-picture long-press OK panel outside that panel. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class QuickReactionHintTest : PageTest() {
    private fun pv() = checkNotNull(page.playerView)

    private fun bar() = pv().appController

    private fun topDialog(): Dialog? = ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }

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

    private fun tapActivity(key: Int) {
        dispatch(key, KeyEvent.ACTION_DOWN)
        dispatch(key, KeyEvent.ACTION_UP)
        tick(120)
    }

    private fun dialogKey(d: Dialog, key: Int) {
        d.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        d.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        tick(120)
    }

    private fun holdOk() {
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN)
        tick(ViewConfiguration.getLongPressTimeout() + 100L)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_UP)
        tick(120)
    }

    private fun activityFocus(): View? = activity.currentFocus ?: pv().findFocus()

    private fun isClean(): Boolean = !pv().settings().isShowing && !bar().isShown &&
        topDialog() == null && activityFocus() === pv() && page.isAdded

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
        assertTrue("prep reached clean picture", isClean())
    }

    private fun startVod() {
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
    }

    private fun openMoreFromBar(): Dialog {
        tapActivity(KeyEvent.KEYCODE_DPAD_UP)
        tick(300)
        assertTrue("UP on clean picture lights control bar", bar().isShown)
        val more = bar().findViewById<View>(R.id.button_more)
        assertEquals(View.VISIBLE, more.visibility)
        more.requestFocus()
        tick(120)
        tapActivity(KeyEvent.KEYCODE_DPAD_CENTER)
        val d = checkNotNull(topDialog()) { "control bar more button opens a dialog" }
        assertTrue(
            "opened the more actions panel",
            d.findViewById<View>(R.id.button_triple) != null
        )
        return d
    }

    private fun texts(root: View): List<TextView> {
        val out = mutableListOf<TextView>()
        if (root is TextView) out += root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) out += texts(root.getChildAt(i))
        }
        return out
    }

    private fun allTexts(d: Dialog): List<TextView> = texts(d.findViewById(android.R.id.content))

    private fun shortcutHints(d: Dialog): List<TextView> {
        val old = text(R.string.hold_for_more)
        return allTexts(d).filter {
            it.visibility == View.VISIBLE && it.text.toString() != old &&
                it.text.contains("长按") &&
                (it.text.contains("OK") || it.text.contains("确认") || it.text.contains("确定")) &&
                (it.text.contains("无按钮") || it.text.contains("无控制栏"))
        }
    }

    private fun openMoreWithHint(): Pair<Dialog, TextView> {
        startVod()
        val d = openMoreFromBar()
        val hints = shortcutHints(d)
        val shown = allTexts(d).filter { it.isShown }.map { it.text.toString() }
        assertEquals("more panel shows clean-picture long-press hint; shown=$shown", 1, hints.size)
        return d to hints.first()
    }

    private fun rectIn(parent: View, child: View): Rect {
        val p = IntArray(2).also { parent.getLocationInWindow(it) }
        val c = IntArray(2).also { child.getLocationInWindow(it) }
        return Rect(c[0] - p[0], c[1] - p[1], c[0] - p[0] + child.width, c[1] - p[1] + child.height)
    }

    private fun luminance(color: Int): Double {
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(Color.red(color)) + 0.7152 * channel(Color.green(color)) +
            0.0722 * channel(Color.blue(color))
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun renderDecor(d: Dialog, backdrop: Int): Pair<Bitmap, Rect> {
        val decor = checkNotNull(d.window).decorView
        val w = decor.width.takeIf { it > 0 } ?: decor.measuredWidth
        val h = decor.height.takeIf { it > 0 } ?: decor.measuredHeight
        val left = (1920 - w) / 2
        val top = (1080 - h) / 2
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(backdrop)
        val canvas = Canvas(bmp)
        canvas.translate(left.toFloat(), top.toFloat())
        decor.draw(canvas)
        return bmp to Rect(left, top, left + w, top + h)
    }

    private fun screenRect(decor: View, child: View, win: Rect): Rect {
        val r = rectIn(decor, child)
        r.offset(win.left, win.top)
        return r
    }

    private fun save(name: String, bmp: Bitmap) {
        val dir = File("build/quick-hint-samples").apply { mkdirs() }
        val file = File(dir, name)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(file.length() > 10_000L)
    }

    @Test
    fun renderMorePanelForEvidence() {
        startVod()
        val d = openMoreFromBar()
        val (bmp, win) = renderDecor(d, 0xFF1C222E.toInt())
        save("more-panel.png", bmp)
        println("MORE-PANEL ${win.width()}x${win.height()} at ${win.left},${win.top}")
        assertTrue(d.isShowing)
    }

    @Test
    fun moreHintFits1080pInExistingStyleAndKeepsOldHint() {
        val (d, hint) = openMoreWithHint()
        val decor = checkNotNull(d.window).decorView
        val (bmp, win) = renderDecor(d, Color.WHITE)

        assertFalse("hint never takes remote focus", hint.isFocusable)
        assertTrue("hint text size ${hint.textSize} >= 29px (U1)", hint.textSize >= 29f)
        assertTrue(
            "existing hold_for_more hint kept",
            allTexts(d).any { it.text.toString() == text(R.string.hold_for_more) && it.isShown }
        )
        val buttons = listOf(
            R.id.button_like,
            R.id.button_coin,
            R.id.button_collection,
            R.id.button_triple,
            R.id.button_send_danmaku,
            R.id.button_sleep_timer
        )
        for (id in buttons) {
            assertTrue("button $id still shown", d.findViewById<View>(id).isShown)
        }

        assertTrue("U2 left margin ${win.left} >= 80", win.left >= 80)
        assertTrue("U2 right margin ${1920 - win.right} >= 80", 1920 - win.right >= 80)
        assertTrue("U2 top margin ${win.top} >= 48", win.top >= 48)
        assertTrue("U2 bottom margin ${1080 - win.bottom} >= 48", 1080 - win.bottom >= 48)

        val hr = screenRect(decor, hint, win)
        val oldHint = allTexts(d).first { it.text.toString() == text(R.string.hold_for_more) }
        val above = screenRect(decor, oldHint, win)
        assertTrue("hint below old hint with gap >= 8: $hr vs $above", hr.top >= above.bottom + 8)
        assertTrue("hint inside panel: $hr in $win", hr.bottom <= win.bottom)
        val lineCount = hint.layout?.lineCount ?: 0
        val textWidth = hint.paint.measureText(hint.text.toString())
        assertEquals("single-line hint width=$textWidth viewWidth=${hint.width}", 1, lineCount)
        assertTrue(
            "hint not clipped and keeps >=24px margin per side: " +
                "textWidth=$textWidth viewWidth=${hint.width}",
            textWidth <= hint.width - hint.paddingLeft - hint.paddingRight - 48f
        )

        val bg = bmp.getPixel(hr.centerX(), hr.top + 2)
        val ratio = contrast(hint.currentTextColor, bg)
        val fmt = "%.2f".format(ratio)
        println(
            "HINT-MEASURE text='${hint.text}' size=${hint.textSize} lines=$lineCount " +
                "textWidth=$textWidth viewWidth=${hint.width} " +
                "panel=${win.width()}x${win.height()} " +
                "win=$win hr=$hr above=$above fg=${hint.currentTextColor} bg=$bg contrast=$fmt"
        )
        save("measured.png", bmp)
        assertTrue("U9 contrast $fmt >= 4.5 (fg=${hint.currentTextColor}, bg=$bg)", ratio >= 4.5)
    }

    @Test
    fun hintPromiseMatchesWhatCleanLongPressAndMoreBackDo() {
        val (more, hint) = openMoreWithHint()
        assertTrue("hint visible in more panel", hint.isShown)
        assertFalse("opening more keeps its existing pause", fake.playWhenReady)
        dialogKey(more, KeyEvent.KEYCODE_BACK)
        tick(200)
        assertFalse("BACK closes more panel", more.isShowing)
        assertTrue("closing more resumes playback as before", fake.playWhenReady)

        cleanPicture()
        holdOk()
        val quick = checkNotNull(topDialog()) { "hinted long press opens quick panel" }
        val comments = quick.findViewById<View>(R.id.button_comments)
        assertTrue("quick panel has comments tile", comments != null)
        assertTrue("video still playing under quick panel", fake.playWhenReady)
        assertFalse("bar stays hidden under quick panel", bar().isShown)
        dialogKey(quick, KeyEvent.KEYCODE_BACK)
        tick(200)
        assertTrue("BACK from quick panel returns to clean picture", isClean())
    }

    @Test
    fun cleanPlaybackGetsNoPopupOrToastAndLiveHidesMoreEntry() {
        startVod()
        val toastsBefore = ShadowToast.shownToastCount()
        tick(6_000)
        assertTrue("still clean and playing after 6s", isClean() && fake.playWhenReady)
        assertEquals("no dialog popped by itself", null, topDialog())
        assertEquals("no toast popped by itself", toastsBefore, ShadowToast.shownToastCount())

        val live = json<VideoModel>(
            """{"aid":6,"title":"room","redirect_url":"https://live.bilibili.com/6"}"""
        )
        open(Bundle().apply { putSerializable("model", live) }, useFakeView = false)
        state.liveStreams = json<List<LiveDUrlModel>>("""[{"url":"https://l/1"}]""")
        page.playLive()
        tick(600)
        bar().show()
        tick(500)
        assertEquals(
            "live hides the more button, so live never shows this shortcut hint",
            View.GONE,
            bar().findViewById<View>(R.id.button_more).visibility
        )
    }
}
