package com.xx.blbl.playback

import android.graphics.Bitmap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import android.view.accessibility.CaptioningManager
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.media3.common.Player
import androidx.test.platform.app.InstrumentationRegistry
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.stream.HttpGlideUrlLoader
import com.xx.blbl.FakeWeb
import com.xx.blbl.R
import com.xx.blbl.model.subtitle.SubtitleModel
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import com.xx.blbl.ui.view.exoplayer.RoundTimeBar
import com.xx.blbl.ui.view.exoplayer.SeekPreviewView
import java.io.ByteArrayOutputStream
import java.io.InputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mockito.doAnswer
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowCaptioningManager

/** Subtitle visibility while the controller-bar preview or the skip overlay is on screen. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class SubtitleSeekTest : PageTest() {
    private val sheet = "https://sheets/${System.nanoTime()}.png"

    @Before
    fun loadFromFakeWeb() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val loader = HttpGlideUrlLoader.Factory()
        Glide.get(app).registry
            .replace(GlideUrl::class.java, InputStream::class.java, loader)
    }

    @After
    fun loadAsBefore() {
        repeat(10) {
            Thread.sleep(10)
            idle(50)
        }
        FakeWeb.serve()
        Glide.tearDown()
    }

    private fun pv(): MyPlayerView = checkNotNull(page.playerView)

    private fun subtitle(): TextView = find(R.id.text_subtitle)

    private fun overlay(): View {
        var view: View? = pv().findViewById(R.id.seek_bar)
        while (view?.parent != pv()) view = view?.parent as? View
        return checkNotNull(view)
    }

    private fun preview() = pv().children.filterIsInstance<SeekPreviewView>().first()

    private fun cbar() = pv().appController.findViewById<RoundTimeBar>(R.id.exo_progress)

    private fun margin() = (subtitle().layoutParams as MarginLayoutParams).bottomMargin

    private fun answer(columns: Int = 4, starts: String = "[0,0,10,20,30,40,50,60,70]") =
        FakeWeb.Page(
            """{"data":{"img_x_len":$columns,"img_y_len":2,"index":$starts,"image":["$sheet"]}}"""
                .toByteArray()
        )

    private fun pictures() = ByteArrayOutputStream().also {
        Bitmap.createBitmap(640, 180, Bitmap.Config.ARGB_8888)
            .compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private fun serveSheets(columns: Int = 4) {
        FakeWeb.serve(
            ASK + 11 to answer(columns),
            ASK + 22 to answer(columns),
            "https://api.bilibili.com/x/player/videoshot?index=1&aid=2&cid=22" to answer(columns),
            sheet to FakeWeb.Page(pictures())
        )
    }

    private fun waitFor(done: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!done() && System.nanoTime() < end) {
            Thread.sleep(5)
            idle()
        }
        assertTrue("condition not met within 5s", done())
    }

    private fun down(key: Int, repeat: Int = 0) =
        pv().dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, key, repeat))

    private fun up(key: Int) = pv().dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))

    private fun press(key: Int) {
        down(key)
        up(key)
        idle()
    }

    private fun startVod() {
        Shadow.extract<ShadowCaptioningManager>(
            app.getSystemService(CaptioningManager::class.java)
        ).setEnabled(false)
        open(android.os.Bundle().apply { putSerializable("model", video()) }, false)
        state.onPlayInfo(playInfo())
        fake.ready()
        idle(600)
        pv().requestFocus()
    }

    private fun setLines(jsonText: String, position: Long = 2_000) {
        state.subtitleLines = json<List<SubtitleModel>>(jsonText)
        fake.position = position
        notifyPosition()
        idle(600)
    }

    private fun setDual() = setLines(
        """[{"content":"中文第一行字幕测试","from":1,"to":10},
            {"content":"Second line English 123","from":1,"to":10}]""",
        2_000
    )

    private fun notifyPosition() {
        val info = Player.PositionInfo(
            null, 0, null, null, 0, fake.position, fake.position, -1, -1
        )
        fake.each {
            onPositionDiscontinuity(info, info, Player.DISCONTINUITY_REASON_SEEK)
        }
    }

    private fun showControls() {
        pv().showController()
        for (i in 1..15) {
            idle(100)
            val bar = pv().appController.findViewById<View>(R.id.exo_bottom_bar)
            if (pv().isControllerFullyVisible && bar.translationY == 0f) return
        }
    }

    private fun hideControls() {
        pv().hideController()
        for (i in 1..15) {
            idle(100)
            if (pv().appController.visibility == View.GONE) return
        }
    }

    private fun focusTimeBar() {
        showControls()
        cbar().setDuration(fake.duration)
        cbar().setPosition(fake.position)
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_UP)
        if (pv().findFocus()?.id != R.id.exo_progress) {
            cbar().requestFocus()
            idle()
        }
        assertEquals(R.id.exo_progress, pv().findFocus()?.id)
        cbar().setPosition(fake.position)
    }

    private fun commitTimeBarScrub() {
        val center = KeyEvent.KEYCODE_DPAD_CENTER
        cbar().dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, center, 0))
        cbar().dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, center))
        idle(20)
    }

    private fun assertSeekToOnlyWhileHidden(record: MutableList<Long>) {
        doAnswer { call ->
            assertFalse("subtitle visible when player.seekTo is called", subtitle().isVisible)
            val to = call.getArgument<Long>(0)
            fake.position = to
            record += to
            null
        }.`when`(fake.player).seekTo(anyLong())
    }

    private fun assertMatchesPosition() {
        val pos = fake.position
        val expected = state.subtitleLines.orEmpty().filter {
            it.from * 1000 < pos && it.to * 1000 >= pos
        }
        assertEquals("subtitle visibility at $pos", expected.isNotEmpty(), subtitle().isVisible)
        if (expected.isNotEmpty()) {
            assertEquals(
                expected.joinToString("\n") { it.content.orEmpty() },
                subtitle().text.toString()
            )
        }
    }

    @Test
    fun controllerBarScrubHidesDualSubtitleAcrossTicksAndRestoresAtSoughtPosition() {
        serveSheets()
        startVod()
        setLines(
            """[{"content":"前段字幕","from":1,"to":60},
                {"content":"Early English line","from":1,"to":60}]""",
            2_000
        )
        assertTrue(subtitle().isVisible)
        assertEquals(2, subtitle().lineCount)
        focusTimeBar()
        val seeks = mutableListOf<Long>()
        assertSeekToOnlyWhileHidden(seeks)

        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        waitFor { preview().isShown }
        assertTrue(preview().isVisible)
        assertFalse("preview shown but subtitle still visible", subtitle().isVisible)

        // Keep scrubbing across more than two PlaybackTicker ticks (500 ms each).
        repeat(4) { index ->
            idle(300)
            down(KeyEvent.KEYCODE_DPAD_RIGHT, index + 1)
            up(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertTrue(preview().isShown)
            assertFalse("subtitle popped up during scrub round $index", subtitle().isVisible)
        }

        commitTimeBarScrub()
        assertFalse(preview().isShown)
        assertTrue("scrub stop did not seek", seeks.isNotEmpty())
        assertEquals(seeks.last(), fake.position)
        assertTrue(subtitle().isVisible)
        assertMatchesPosition()
        idle(600)
        assertMatchesPosition()
        assertTrue(subtitle().isVisible)
    }

    @Test
    fun controllerBarScrubCancelRestoresOriginalPositionSubtitle() {
        serveSheets()
        startVod()
        setDual()
        assertTrue(subtitle().isVisible)
        focusTimeBar()

        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        waitFor { preview().isShown }
        assertFalse(subtitle().isVisible)

        // Touch cancel on the bar: DefaultTimeBar calls stopScrubbing(true), no seek.
        val cancel = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 10f, 10f, 0)
        cbar().onTouchEvent(cancel)
        cancel.recycle()
        idle(20)

        assertFalse(preview().isShown)
        assertEquals(2_000L, fake.position)
        assertTrue("subtitle not restored right after cancel", subtitle().isVisible)
        assertEquals("中文第一行字幕测试\nSecond line English 123", subtitle().text.toString())
    }

    @Test
    fun controllerBarScrubToPositionWithoutSubtitleStaysHiddenAfterRestore() {
        serveSheets()
        startVod()
        setDual()
        focusTimeBar()

        // Two presses from 2 s go past the 1..10 s lines (step is 10 s with 600 s duration).
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        down(KeyEvent.KEYCODE_DPAD_RIGHT, 1)
        up(KeyEvent.KEYCODE_DPAD_RIGHT)
        waitFor { preview().isShown }
        assertFalse(subtitle().isVisible)

        commitTimeBarScrub()
        assertFalse(preview().isShown)
        assertTrue("expected position past 10 s, got ${fake.position}", fake.position > 10_000)
        assertFalse("subtitle without line at current position shown", subtitle().isVisible)
        idle(600)
        assertFalse(subtitle().isVisible)
    }

    @Test
    fun dpadSeekHidesFromOverlayShowUntilFadeEndAndNeverOnTickerTicks() {
        // No preview sheets here: the skip bar and its labels alone overlap the subtitle.
        serveSheets(columns = 0)
        startVod()
        setLines(
            """[{"content":"长段字幕甲","from":0,"to":1000},
                {"content":"Long line English A","from":0,"to":1000}]"""
        )
        hideControls()
        assertTrue(subtitle().isVisible)
        assertEquals(app.resources.getDimensionPixelSize(R.dimen.px60), margin())

        val seeks = mutableListOf<Long>()
        assertSeekToOnlyWhileHidden(seeks)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        val bar = overlay()
        assertTrue(bar.isVisible)
        assertFalse("skip overlay shown but subtitle still visible", subtitle().isVisible)

        // Commit happens at 420 ms while the bar stays up for 900 ms and fades for 200 ms.
        idle(450)
        assertTrue(seeks.isNotEmpty())
        assertTrue("overlay gone before fade window", bar.isVisible)
        assertFalse("subtitle popped up after seekTo during skip overlay", subtitle().isVisible)

        // Cross another PlaybackTicker tick after the position moved.
        idle(200)
        assertTrue(bar.isVisible)
        assertFalse("subtitle popped up on ticker during skip overlay", subtitle().isVisible)

        // Cross more PlaybackTicker ticks and the fade-out without letting a tick show it.
        var steps = 0
        while (bar.isVisible && steps < 80) {
            idle(25)
            steps++
            if (bar.isVisible) {
                assertFalse(
                    "subtitle shown while overlay still visible ($steps)",
                    subtitle().isVisible
                )
            }
        }
        assertFalse("overlay still visible long after its timeout", bar.isVisible)
        assertFalse(preview().isShown)
        assertTrue("subtitle not restored after overlay hid", subtitle().isVisible)
        assertMatchesPosition()
        assertEquals("长段字幕甲\nLong line English A", subtitle().text.toString())
    }

    @Test
    fun dpadSeekToPositionWithoutSubtitleStaysGoneAfterOverlayHides() {
        serveSheets(columns = 0)
        startVod()
        setDual()
        hideControls()

        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(overlay().isVisible)
        assertFalse(subtitle().isVisible)

        idle(1200)
        assertFalse(overlay().isVisible)
        assertTrue("expected seek past 10 s, got ${fake.position}", fake.position > 10_000)
        assertFalse("restored subtitle at a position without cues", subtitle().isVisible)
        idle(600)
        assertFalse(subtitle().isVisible)

        fake.position = 3_000
        notifyPosition()
        idle(600)
        assertTrue(subtitle().isVisible)
    }

    @Test
    fun dpadSeekSwitchEpisodeKeepsSubtitleHiddenUntilNewEpisodeAndSeekEnds() {
        serveSheets(columns = 4)
        startVod()
        setLines(
            """[{"content":"旧集的字幕内容","from":0,"to":1000},
                {"content":"Old episode English","from":0,"to":1000}]"""
        )
        hideControls()
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(overlay().isVisible)
        assertFalse(subtitle().isVisible)

        state.autoplay = true
        state.playlist = listOf(video(aid = 2, cid = 22))
        state.playNext(true)
        idle(200)
        assertFalse("subtitle shown while next episode is loading", subtitle().isVisible)

        state.onPlayInfo(playInfo())
        fake.ready()
        state.subtitleLines = json<List<SubtitleModel>>(
            """[{"content":"下一集的新字幕","from":0,"to":1000}]"""
        )
        fake.position = 4_000
        notifyPosition()
        hideControls()
        // Skip again in the new episode so the skip bar is up when its subtitles are ready.
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(overlay().isVisible)
        assertFalse("new episode subtitle shown over active skip overlay", subtitle().isVisible)
        idle(600)
        assertTrue(overlay().isVisible)
        assertFalse(subtitle().isVisible)

        idle(1300)
        assertFalse(overlay().isVisible)
        assertTrue("subtitle of new episode not restored after seek ended", subtitle().isVisible)
        assertEquals("下一集的新字幕", subtitle().text.toString())
    }

    @Test
    fun pausedSeekRestoresAtCurrentPositionOnEndAndStaysHiddenWhenPageStops() {
        serveSheets(columns = 0)
        startVod()
        setLines(
            """[{"content":"暂停时字幕一","from":1,"to":20},
                {"content":"Paused line 1","from":1,"to":20},
                {"content":"暂停时字幕二","from":20,"to":60},
                {"content":"Paused line 2","from":20,"to":60}]""",
            5_000
        )
        fake.playWhenReady = false
        fake.each { onIsPlayingChanged(false) }
        idle(600)
        assertFalse("ticker must not tick while paused", fake.player.isPlaying)
        assertTrue(subtitle().isVisible)
        hideControls()

        // Two presses from 5 s land at 25 s, inside the second pair of lines (20..60 s).
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(overlay().isVisible)
        assertFalse(subtitle().isVisible)

        idle(1300)
        assertFalse(overlay().isVisible)
        assertTrue("paused seek did not restore subtitle on hide", subtitle().isVisible)
        assertMatchesPosition()
        assertEquals("暂停时字幕二\nPaused line 2", subtitle().text.toString())

        // Leaving the page mid-seek stops playback: subtitle must not reappear afterwards.
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(overlay().isVisible)
        assertFalse(subtitle().isVisible)
        home()
        idle(1300)
        assertFalse(subtitle().isVisible)
    }

    private companion object {
        const val ASK = "https://api.bilibili.com/x/player/videoshot?index=1&aid=1&cid="
    }
}
