package com.xx.blbl.ui.view.exoplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import android.view.View
import androidx.core.view.children
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.stream.HttpGlideUrlLoader
import com.xx.blbl.FakeWeb
import com.xx.blbl.R
import com.xx.blbl.network.PlaybackLog
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val ASK = "https://api.bilibili.com/x/player/videoshot?index=1&aid=1&cid="

/** The picture over the time bar, from the answer of the server to the decoded cell. */
class SeekPreviewViewTest : PlayerViewTest() {
    /** New for every test, because Glide keeps what it has fetched. */
    private val sheet = "https://sheets/${System.nanoTime()}.png"
    private val preview get() = view.children.first { it is SeekPreviewView }
    private val asked get() = synchronized(FakeWeb) { FakeWeb.requests.map { "${it.url}" } }

    /** [FakeWeb] stands in for the HTTP client of the system. */
    @Before
    fun loadFromFakeWeb() {
        val loader = HttpGlideUrlLoader.Factory()
        Glide.get(app).registry
            .replace(GlideUrl::class.java, InputStream::class.java, loader)
    }

    @After
    fun loadAsBefore() = Glide.tearDown()

    private fun answer(columns: Int, starts: String = "[0,0,10,20,30,40,50,60,70]") = FakeWeb.Page(
        """{"data":{"img_x_len":$columns,"img_y_len":2,"index":$starts,"image":["$sheet"]}}"""
            .toByteArray()
    )

    private fun pictures() = ByteArrayOutputStream().also {
        Bitmap.createBitmap(640, 180, Bitmap.Config.ARGB_8888)
            .compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    /** The work happens on other threads, which answer on this one. */
    private fun waitFor(done: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!done() && System.nanoTime() < end) {
            Thread.sleep(5)
            idle()
        }
        assertTrue(done())
    }

    /** For what must not happen: by now it would have. */
    private fun settle() = repeat(40) {
        Thread.sleep(5)
        idle()
    }

    @Test
    fun showsThePictureAboveTheSkipBar() {
        FakeWeb.serve(ASK + 7 to answer(4), sheet to FakeWeb.Page(pictures()))
        play(20_000)
        view.loadSeekPreview(1, 7)
        waitFor { ASK + 7 in asked }
        settle()
        assertFalse(sheet in asked)
        down(KEYCODE_DPAD_RIGHT)
        waitFor { preview.isShown }
        assertEquals(1f, find<View>(R.id.view_title).alpha)
        preview.draw(Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)))
        down(KEYCODE_DPAD_RIGHT, 1)
        settle()
        assertEquals("one sheet for every cell", 1, asked.count { it == sheet })
        idle(1500)
        assertFalse(preview.isShown)
        view.loadSeekPreview(1, 7)
        settle()
        assertEquals(1, asked.count { it == ASK + 7 })
    }

    @Test
    fun takesThePlaceOfTheTitleAboveTheTimeBar() {
        FakeWeb.serve(ASK + 7 to answer(4), sheet to FakeWeb.Page(pictures()))
        play(20_000)
        view.showController()
        idle(600)
        view.loadSeekPreview(1, 7)
        waitFor { sheet in asked }
        press(KEYCODE_DPAD_UP, KEYCODE_DPAD_UP)
        assertEquals(R.id.exo_progress, focusedId())
        down(KEYCODE_DPAD_LEFT)
        waitFor { preview.isShown }
        assertEquals(0f, find<View>(R.id.view_title).alpha)
        assertEquals(0f, find<View>(R.id.exo_time).alpha)
        preview.draw(Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)))
        idle(1500)
        assertFalse(preview.isShown)
        assertEquals(1f, find<View>(R.id.view_title).alpha)
    }

    @Test
    fun staysHiddenWithoutPictures() {
        FakeWeb.serve(ASK + 7 to answer(0), ASK + 8 to answer(4, "[]"), ASK + 9 to answer(4))
        play(20_000)
        for (cid in 6L..9L) {
            view.loadSeekPreview(1, cid)
            settle()
            down(KEYCODE_DPAD_RIGHT)
            settle()
            assertFalse("$cid", preview.isShown)
            idle(1500)
        }
        assertFalse(sheet in asked)
    }

    private fun keepLogs(logs: MutableList<String>, onLog: () -> Unit = {}): () -> Unit {
        val before = PlaybackLog.keep
        PlaybackLog.keep = {
            logs.add(it)
            onLog()
        }
        return { PlaybackLog.keep = before }
    }

    @Test
    fun staysQuietWhenDestroyedBeforeTheAnswerArrives() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        FakeWeb.serve(
            ASK + 7 to FakeWeb.Page("""{"data":null}""".toByteArray(), hold = {
                entered.countDown()
                release.await(5, TimeUnit.SECONDS)
            })
        )
        val logs = CopyOnWriteArrayList<String>()
        val logged = CountDownLatch(1)
        val stopKeeping = keepLogs(logs) { logged.countDown() }
        try {
            play(20_000)
            view.loadSeekPreview(1, 7)
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            view.destroy()
            release.countDown()
            logged.await(300, TimeUnit.MILLISECONDS)
            assertEquals(emptyList<String>(), logs)
        } finally {
            stopKeeping()
            release.countDown()
        }
    }

    @Test
    fun skipsSheetsOfEpisodesAlreadyLeftBehind() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        FakeWeb.serve(
            ASK + 7 to FakeWeb.Page("""{"data":null}""".toByteArray(), hold = {
                entered.countDown()
                release.await(5, TimeUnit.SECONDS)
            }),
            ASK + 8 to answer(4),
            ASK + 9 to answer(4),
            sheet to FakeWeb.Page(pictures())
        )
        val logs = CopyOnWriteArrayList<String>()
        val stopKeeping = keepLogs(logs)
        try {
            play(20_000)
            view.loadSeekPreview(1, 7)
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            view.loadSeekPreview(1, 8)
            view.loadSeekPreview(1, 9)
            release.countDown()
            waitFor { ASK + 9 in asked }
            settle()
            assertEquals(listOf(ASK + 7, ASK + 9), asked.filter { it.startsWith(ASK) })
            assertEquals(emptyList<String>(), logs)
        } finally {
            stopKeeping()
            release.countDown()
        }
    }
}
