package com.xx.blbl.playback

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.stream.HttpGlideUrlLoader
import com.xx.blbl.FakeWeb
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.network.PlaybackLog
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.settings.SettingsFragment
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import com.xx.blbl.ui.view.exoplayer.RoundTimeBar
import com.xx.blbl.ui.view.exoplayer.SeekPreviewView
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.IdentityHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Real-page lifecycles for SeekPreviewView: none may reuse a view whose window detach shut its
 * worker down. Switching episodes or videos must not show left-behind sheets, and closing the
 * page must shut the worker down without leftover requests or error logs.
 */
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class SeekPreviewLifecycleTest : PageTest() {
    private val stamp = System.nanoTime()
    private val redSheet = "https://sheets/$stamp-red.png"
    private val blueSheet = "https://sheets/$stamp-blue.png"
    private val greenSheet = "https://sheets/$stamp-green.png"
    private val yellowSheet = "https://sheets/$stamp-yellow.png"

    private val detachCounts = IdentityHashMap<SeekPreviewView, Int>()
    private val gates = mutableListOf<CountDownLatch>()
    private val logs = CopyOnWriteArrayList<String>()
    private var beforeLogKeep: ((String) -> Unit)? = null

    private val attachWatcher = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) = Unit

        override fun onViewDetachedFromWindow(view: View) {
            val preview = view as SeekPreviewView
            detachCounts[preview] = (detachCounts[preview] ?: 0) + 1
        }
    }

    @Before
    fun servePictures() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        Glide.get(app).registry
            .replace(GlideUrl::class.java, InputStream::class.java, HttpGlideUrlLoader.Factory())
        beforeLogKeep = PlaybackLog.keep
        PlaybackLog.keep = { logs.add(it) }
    }

    @After
    fun restorePictures() {
        gates.forEach { it.countDown() }
        repeat(10) {
            Thread.sleep(10)
            idle(50)
        }
        PlaybackLog.keep = beforeLogKeep
        FakeWeb.serve()
        Glide.tearDown()
    }

    private fun askUrl(aid: Long, cid: Long) =
        "https://api.bilibili.com/x/player/videoshot?index=1&aid=$aid&cid=$cid"

    private fun answerJson(sheet: String, hold: () -> Unit = {}) = FakeWeb.Page(
        body = (
            """{"data":{"img_x_len":4,"img_y_len":2,"index":[0,0,10,20,30,40,50,60,70],""" +
                """"image":["$sheet"]}}"""
            ).toByteArray(),
        hold = hold
    )

    private fun sheetBytes(color: Int) = ByteArrayOutputStream().also {
        Bitmap.createBitmap(640, 180, Bitmap.Config.ARGB_8888).apply {
            eraseColor(color)
        }.compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private fun newGate(): CountDownLatch = CountDownLatch(1).also { gates += it }

    private fun serveAll(slowCid: Long = -1, slowGate: CountDownLatch? = null) {
        val entered = CountDownLatch(1).also { if (slowGate != null) slowEntered = it }

        fun jsonFor(sheet: String, cid: Long) = if (cid == slowCid && slowGate != null) {
            answerJson(sheet) {
                entered.countDown()
                slowGate.await(5, TimeUnit.SECONDS)
                Unit
            }
        } else {
            answerJson(sheet)
        }
        FakeWeb.serve(
            askUrl(1, 11) to jsonFor(redSheet, 11),
            askUrl(1, 12) to jsonFor(greenSheet, 12),
            askUrl(2, 22) to jsonFor(blueSheet, 22),
            askUrl(2, 14) to jsonFor(yellowSheet, 14),
            redSheet to FakeWeb.Page(sheetBytes(Color.RED)),
            blueSheet to FakeWeb.Page(sheetBytes(Color.BLUE)),
            greenSheet to FakeWeb.Page(sheetBytes(Color.GREEN)),
            yellowSheet to FakeWeb.Page(sheetBytes(Color.YELLOW))
        )
    }

    private lateinit var slowEntered: CountDownLatch

    private fun trackPreviews() {
        val manager = activity.supportFragmentManager
        val pages = (manager.fragments + listOf(page)).distinct()
        pages.filterIsInstance<PlaybackFragment>().forEach { fragment ->
            val root = fragment.view ?: return@forEach
            val player = root.findViewById<MyPlayerView>(R.id.playerView) ?: return@forEach
            val target = player.seekPreview
            if (!detachCounts.containsKey(target)) {
                detachCounts[target] = 0
                target.addOnAttachStateChangeListener(attachWatcher)
            }
        }
    }

    private fun pv(p: PlaybackFragment = page): MyPlayerView = checkNotNull(p.playerView)

    private fun preview(p: PlaybackFragment = page): SeekPreviewView = pv(p).seekPreview

    private fun fakeOf(p: PlaybackFragment): FakePlayer = players.first { it.player === p.player }

    private fun frame(view: SeekPreviewView): Bitmap? = get(view, "frame")

    private fun sheetUrl(view: SeekPreviewView): String? = get(view, "decoderUrl")

    private fun workerOf(view: SeekPreviewView) = get<ThreadPoolExecutor>(view, "worker")

    private fun sheetsReady(target: SeekPreviewView, sheet: String): Boolean {
        val sheets: Any = get<Any?>(target, "sheets") ?: return false
        return sheet in get<List<String>>(sheets, "urls")
    }

    private fun previewLogs() = logs.filter { it.startsWith("seek preview") }

    private fun waitFor(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!done() && System.nanoTime() < end) {
            Thread.sleep(5)
            idle()
        }
        assertTrue(what, done())
    }

    private fun settle() = repeat(20) {
        Thread.sleep(5)
        idle(20)
    }

    private fun down(view: View, key: Int) =
        view.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, key, 0))

    private fun up(view: View, key: Int) = view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))

    private fun readyPlayer(p: PlaybackFragment = page) {
        fakeOf(p).ready()
        idle(300)
        pv(p).requestFocus()
        idle(50)
    }

    private fun startReal(model: VideoModel = video(), p: PlaybackFragment? = null) {
        if (p == null) {
            open(Bundle().apply { putSerializable("model", model) }, false)
        }
        val current = p ?: page
        current.coordinator.onPlayInfo(playInfo())
        readyPlayer(current)
        trackPreviews()
    }

    /** D-pad fast-forward preview (SeekOverlay -> SeekPreviewView) shows [sheet]'s frame. */
    private fun expectSkipPreview(p: PlaybackFragment = page, label: String, sheet: String) {
        trackPreviews()
        val target = preview(p)
        val view = pv(p)
        assertSame("$label: preview parent is player view", view, target.parent)
        assertTrue("$label: preview attached to window", target.isAttachedToWindow)
        assertEquals("$label: active preview was detached before", 0, detachCounts[target])
        assertFalse("$label: preview worker already shut down", workerOf(target).isShutdown)
        assertFalse("$label: preview still shown before key press", target.isShown)
        assertNull("$label: old frame still kept before key press", frame(target))
        waitFor("$label: sheets of current video loaded") { sheetsReady(target, sheet) }
        fakeOf(p).position = 20_000
        down(view, KeyEvent.KEYCODE_DPAD_RIGHT)
        up(view, KeyEvent.KEYCODE_DPAD_RIGHT)
        waitFor("$label: skip preview frame did not appear") {
            target.isShown && frame(target) != null
        }
        assertEquals("$label: skip preview sheet url", sheet, sheetUrl(target))
        target.draw(Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)))
        idle(1600)
        assertFalse("$label: skip preview did not hide", target.isShown)
    }

    /** Scrubbing the controller time bar must also produce a working preview. */
    private fun expectBarPreview(p: PlaybackFragment = page, label: String, sheet: String) {
        val playerView = pv(p)
        val target = preview(p)
        val bar = playerView.appController.findViewById<RoundTimeBar>(R.id.exo_progress)
        playerView.showController()
        for (i in 1..15) {
            idle(100)
            val bottom = playerView.appController.findViewById<View>(R.id.exo_bottom_bar)
            if (playerView.isControllerFullyVisible && bottom.translationY == 0f) break
        }
        val f = fakeOf(p)
        f.position = 20_000
        bar.setDuration(f.duration)
        bar.setPosition(f.position)
        if (playerView.findFocus()?.id != R.id.exo_progress) {
            bar.requestFocus()
            idle(50)
        }
        assertEquals("$label: time bar has focus", R.id.exo_progress, playerView.findFocus()?.id)
        bar.setPosition(f.position)
        assertFalse("$label: preview already shown before scrub", target.isShown)
        waitFor("$label: sheets of current video loaded for bar") { sheetsReady(target, sheet) }
        down(playerView, KeyEvent.KEYCODE_DPAD_RIGHT)
        up(playerView, KeyEvent.KEYCODE_DPAD_RIGHT)
        waitFor("$label: bar scrub preview frame did not appear") {
            target.isShown && frame(target) != null
        }
        assertEquals("$label: bar scrub preview sheet url", sheet, sheetUrl(target))
        target.draw(Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)))
        val center = KeyEvent.KEYCODE_DPAD_CENTER
        bar.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, center, 0))
        bar.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, center))
        idle(100)
        assertFalse("$label: bar scrub preview did not hide after commit", target.isShown)
        playerView.hideController()
        idle(500)
        pv(p).requestFocus()
        idle(50)
    }

    @Test
    fun hideHomeAndScreensAboveKeepTheSamePreviewAlive() {
        serveAll()
        startReal()
        val firstPlayer = pv()
        val firstPreview = preview()
        expectSkipPreview(label = "initial skip", sheet = redSheet)
        expectBarPreview(label = "initial bar", sheet = redSheet)

        hide(true)
        idle(500)
        assertTrue("fragment hide keeps preview attached", firstPreview.isAttachedToWindow)
        hide(false)
        idle(500)
        readyPlayer()
        assertSame(firstPlayer, pv())
        assertSame(firstPreview, preview())
        expectSkipPreview(label = "after fragment hide/show", sheet = redSheet)
        activity.showScreen(SettingsFragment(), "settingsAbovePlayer")
        idle(400)
        assertTrue(page.isHidden)
        assertTrue("settings page above keeps preview attached", preview().isAttachedToWindow)
        assertEquals(0, detachCounts[preview()])

        home()
        idle(300)
        comeBack()
        idle(400)
        activity.goBack()
        idle(900)
        assertTrue("back returns to the visible player page", page.isVisible && !page.isHidden)
        readyPlayer()
        assertSame(firstPlayer, pv())
        assertSame(firstPreview, preview())
        expectSkipPreview(label = "after settings + home + back skip", sheet = redSheet)
        expectBarPreview(label = "after settings + home + back bar", sheet = redSheet)
        assertEquals(emptyList<String>(), previewLogs())
    }

    @Test
    fun stackingAnotherPlayerAndPoppingItKeepsFirstPreviewAndKillsOnlySecond() {
        serveAll()
        startReal()
        val firstPage = page
        val firstPlayer = pv()
        val firstPreview = preview()
        expectSkipPreview(label = "first page before stacking", sheet = redSheet)

        ScreenNavigator.openVideo(activity, video(aid = 2, cid = 22), false)
        idle(600)
        val secondPage = activity.supportFragmentManager.fragments
            .filterIsInstance<PlaybackFragment>()
            .first { it !== firstPage && it.isAdded }
        startReal(video(aid = 2, cid = 22), secondPage)
        val secondPreview = preview(secondPage)
        assertNotSame(firstPreview, secondPreview)
        expectSkipPreview(secondPage, "stacked second page skip", blueSheet)
        assertTrue("first preview attached while covered", firstPreview.isAttachedToWindow)
        assertEquals(0, detachCounts[firstPreview])

        secondPage.leave()
        idle(1000)
        assertNull("popped player page loses its view", secondPage.playerView)
        waitFor("popped page preview detached") { !secondPreview.isAttachedToWindow }
        assertEquals(1, detachCounts[secondPreview])
        assertTrue(workerOf(secondPreview).isShutdown)
        assertFalse(secondPreview.isShown)
        assertTrue(firstPage.isVisible && !firstPage.isHidden)
        readyPlayer(firstPage)
        assertSame(firstPlayer, pv(firstPage))
        assertSame(firstPreview, preview(firstPage))
        expectSkipPreview(firstPage, "first page after popping second skip", redSheet)
        expectBarPreview(firstPage, "first page after popping second bar", redSheet)
        assertEquals(emptyList<String>(), previewLogs())
    }

    @Test
    fun switchingEpisodesAndRelatedVideosKeepsViewAndDropsLateSheets() {
        val gate = newGate()
        serveAll(slowCid = 12, slowGate = gate)
        startReal()
        val firstPreview = preview()
        expectSkipPreview(label = "first part", sheet = redSheet)

        // EpisodePicker next-part path (PlaybackCoordinator.playNext -> playEpisode(VideoPvModel)).
        state.parts = listOf(part(11), part(12))
        state.playNext(true)
        idle(200)
        state.onPlayInfo(playInfo())
        readyPlayer()
        assertEquals(12L, state.video?.cid)
        assertTrue("part 2 reached worker", slowEntered.await(5, TimeUnit.SECONDS))

        // RelatedPanel path (leaveVideo + video = + loadVideoDetails) while part 2 pending.
        state.leaveVideo()
        state.video = video(aid = 2, cid = 22)
        state.loadVideoDetails()
        idle(200)
        state.onPlayInfo(playInfo())
        readyPlayer()
        assertSame(
            "episode and related switches keep the same SeekPreviewView",
            firstPreview,
            preview()
        )
        assertEquals(0, detachCounts[firstPreview])
        gate.countDown()
        expectSkipPreview(label = "related video after slow previous part", sheet = blueSheet)

        val parts = listOf(part(22), part(14))
        state.parts = parts
        state.playEpisode(parts[1])
        idle(200)
        state.onPlayInfo(playInfo())
        readyPlayer()
        assertEquals(14L, state.video?.cid)
        assertSame(firstPreview, preview())
        expectSkipPreview(label = "part switch on related video", sheet = yellowSheet)
        expectBarPreview(label = "part switch on related video bar", sheet = yellowSheet)
        assertEquals(emptyList<String>(), previewLogs())
    }

    private fun part(cid: Long) = VideoPvModel().apply { this.cid = cid }

    @Test
    fun detachingFragmentViewOrRecreatingActivityBuildsFreshWorkingPreview() {
        serveAll()
        startReal()
        expectSkipPreview(label = "before detach", sheet = redSheet)
        val oldPlayer = pv()
        val oldBar = oldPlayer.appController.findViewById<RoundTimeBar>(R.id.exo_progress)
        val oldPreview = preview()
        activity.supportFragmentManager.beginTransaction().detach(page).commitNow()
        idle(300)
        assertNull(page.playerView)
        assertFalse(oldPreview.isAttachedToWindow)
        assertEquals(1, detachCounts[oldPreview])
        assertTrue(workerOf(oldPreview).isShutdown)
        // Proof that reusing a detached view would lose previews: it cannot show a frame now.
        oldPreview.onScrubMove(oldBar, 20_000)
        settle()
        assertFalse("detached preview cannot show frames anymore", oldPreview.isShown)
        activity.supportFragmentManager.beginTransaction().attach(page).commitNow()
        idle(500)
        trackPreviews()
        assertNotSame(oldPlayer, pv())
        assertNotSame(oldPreview, preview())
        assertEquals(0, detachCounts[preview()])
        state.onPlayInfo(playInfo())
        readyPlayer()
        expectSkipPreview(label = "after fragment detach + attach", sheet = redSheet)
        val middlePreview = preview()

        val activityBefore = activity
        activity.recreate()
        idle(1200)
        val resumed = ActivityLifecycleMonitorRegistry.getInstance()
            .getActivitiesInStage(Stage.RESUMED)
            .filterIsInstance<MainActivity>()
            .first { it !== activityBefore }
        val found = resumed.supportFragmentManager.findFragmentByTag("videoPlayer")
        page = checkNotNull(found as PlaybackFragment?)
        idle(500)
        trackPreviews()
        assertFalse(middlePreview.isAttachedToWindow)
        assertTrue(workerOf(middlePreview).isShutdown)
        assertNotSame(middlePreview, preview())
        assertTrue("recreated preview attached to window", preview().isAttachedToWindow)
        assertEquals(0, detachCounts[preview()])
        state.video = video(aid = 2, cid = 22)
        state.onPlayInfo(playInfo())
        readyPlayer()
        expectSkipPreview(label = "after activity recreate", sheet = blueSheet)
        expectBarPreview(label = "after activity recreate bar", sheet = blueSheet)
        assertEquals(emptyList<String>(), previewLogs())
    }

    @Test
    fun closingPageDuringSlowAnswerShutsWorkerAndReopenGetsFreshPreview() {
        val gate = newGate()
        serveAll(slowCid = 12, slowGate = gate)
        startReal()
        val closedPreview = preview()
        val closedWorker = workerOf(closedPreview)
        expectSkipPreview(label = "before closing", sheet = redSheet)
        state.parts = listOf(part(11), part(12))
        state.playNext(true)
        idle(200)
        state.onPlayInfo(playInfo())
        readyPlayer()
        assertTrue("slow answer reached worker", slowEntered.await(5, TimeUnit.SECONDS))
        page.leave()
        idle(1000)
        waitFor("closed page view destroyed") { page.playerView == null }
        assertNull(page.player)
        assertFalse(closedPreview.isShown)
        assertNull(closedPreview.parent)
        assertFalse(closedPreview.isAttachedToWindow)
        assertEquals(1, detachCounts[closedPreview])
        assertTrue("closing shuts the preview worker down", closedWorker.isShutdown)
        gate.countDown()
        waitFor("shut down worker terminated after in-flight answer left") {
            closedWorker.isTerminated
        }
        assertEquals(emptyList<String>(), previewLogs())

        val asksBefore = synchronized(FakeWeb) { FakeWeb.requests.size }
        closedPreview.load(1, 99)
        settle()
        assertEquals(
            "detached view starts no new requests",
            asksBefore,
            synchronized(FakeWeb) { FakeWeb.requests.size }
        )
        assertFalse(closedPreview.isShown)

        open(Bundle().apply { putSerializable("model", video(aid = 2, cid = 22)) }, false)
        state.onPlayInfo(playInfo())
        readyPlayer()
        trackPreviews()
        assertNotSame(closedPreview, preview())
        assertEquals(0, detachCounts[preview()])
        expectSkipPreview(label = "reopened page after close", sheet = blueSheet)
        assertEquals(emptyList<String>(), previewLogs())
        assertNotNull(page.playerView)
    }
}
