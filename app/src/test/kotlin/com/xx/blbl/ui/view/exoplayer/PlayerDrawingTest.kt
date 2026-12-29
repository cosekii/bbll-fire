package com.xx.blbl.ui.view.exoplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItem
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.ui.DanmakuDisplayer
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.PublicHttp
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.`when`
import org.robolectric.annotation.GraphicsMode

/** What the time bar, the curve, the preview and the danmaku draw. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerDrawingTest : PlayerViewTest() {
    private fun draw(target: View): Bitmap =
        Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
            .also { target.draw(Canvas(it)) }

    private fun showControls() {
        play(300_000)
        view.showController()
        idle(600)
    }

    @Test
    fun theTimeBarShowsPlayedAndLoaded() {
        fake.buffered = 150_000
        showControls()
        val bar = find<RoundTimeBar>(R.id.exo_progress)
        bar.setDuration(600_000)
        bar.setPosition(300_000)
        bar.setBufferedPosition(450_000)
        val picture = draw(bar)
        val middle = bar.height / 2
        val alphas = listOf(.25, .6, .9).map {
            Color.alpha(picture.getPixel((bar.width * it).toInt(), middle))
        }
        assertEquals(255, alphas[0])
        assertTrue(alphas[1] in alphas[2] + 1..254)
        assertTrue(alphas[2] > 0)
        assertEquals(Color.WHITE, picture.getPixel(bar.width / 2, middle))
        val top = middle - Look.px(12)
        assertEquals(0, Color.alpha(picture.getPixel(bar.width / 2, top)))
        bar.requestFocus()
        assertNotEquals(0, Color.alpha(draw(bar).getPixel(bar.width / 2, top)))
        bar.setDuration(0)
        assertEquals(0f, bar.x(5))
    }

    /** How well a text stands out where its letters begin when the picture is all white. */
    private fun View.onWhite(id: Int): Double {
        val text: TextView = findViewById(id)
        val place = Rect(0, text.height / 4, 1, text.height)
        (this as ViewGroup).offsetDescendantRectToMyCoords(text, place)
        val white = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        white.eraseColor(Color.WHITE)
        background.setBounds(0, 0, width, height)
        background.draw(Canvas(white))
        return ColorUtils.calculateContrast(text.currentTextColor, white.getPixel(0, place.top))
    }

    @Test
    fun theTextsCanBeReadOnAWhitePicture() {
        showControls()
        val controls = find<View>(R.id.exo_bottom_bar)
        val contrasts = listOf(
            R.id.text_title,
            R.id.text_sub_title,
            R.id.exo_position,
            R.id.exo_duration,
            R.id.tv_player_action_text,
            R.id.tv_player_summary
        ).associate { view.resources.getResourceEntryName(it) to controls.onWhite(it) }
        assertTrue("$contrasts", contrasts.values.all { it >= 4.5 })
    }

    @Test
    fun theTimeBarIsCutWhereChaptersStart() {
        showControls()
        val bar = find<RoundTimeBar>(R.id.exo_progress)
        bar.setDuration(600_000)
        bar.setPosition(0)
        val cut = { Color.alpha(draw(bar).getPixel(bar.width / 2, bar.height / 2)) }
        val whole = cut()
        view.setChapters(listOf(json("{}"), json("""{"from":300,"content":"正片"}""")))
        assertTrue(cut() > whole)
        assertEquals("正片", bar.chapterAt(300_000)?.content)
        assertNull(bar.chapterAt(299_999)?.content)
        view.hideController()
        idle(600)
        press(KEYCODE_DPAD_RIGHT)
        assertEquals("正片", find<TextView>(R.id.seek_chapter).text.toString())
    }

    @Test
    fun theCurveIsHighWhereTheCommentsAre() {
        showControls()
        val curve = find<View>(R.id.heat_bar)
        view.setHeat(FloatArray(100) { 300f }, 600_000)
        val picture = draw(curve)
        val top = curve.height / 4
        assertNotEquals(0, Color.alpha(picture.getPixel(curve.width / 2, top)))
        assertEquals(0, Color.alpha(picture.getPixel(curve.width / 4, top)))
        view.setHeat(FloatArray(10) { 300f }, 600_000)
        assertEquals(0, Color.alpha(draw(curve).getPixel(curve.width / 2, top)))
        view.setHeat(null, 0)
        assertEquals(0, Color.alpha(draw(curve).getPixel(curve.width / 2, top)))
    }

    @Test
    fun readsTheTimesOfComments() {
        val xml = """<i><d p="1.5,1,25">a</d><d p="600,1,25">b</d></i>"""
        val address = "https://api.bilibili.com/x/v1/dm/list.so?oid="
        mockStatic(PublicHttp::class.java).use { http ->
            http.`when`<String> { PublicHttp.get(address + 7) }.thenReturn(xml)
            http.`when`<String> { PublicHttp.get(address + 8) }.thenThrow(IOException())
            assertArrayEquals(floatArrayOf(1.5f, 600f), HeatBarView.load(7), 0f)
            assertNull(HeatBarView.load(8))
        }
    }

    private fun comment(rank: Int = 0, style: Int = 0): DanmakuItem = DanmakuItem(
        DanmakuItemData(
            danmakuId = 1,
            position = 0,
            content = "comment",
            mode = 1,
            textSize = 25,
            textColor = Color.RED,
            rank = rank,
            danmakuStyle = style
        )
    )

    private val displayer = mock(DanmakuDisplayer::class.java).also {
        `when`(it.density).thenReturn(2f)
    }

    private fun drawn(renderer: PremiumDanmakuRenderer, item: DanmakuItem): Set<Int> {
        val config = DanmakuConfig()
        val size = renderer.measure(item, displayer, config)
        val picture = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        renderer.draw(item, Canvas(picture), displayer, config)
        val pixels = IntArray(size.width * size.height)
        picture.getPixels(pixels, 0, size.width, 0, 0, size.width, size.height)
        return pixels.toSet()
    }

    @Test
    fun danmakuHasFewDifferentWidths() {
        val renderer = PremiumDanmakuRenderer()
        val size = renderer.measure(comment(), displayer, DanmakuConfig())
        assertEquals(0, size.width % 32)
        assertTrue(Color.RED in drawn(renderer, comment()))
    }

    @Test
    fun specialDanmakuHasAColouredOutline() {
        val renderer = PremiumDanmakuRenderer()
        val outline = { colors: Set<Int> ->
            colors.any { Color.alpha(it) == 255 && Color.blue(it) > 150 && Color.red(it) < 100 }
        }
        assertEquals(false, outline(drawn(renderer, comment())))
        assertEquals(true, outline(drawn(renderer, comment(rank = 1))))
        val mine = comment(rank = 1, style = DanmakuItemData.DANMAKU_STYLE_SELF_SEND)
        assertTrue(Color.WHITE in drawn(renderer, mine))
    }

    @Test
    fun danmakuOfTheOwnerHasAnIcon() {
        val icon = checkNotNull(app.getDrawable(R.drawable.icon_video_up))
        val renderer = UpIconRenderer(icon)
        val plain = PremiumDanmakuRenderer().measure(comment(), displayer, DanmakuConfig())
        val size = renderer.measure(comment(), displayer, DanmakuConfig())
        val iconWidth = plain.height * icon.intrinsicWidth / icon.intrinsicHeight
        assertEquals(plain.height + 24, size.height)
        assertEquals((plain.width + 60 + iconWidth).toFloat(), size.width.toFloat(), 1f)
        val colors = drawn(renderer, comment())
        assertTrue(Color.argb(102, 0, 0, 0) in colors && Color.RED in colors)
    }
}
