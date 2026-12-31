package com.xx.blbl.playback

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.CaptioningManager
import android.widget.TextView
import androidx.core.view.children
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveDUrlModel
import com.xx.blbl.model.subtitle.SubtitleModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import com.xx.blbl.ui.view.exoplayer.RoundTimeBar
import com.xx.blbl.ui.view.exoplayer.SeekPreviewView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowCaptioningManager

/** Where text_subtitle sits on a 1080p screen in each playback state. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class SubtitlePositionTest : PageTest() {
    private fun px(id: Int) = app.resources.getDimensionPixelSize(id)

    private fun pv(): MyPlayerView = checkNotNull(page.playerView)

    private fun subtitle() = find<TextView>(R.id.text_subtitle)

    private fun margin() = (subtitle().layoutParams as ViewGroup.MarginLayoutParams).bottomMargin

    private fun rect(view: View): Rect {
        val own = IntArray(2)
        val root = IntArray(2)
        view.getLocationInWindow(own)
        page.requireView().getLocationInWindow(root)
        var ty = view.translationY
        var parent = view.parent as? View
        while (parent != null) {
            ty += parent.translationY
            parent = parent.parent as? View
        }
        val left = own[0] - root[0]
        val top = (own[1] - root[1] + ty).toInt()
        return Rect(left, top, left + view.width, top + view.height)
    }

    private fun ctlRect(id: Int) = rect(pv().appController.findViewById<View>(id))

    private fun startVod() {
        Shadow.extract<ShadowCaptioningManager>(
            app.getSystemService(CaptioningManager::class.java)
        ).setEnabled(false)
        open(Bundle().apply { putSerializable("model", video()) }, false)
        state.onPlayInfo(playInfo())
        fake.ready()
        idle(600)
        pv().setTitle("虚构测试视频标题：第七话 雨夜")
        pv().setSubTitle("UP主：测试放映员  ·  1人正在看")
    }

    private fun setLines(dual: Boolean) {
        state.subtitleLines = json<List<SubtitleModel>>(
            if (dual) {
                """[{"content":"中文第一行字幕测试","from":1,"to":10},
                    {"content":"Second line English 123","from":1,"to":10}]"""
            } else {
                """[{"content":"中文第一行字幕测试 123","from":1,"to":10}]"""
            }
        )
        fake.position = 2000
        idle(600)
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

    private fun assertNoControlOverlap() {
        val sub = rect(subtitle())
        val clear = listOf(
            R.id.view_title,
            R.id.text_title,
            R.id.text_sub_title,
            R.id.exo_time,
            R.id.exo_progress,
            R.id.view_bottom_controller,
            R.id.button_play,
            R.id.tv_player_action_text
        )
        for (id in clear) {
            if (pv().appController.findViewById<View>(id).visibility != View.VISIBLE) continue
            assertFalse(
                "subtitle $sub overlaps $id ${ctlRect(id)}",
                Rect.intersects(sub, ctlRect(id))
            )
        }
    }

    private fun assertAboveTitleAt32px() {
        val sub = rect(subtitle())
        assertNoControlOverlap()
        assertEquals(0f, subtitle().translationY)
        assertEquals(px(R.dimen.px364), margin())
        assertEquals(716, sub.bottom)
        assertEquals(32, ctlRect(R.id.view_title).top - sub.bottom)
    }

    private fun assertAtOrigin() {
        val sub = rect(subtitle())
        assertEquals(0f, subtitle().translationY)
        assertEquals(px(R.dimen.px60), margin())
        assertEquals(1020, sub.bottom)
    }

    @Test
    fun liftsOnceAboveTitleWhenControlsShowAndReturnsWhenHidden() {
        startVod()
        setLines(false)
        assertEquals(View.VISIBLE, subtitle().visibility)
        assertAtOrigin()

        showControls()
        assertEquals(View.VISIBLE, pv().appController.visibility)
        assertAboveTitleAt32px()

        hideControls()
        assertEquals(View.GONE, pv().appController.visibility)
        assertAtOrigin()
    }

    @Test
    fun staysAtOriginWhenPausedWithControlsHidden() {
        startVod()
        setLines(true)
        hideControls()
        assertEquals(View.GONE, pv().appController.visibility)
        assertAtOrigin()

        // PlayerListener calls showClock(!playing); it must not shift hidden-control subtitles.
        fake.playWhenReady = false
        fake.each { onIsPlayingChanged(false) }
        idle(100)
        assertEquals(View.GONE, pv().appController.visibility)
        assertAtOrigin()

        showControls()
        assertEquals(View.VISIBLE, pv().appController.visibility)
        assertAboveTitleAt32px()
        hideControls()
        fake.each { onIsPlayingChanged(false) }
        idle(100)
        assertEquals(View.GONE, pv().appController.visibility)
        assertAtOrigin()
    }

    @Test
    fun staysAboveTitleWhenSwitchingNextEpisodeWithControlsShown() {
        startVod()
        setLines(false)
        showControls()

        state.autoplay = true
        state.playlist = listOf(video(aid = 2, cid = 22))
        state.playNext(true)
        idle(200)
        assertEquals(View.GONE, subtitle().visibility)
        assertEquals(View.VISIBLE, pv().appController.visibility)

        state.onPlayInfo(playInfo())
        fake.ready()
        state.subtitleLines = json<List<SubtitleModel>>(
            """[{"content":"下一集的虚构字幕","from":1,"to":10}]"""
        )
        fake.position = 2000
        idle(600)
        assertEquals(View.VISIBLE, subtitle().visibility)
        assertEquals("下一集的虚构字幕", subtitle().text.toString())
        assertAboveTitleAt32px()

        hideControls()
        assertAtOrigin()
    }

    @Test
    fun sitsAboveLiveControlsWithoutOverlap() {
        Shadow.extract<ShadowCaptioningManager>(
            app.getSystemService(CaptioningManager::class.java)
        ).setEnabled(false)
        open(
            Bundle().apply {
                putSerializable(
                    "model",
                    json<VideoModel>(
                        """{"aid":6,"title":"虚构直播间","redirect_url":"https://live.bilibili.com/6"}"""
                    )
                )
            },
            false
        )
        state.liveStreams = json<List<LiveDUrlModel>>("""[{"url":"https://l/1"}]""")
        page.playLive()
        fake.ready()
        idle(600)

        showControls()
        assertEquals(
            View.GONE,
            pv().appController.findViewById<View>(R.id.exo_progress).visibility
        )
        assertEquals(
            View.GONE,
            pv().appController.findViewById<View>(R.id.exo_time).visibility
        )

        setLines(true)
        assertTrue(subtitle().isShown)
        assertEquals(0f, subtitle().translationY)
        assertEquals(px(R.dimen.px364), margin())
        val sub = rect(subtitle())
        assertEquals(716, sub.bottom)
        assertEquals(785, ctlRect(R.id.view_title).top)
        assertNoControlOverlap()
        assertFalse(Rect.intersects(sub, ctlRect(R.id.heat_bar)))

        // Playing callback used to reset translationY while leaving bottomMargin lifted.
        fake.playWhenReady = true
        fake.each { onIsPlayingChanged(true) }
        idle(100)
        assertEquals(px(R.dimen.px364), margin())
        assertEquals(716, rect(subtitle()).bottom)

        hideControls()
        assertAtOrigin()
    }

    @Test
    fun dualAndMaxFontStayAboveTitleWhenControlsShown() {
        startVod()
        setLines(true)
        showControls()
        assertEquals(2, subtitle().lineCount)
        assertEquals(45f, subtitle().textSize, 0.5f)
        assertTrue(subtitle().height > 120)
        assertAboveTitleAt32px()
        hideControls()
        assertAtOrigin()

        // Maximum subtitle size from settings goes through loadPreferences and onViewCreated.
        preferences.edit().putInt("subtitleTextSize", 60).commit()
        startVod()
        assertEquals(60f, state.subtitleSize, 0.5f)
        setLines(false)
        assertEquals(60f, subtitle().textSize, 0.5f)
        showControls()
        assertEquals(1, subtitle().lineCount)
        assertAboveTitleAt32px()

        setLines(true)
        assertEquals(2, subtitle().lineCount)
        assertAboveTitleAt32px()
        hideControls()
        assertAtOrigin()
    }

    @Test
    fun measuresSubtitleAndPreviewBoxWhenScrubbingControllerBar() {
        startVod()
        fake.position = 300_000
        setLines(true)
        showControls()

        val cbar = pv().appController.findViewById<RoundTimeBar>(R.id.exo_progress)
        val preview = pv().children.filterIsInstance<SeekPreviewView>().first()
        preview.onScrubMove(cbar, 300_000)
        pv().appController.findViewById<View>(R.id.view_title).alpha = 0f
        pv().appController.findViewById<View>(R.id.exo_time).alpha = 0f
        val box = drawPreviewFrame(preview)

        assertEquals(0f, subtitle().translationY)
        assertEquals(px(R.dimen.px364), margin())
        val sub = rect(subtitle())
        assertEquals(716, sub.bottom)
        assertFalse(Rect.intersects(sub, ctlRect(R.id.exo_progress)))
        assertFalse(Rect.intersects(sub, ctlRect(R.id.view_bottom_controller)))
        assertEquals(596f, box.top, 0.5f)
        assertEquals(830f, box.bottom, 0.5f)
        val thumb = Rect(box.left.toInt(), box.top.toInt(), box.right.toInt(), box.bottom.toInt())
        assertTrue("thumbnail $thumb would overlap subtitle slot $sub", Rect.intersects(sub, thumb))
        assertTrue("subtitle stays above controls", sub.bottom < ctlRect(R.id.view_title).top)

        preview.visibility = View.VISIBLE
        assertFalse("subtitle shown over the preview picture", subtitle().isShown)

        preview.end()
        idle(50)
        assertTrue("subtitle not restored after preview ended", subtitle().isShown)
        assertEquals(sub, rect(subtitle()))
    }

    @Test
    fun measuresSubtitleWhenSkipOverlayPreviewShowsWithControlsHidden() {
        startVod()
        setLines(false)
        hideControls()

        assertEquals(View.GONE, pv().appController.visibility)
        assertAtOrigin()
        val subSingle = rect(subtitle())
        val preview = pv().children.filterIsInstance<SeekPreviewView>().first()
        val right = KeyEvent.KEYCODE_DPAD_RIGHT
        pv().dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, right, 0))
        pv().dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_UP, right, 0))
        idle(50)

        val boxSingle = drawPreviewFrame(preview)
        val thumbSingle = Rect(
            boxSingle.left.toInt(),
            boxSingle.top.toInt(),
            boxSingle.right.toInt(),
            boxSingle.bottom.toInt()
        )
        assertEquals(664f, boxSingle.top, 0.5f)
        assertEquals(898f, boxSingle.bottom, 0.5f)
        assertEquals(935, subSingle.top)
        assertEquals(1020, subSingle.bottom)
        assertFalse(
            "single line slot stays below the skip thumbnail",
            Rect.intersects(subSingle, thumbSingle)
        )

        idle(1200)
        state.subtitleLines = json<List<SubtitleModel>>(
            """[{"content":"中文第一行字幕测试","from":0,"to":1000},
                {"content":"Second line English 123","from":0,"to":1000}]"""
        )
        fake.position = 300_000
        idle(600)
        hideControls()
        assertAtOrigin()
        val subDual = rect(subtitle())
        val seekBar = pv().findViewById<View>(R.id.seek_bar)
        pv().dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, right, 0))
        pv().dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_UP, right, 0))
        idle(50)

        assertFalse("skip overlay up but subtitle still shown", subtitle().isShown)
        val boxDual = drawPreviewFrame(preview)
        val thumbDual = Rect(
            boxDual.left.toInt(),
            boxDual.top.toInt(),
            boxDual.right.toInt(),
            boxDual.bottom.toInt()
        )
        assertEquals(870, subDual.top)
        assertEquals(1020, subDual.bottom)
        assertEquals(976, rect(seekBar).top)
        assertEquals(1032, rect(seekBar).bottom)
        // The slot would overlap both the skip bar and the thumbnail, so it stays hidden.
        assertTrue(Rect.intersects(subDual, rect(seekBar)))
        assertTrue(Rect.intersects(subDual, thumbDual))

        idle(1200)
        assertTrue("subtitle not restored after skip overlay hid", subtitle().isShown)
        assertAtOrigin()
    }

    private fun drawPreviewFrame(preview: SeekPreviewView): RectF {
        val frame = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.MAGENTA)
        }
        SeekPreviewView::class.java.getDeclaredField("frame").apply { isAccessible = true }
            .set(preview, frame)
        SeekPreviewView::class.java.getDeclaredField("picture").apply { isAccessible = true }.let {
            (it.get(preview) as Paint).shader =
                BitmapShader(frame, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        preview.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        )
        preview.layout(0, 0, 1920, 1080)
        preview.draw(Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)))
        val field =
            SeekPreviewView::class.java.getDeclaredField("box").apply { isAccessible = true }
        return RectF(field.get(preview) as RectF)
    }
}
