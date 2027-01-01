package com.xx.blbl.playback

import android.graphics.Bitmap
import android.view.KeyEvent
import android.view.View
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowCaptioningManager

/** Controller-bar scrubbing must hide subtitles from the first moment, before frames decode. */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class SubtitleScrubStartTest : PageTest() {
    private val sheet = "https://sheets/${System.nanoTime()}.png"
    private val gate = CountDownLatch(1)

    @Before
    fun loadFromFakeWeb() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        Glide.get(app).registry
            .replace(GlideUrl::class.java, InputStream::class.java, HttpGlideUrlLoader.Factory())
    }

    @After
    fun cleanUp() {
        gate.countDown()
        repeat(10) {
            Thread.sleep(10)
            idle(50)
        }
        FakeWeb.serve()
        Glide.tearDown()
    }

    private fun pv(): MyPlayerView = checkNotNull(page.playerView)

    private fun subtitle(): TextView = find(R.id.text_subtitle)

    private fun preview() = pv().children.filterIsInstance<SeekPreviewView>().first()

    private fun cbar() = pv().appController.findViewById<RoundTimeBar>(R.id.exo_progress)

    private fun answer(): FakeWeb.Page {
        val json = """{"data":{"img_x_len":4,"img_y_len":2,"index":[0,0,10,20,30,40,50,60,70],""" +
            """"image":["$sheet"]}}"""
        return FakeWeb.Page(json.toByteArray())
    }

    private fun pictures() = ByteArrayOutputStream().also {
        Bitmap.createBitmap(640, 180, Bitmap.Config.ARGB_8888)
            .compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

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

    private fun setDual() {
        state.subtitleLines = json<List<SubtitleModel>>(
            """[{"content":"中文第一行字幕测试","from":1,"to":600},
                {"content":"Second line English 123","from":1,"to":600}]"""
        )
        fake.position = 2_000
        val info = Player.PositionInfo(
            null, 0, null, null, 0, fake.position, fake.position, -1, -1
        )
        fake.each { onPositionDiscontinuity(info, info, Player.DISCONTINUITY_REASON_SEEK) }
        idle(600)
        assertTrue(subtitle().isVisible)
    }

    private fun focusTimeBar() {
        pv().showController()
        for (i in 1..15) {
            idle(100)
            val bar = pv().appController.findViewById<View>(R.id.exo_bottom_bar)
            if (pv().isControllerFullyVisible && bar.translationY == 0f) break
        }
        cbar().setDuration(fake.duration)
        cbar().setPosition(fake.position)
        if (pv().findFocus()?.id != R.id.exo_progress) {
            cbar().requestFocus()
            idle()
        }
        assertEquals(R.id.exo_progress, pv().findFocus()?.id)
        cbar().setPosition(fake.position)
    }

    private fun right(repeat: Int = 0) {
        pv().dispatchKeyEvent(
            KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, repeat)
        )
        pv().dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT))
    }

    private fun commitScrub() {
        val center = KeyEvent.KEYCODE_DPAD_CENTER
        cbar().dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, center, 0))
        cbar().dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, center))
        idle(20)
    }

    @Test
    fun scrubHidesSubtitleWhilePreviewFrameIsStillDownloading() {
        val enteredSheet = AtomicBoolean(false)
        val body = pictures()
        FakeWeb.serve(
            ASK + 11 to answer(),
            sheet to FakeWeb.Page(body, hold = {
                enteredSheet.set(true)
                gate.await(5, TimeUnit.SECONDS)
            })
        )
        startVod()
        setDual()
        focusTimeBar()

        // Videoshot metadata has arrived and its sheet download is in flight: no frame can decode yet.
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!enteredSheet.get() && System.nanoTime() < deadline) {
            idle(20)
            Thread.sleep(5)
        }
        assertTrue("sheet download started before scrub", enteredSheet.get())

        right()
        assertFalse("no preview frame yet", preview().isVisible)
        assertFalse("subtitle hidden from first scrub press", subtitle().isVisible)

        repeat(4) {
            idle(200)
            right(it + 1)
            assertFalse("subtitle stays hidden across ticks before decode", subtitle().isVisible)
        }

        gate.countDown()
        commitScrub()
        assertTrue("subtitle restored after scrub stop", subtitle().isVisible)
        assertEquals("中文第一行字幕测试\nSecond line English 123", subtitle().text.toString())
    }

    @Test
    fun scrubHidesAndRestoresSubtitleWhenPreviewSheetsUnavailable() {
        FakeWeb.serve()
        startVod()
        setDual()
        focusTimeBar()

        right()
        assertFalse(preview().isVisible)
        assertFalse(
            "subtitle hidden during scrub even without preview pictures",
            subtitle().isVisible
        )

        repeat(5) {
            idle(200)
            right(it + 1)
            assertFalse("subtitle still hidden across ticks during scrub", subtitle().isVisible)
        }

        commitScrub()
        assertTrue("subtitle restored after scrub stop", subtitle().isVisible)
        assertEquals("中文第一行字幕测试\nSecond line English 123", subtitle().text.toString())
    }

    private companion object {
        const val ASK = "https://api.bilibili.com/x/player/videoshot?index=1&aid=1&cid="
    }
}
