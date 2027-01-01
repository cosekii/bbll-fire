package com.xx.blbl.playback

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.CaptioningManager
import android.view.accessibility.CaptioningManager.CaptionStyle
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.graphics.ColorUtils
import androidx.media3.common.text.Cue
import androidx.media3.ui.SubtitleView
import com.xx.blbl.R
import com.xx.blbl.model.subtitle.SubtitleModel
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.playback.SubtitleStyle
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowCaptioningManager

/** Renders the real player page over white, black and patterned video to check U9 contrast. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class SubtitleDrawingTest : PageTest() {
    private val samples = File("build/subtitle-samples").apply { mkdirs() }

    private fun save(name: String, bmp: Bitmap) {
        FileOutputStream(File(samples, name)).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun solid(color: Int): Bitmap =
        Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun patterned(): Bitmap {
        val bmp = solid(Color.WHITE)
        val colors = intArrayOf(
            Color.WHITE,
            Color.YELLOW,
            Color.CYAN,
            Color.RED,
            Color.GREEN,
            Color.MAGENTA,
            Color.BLUE,
            0xFF888888.toInt()
        )
        for (y in 0 until 1080 step 60) {
            for (x in 0 until 1920 step 80) {
                val c = colors[(x / 80 + y / 60 * 3) % colors.size]
                for (yy in y until minOf(y + 60, 1080)) {
                    for (xx in x until minOf(x + 80, 1920)) bmp.setPixel(xx, yy, c)
                }
            }
        }
        return bmp
    }

    private fun windowRect(view: View, root: View): IntArray {
        val own = IntArray(2)
        val parent = IntArray(2)
        view.getLocationInWindow(own)
        root.getLocationInWindow(parent)
        val left = own[0] - parent[0]
        val top = own[1] - parent[1]
        return intArrayOf(left, top, left + view.width, top + view.height)
    }

    private fun renderPicture(picture: Bitmap): Bitmap {
        val root = page.requireView()
        val pv = requireNotNull(page.playerView)
        val shutter = pv.findViewById<View>(androidx.media3.ui.R.id.exo_shutter)
        val oldRootBg = root.background
        val oldShutterBg = shutter?.background
        val oldShutterVis = shutter?.visibility
        root.background = null
        shutter?.background = BitmapDrawable(app.resources, picture)
        shutter?.visibility = View.VISIBLE
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1920, 1080)
        val bmp = solid(Color.BLACK)
        root.draw(Canvas(bmp))
        root.background = oldRootBg
        if (shutter != null && oldShutterBg != null) shutter.background = oldShutterBg
        if (shutter != null && oldShutterVis != null) shutter.visibility = oldShutterVis
        return bmp
    }

    private data class Reading(
        val textColor: Int,
        val adjacentBg: Int,
        val adjacentContrast: Double,
        val minFillContrast: Double,
        val glyphs: Int,
        val rect: IntArray
    )

    /** Contrast of text fill color against the background right next to its glyphs, per U9. */
    private fun readInside(shown: Bitmap, rect: IntArray, textColor: Int): Reading {
        val left = rect[0].coerceIn(0, 1919)
        val right = rect[2].coerceIn(left + 1, 1920)
        val top = rect[1].coerceIn(0, 1079)
        val bottom = rect[3].coerceIn(top + 1, 1080)
        val fills = HashMap<Int, Int>()
        val glyphs = ArrayList<Int>()
        for (y in top until bottom) {
            for (x in left until right) {
                val c = shown.getPixel(x, y)
                fills[c] = (fills[c] ?: 0) + 1
                if (c == textColor) glyphs += y * 1920 + x
            }
        }
        val ring = HashMap<Int, Int>()
        for (pos in glyphs) {
            val cx = pos % 1920
            val cy = pos / 1920
            for (dy in -3..3) {
                for (dx in -3..3) {
                    if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) < 2) continue
                    val nx = (cx + dx).coerceIn(left, right - 1)
                    val ny = (cy + dy).coerceIn(top, bottom - 1)
                    val nc = shown.getPixel(nx, ny)
                    if (nc != textColor) ring[nc] = (ring[nc] ?: 0) + 1
                }
            }
        }
        val adjacentBg = ring.maxByOrNull { it.value }?.key ?: textColor
        val pureFills = fills.filterKeys { it != textColor && (fills[it] ?: 0) >= 500 }.keys
        val minFill = pureFills.minOfOrNull { ColorUtils.calculateContrast(textColor, it) }
            ?: ColorUtils.calculateContrast(textColor, adjacentBg)
        return Reading(
            textColor,
            adjacentBg,
            ColorUtils.calculateContrast(textColor, adjacentBg),
            minFill,
            glyphs.size,
            intArrayOf(left, top, right, bottom)
        )
    }

    private fun fmt(color: Int) = String.format("#%08X", color)

    private fun boxColorOf(tv: TextView) = (tv.background as? GradientDrawable)?.color?.defaultColor

    private fun showCc(dual: Boolean, controls: Boolean): TextView {
        state.subtitleLines = if (dual) {
            json<List<SubtitleModel>>(
                """[{"content":"中文第一行字幕测试","from":0,"to":10},
                    {"content":"Second line English 123","from":0,"to":10}]"""
            )
        } else {
            json<List<SubtitleModel>>(
                """[{"content":"中文第一行字幕测试 123","from":0,"to":10}]"""
            )
        }
        fake.position = 2000
        val pv = requireNotNull(page.playerView)
        if (controls) pv.showController() else pv.hideController()
        onControls.onVisibilityChanged(if (controls) View.VISIBLE else View.GONE)
        idle(800)
        return find(R.id.text_subtitle)
    }

    @Test
    fun ccSubtitlesMeetU9OnWhiteBlackAndPattern() {
        open(android.os.Bundle().apply { putSerializable("model", video()) }, false)
        state.onPlayInfo(playInfo())
        fake.ready()
        idle(600)
        val shadow = Shadow.extract<ShadowCaptioningManager>(
            app.getSystemService(CaptioningManager::class.java)
        )
        shadow.setEnabled(false)
        val pictures = listOf(
            Triple("white", solid(Color.WHITE), 1),
            Triple("black", solid(Color.BLACK), 2),
            Triple("pattern", patterned(), 3)
        )
        val summary = LinkedHashMap<String, Double>()
        var minGlyphs = Int.MAX_VALUE
        for ((name, picture) in pictures) {
            for (dual in listOf(false, true)) {
                for (controls in listOf(false, true)) {
                    val sub = showCc(dual, controls)
                    val root = page.requireView()
                    val rect = windowRect(sub, root)
                    val shown = renderPicture(picture)
                    val r = readInside(shown, rect, sub.currentTextColor)
                    minGlyphs = minOf(minGlyphs, r.glyphs)
                    val tag = "$name-${if (dual) "dual" else "single"}-" +
                        if (controls) "ctrl" else "plain"
                    summary["$tag/adjacent"] = r.adjacentContrast
                    summary["$tag/minFill"] = r.minFillContrast
                    println(
                        "SUBTITLE-MEASURE cc-$tag rect=${r.rect.toList()} " +
                            "fg=${fmt(r.textColor)} adjBg=${fmt(r.adjacentBg)} " +
                            "adjContrast=%.2f minFillContrast=%.2f glyphs=${r.glyphs} ".format(
                                r.adjacentContrast,
                                r.minFillContrast
                            ) +
                            "sizePx=${sub.textSize} layoutTop=${sub.top} layoutBottom=${sub.bottom}"
                    )
                    save("cc-$tag.png", shown)
                }
            }
        }
        assertTrue("text must be drawn, minGlyphs=$minGlyphs", minGlyphs > 1000)
        val below = summary.filterValues { it < 4.5 }
        assertTrue("contrasts below 4.5: $below (all: $summary)", below.isEmpty())
    }

    @Test
    fun customSystemCaptionStyleWinsForCcSubtitle() {
        val cm = app.getSystemService(CaptioningManager::class.java)
        val shadow = Shadow.extract<ShadowCaptioningManager>(cm)
        shadow.setEnabled(true)
        shadow.setUserStyle(
            Color.YELLOW,
            Color.BLUE,
            CaptionStyle.EDGE_TYPE_NONE,
            Color.RED,
            Color.TRANSPARENT,
            null
        )
        open(android.os.Bundle().apply { putSerializable("model", video()) }, false)
        state.onPlayInfo(playInfo())
        fake.ready()
        idle(600)
        val sub = showCc(dual = false, controls = false)
        val shown = renderPicture(solid(Color.WHITE))
        val r = readInside(shown, windowRect(sub, page.requireView()), sub.currentTextColor)
        println(
            "SUBTITLE-MEASURE cc-sysCustom fg=${fmt(r.textColor)} adjBg=${fmt(r.adjacentBg)} " +
                "contrast=%.2f".format(r.adjacentContrast)
        )
        assertEquals(Color.YELLOW, sub.currentTextColor)
        assertEquals(Color.BLUE, (sub.background as? GradientDrawable)?.color?.defaultColor)
        assertEquals(Color.YELLOW, r.textColor)
        assertEquals(Color.BLUE, r.adjacentBg)
        assertTrue(r.glyphs > 1000)
        assertTrue(r.adjacentContrast >= 4.5)
        save("cc-sysCustom.png", shown)
        shadow.setEnabled(false)
    }

    @Test
    fun systemCaptionStyleChangeAppliesWhenReturningToPage() {
        open()
        val cm = app.getSystemService(CaptioningManager::class.java)
        val shadow = Shadow.extract<ShadowCaptioningManager>(cm)
        shadow.setEnabled(false)
        page.onResume()
        val sub = find<TextView>(R.id.text_subtitle)
        assertEquals(Color.WHITE, sub.currentTextColor)
        assertEquals(0xB3000000.toInt(), boxColorOf(sub))

        shadow.setUserStyle(
            Color.YELLOW,
            Color.BLUE,
            CaptionStyle.EDGE_TYPE_NONE,
            Color.RED,
            Color.TRANSPARENT,
            null
        )
        shadow.setEnabled(true)
        page.onResume()
        assertEquals(Color.YELLOW, sub.currentTextColor)
        assertEquals(Color.BLUE, boxColorOf(sub))

        shadow.setEnabled(false)
        page.onResume()
        assertEquals(Color.WHITE, sub.currentTextColor)
        assertEquals(0xB3000000.toInt(), boxColorOf(sub))
        assertEquals(45f, sub.textSize)
    }

    @Test
    fun media3SubtitleViewDefaultAndUserStyleRender() {
        open(android.os.Bundle().apply { putSerializable("model", video()) }, false)
        state.subtitleLines = emptyList()
        idle(600)
        val root = page.requireView()
        val sv = requireNotNull(page.playerView).findViewById<SubtitleView>(
            androidx.media3.ui.R.id.exo_subtitles
        )
        val cm = app.getSystemService(CaptioningManager::class.java)
        val shadow = Shadow.extract<ShadowCaptioningManager>(cm)
        val white = solid(Color.WHITE)
        val black = solid(Color.BLACK)
        val pattern = patterned()
        val checks = mutableMapOf<String, Double>()
        for (mode in listOf("sysOff", "sysOnCustom")) {
            if (mode == "sysOnCustom") {
                shadow.setEnabled(true)
                shadow.setUserStyle(
                    Color.YELLOW,
                    Color.BLUE,
                    CaptionStyle.EDGE_TYPE_NONE,
                    Color.RED,
                    Color.TRANSPARENT,
                    null
                )
            } else {
                shadow.setEnabled(false)
            }
            sv.setUserDefaultStyle()
            sv.setUserDefaultTextSize()
            for ((name, picture) in listOf(
                Triple("white", white, 1),
                Triple("black", black, 2),
                Triple("pattern", pattern, 3)
            )) {
                for (dual in listOf(false, true)) {
                    val text = if (dual) {
                        "中文第一行字幕测试\nSecond line English 123"
                    } else {
                        "中文第一行字幕测试 123"
                    }
                    sv.setCues(listOf(Cue.Builder().setText(text).build()))
                    val shown = renderPicture(picture)
                    sv.setCues(emptyList())
                    val under = renderPicture(picture)
                    val bounds = changedBounds(under, shown)
                    val fg = if (mode == "sysOff") Color.WHITE else Color.YELLOW
                    val box = intArrayOf(bounds[0], bounds[1], bounds[2] + 1, bounds[3] + 1)
                    val r = readInside(shown, box, fg)
                    checks["sv-$mode-$name-${if (dual) "dual" else "single"}"] = r.adjacentContrast
                    println(
                        "SUBTITLE-MEASURE sv-$mode-$name-dual=$dual bounds=${r.rect.toList()} " +
                            "fg=${fmt(r.textColor)} adjBg=${fmt(r.adjacentBg)} " +
                            "contrast=%.2f".format(r.adjacentContrast)
                    )
                    if (mode == "sysOff") {
                        save("sv-$name-${if (dual) "dual" else "single"}.png", shown)
                    }
                    assertTrue("glyphs drawn for $mode $name $dual", r.glyphs > 1000)
                }
            }
        }
        shadow.setEnabled(false)
        assertTrue("SubtitleView contrasts: $checks", checks.values.all { it >= 4.5 })
    }

    private fun changedBounds(under: Bitmap, shown: Bitmap): IntArray {
        var minX = 1920
        var minY = 1080
        var maxX = 0
        var maxY = 0
        for (y in 0 until 1080) {
            for (x in 0 until 1920) {
                if (shown.getPixel(x, y) != under.getPixel(x, y)) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        assertTrue("nothing changed between cue and no cue", minX <= maxX)
        return intArrayOf(minX, minY, maxX, maxY)
    }

    /** The 描边/加粗 options render a dark edge and wider strokes over a bright picture. */
    @Test
    fun edgeOptionsDrawOutlineAndBoldOnWhiteWhenSystemCaptionsOff() {
        open(android.os.Bundle().apply { putSerializable("model", video()) }, false)
        state.onPlayInfo(playInfo())
        fake.ready()
        idle(600)
        Shadow.extract<ShadowCaptioningManager>(app.getSystemService(CaptioningManager::class.java))
            .setEnabled(false)
        val sub = showCc(dual = false, controls = false)

        fun scan(a: Bitmap, b: Bitmap? = null, keep: (Int, Int) -> Boolean): Int {
            val r = windowRect(sub, page.requireView())
            return (r[1] until r[3]).sumOf { y ->
                (r[0] until r[2]).count { x -> keep(a.getPixel(x, y), b?.getPixel(x, y) ?: 0) }
            }
        }

        val before = renderPicture(solid(Color.WHITE))
        val glyphs = scan(before) { c, _ -> c == sub.currentTextColor }
        save("edge-default-white.png", before)

        Look.prefs(activity).edit().putInt("subtitleEdge", 1).commit()
        SubtitleStyle.apply(sub)
        val outlined = renderPicture(solid(Color.WHITE))
        val darker = scan(outlined, before) { c, old -> Color.red(c) < Color.red(old) }
        assertTrue("outline darkens an edge, darker=$darker glyphs=$glyphs", darker > glyphs / 4)
        save("edge-outline-white.png", outlined)

        Look.prefs(activity).edit().putInt("subtitleEdge", 2).commit()
        SubtitleStyle.apply(sub)
        val bolded = renderPicture(solid(Color.WHITE))
        val brighter = scan(before, bolded) { old, c -> Color.red(old) < Color.red(c) }
        val message = "bold widens the glyphs, brighter=$brighter glyphs=$glyphs"
        assertTrue(message, brighter > glyphs / 4)
        save("edge-bold-white.png", bolded)
    }

    @Test
    fun subtitleStyleHelperHonorsSystemWhenEnabledAndDefaultWhenOff() {
        open()
        val tv = AppCompatTextView(activity)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 45f)
        val cm = app.getSystemService(CaptioningManager::class.java)
        val shadow = Shadow.extract<ShadowCaptioningManager>(cm)
        val defaultBg = 0xFFB3000000.toInt()
        val originalTypeface = tv.typeface

        shadow.setUserStyle(Color.YELLOW, Color.BLUE, 1, Color.RED, Color.GREEN, null)
        shadow.setEnabled(false)
        SubtitleStyle.apply(tv)
        assertEquals(Color.WHITE, tv.currentTextColor)
        assertEquals(defaultBg, boxColorOf(tv))
        assertEquals(0f, tv.paint.shadowLayerRadius)
        assertEquals(originalTypeface, tv.typeface)

        val edgeTypes = listOf(
            CaptionStyle.EDGE_TYPE_NONE,
            CaptionStyle.EDGE_TYPE_OUTLINE,
            CaptionStyle.EDGE_TYPE_DROP_SHADOW,
            CaptionStyle.EDGE_TYPE_RAISED,
            CaptionStyle.EDGE_TYPE_DEPRESSED,
            99
        )
        for (edge in edgeTypes) {
            shadow.setEnabled(true)
            shadow.setUserStyle(
                Color.YELLOW,
                Color.BLUE,
                edge,
                Color.RED,
                Color.TRANSPARENT,
                null
            )
            SubtitleStyle.apply(tv)
            assertEquals(Color.YELLOW, tv.currentTextColor)
            assertEquals(Color.BLUE, boxColorOf(tv))
            assertEquals(originalTypeface, tv.typeface)
            if (edge == CaptionStyle.EDGE_TYPE_NONE || edge == 99) {
                assertEquals(0f, tv.paint.shadowLayerRadius)
            } else {
                assertTrue("edge $edge should draw shadow radius", tv.paint.shadowLayerRadius > 0f)
                assertEquals(Color.RED, tv.paint.shadowLayerColor)
            }
        }

        shadow.setUserStyle(
            Color.YELLOW,
            Color.BLUE,
            CaptionStyle.EDGE_TYPE_NONE,
            Color.RED,
            Color.GREEN,
            "monospace"
        )
        SubtitleStyle.apply(tv)
        assertEquals(Color.GREEN, boxColorOf(tv))
        assertEquals(Typeface.create("monospace", 0), tv.typeface)
        // Both window and background transparent -> no background drawable.
        shadow.setUserStyle(
            Color.YELLOW,
            0x00010000,
            CaptionStyle.EDGE_TYPE_NONE,
            Color.RED,
            0x00010000,
            "sans-serif"
        )
        shadow.setUserStyle(
            Color.YELLOW,
            0x80000000.toInt(),
            CaptionStyle.EDGE_TYPE_NONE,
            Color.RED,
            Color.TRANSPARENT,
            null
        )
        SubtitleStyle.apply(tv)
        assertEquals(0x80000000.toInt(), boxColorOf(tv))
        assertEquals(0f, tv.paint.shadowLayerRadius)
        shadow.setEnabled(false)
        shadow.setUserStyle(Color.WHITE, Color.BLACK, 0, Color.BLACK, 0x00010000, null)
    }
}
