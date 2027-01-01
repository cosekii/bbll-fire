package com.xx.blbl.ui.view.exoplayer

import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.view.children
import com.xx.blbl.R
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DmSwitchIconTest : PlayerIconTestBase() {
    @Test
    fun switchingDanmakuKeepsResourceIdsLabelsAndButtonOrder() {
        play()
        view.showController()
        idle(500)
        val row = find<View>(R.id.button_dm_switch).parent as ViewGroup
        val order = row.children.map { it.id }.filter { it != View.NO_ID }.toList()
        assertEquals(EXPECTED_ORDER, order)

        find<ImageView>(R.id.button_dm_switch).requestFocus()
        idle(200)
        bar.showDanmakuOn(true)
        assertEquals(R.drawable.icon_dm_enable, picture(R.id.button_dm_switch))
        assertEquals(app.getString(R.string.dm_close), contentLabel(R.id.button_dm_switch))
        assertEquals(app.getString(R.string.dm_close), textOf(R.id.tv_player_action_text))
        bar.showDanmakuOn(false)
        assertEquals(R.drawable.icon_dm_disable, picture(R.id.button_dm_switch))
        assertEquals(app.getString(R.string.dm_open), contentLabel(R.id.button_dm_switch))
        assertEquals(app.getString(R.string.dm_open), textOf(R.id.tv_player_action_text))
    }

    @Test
    fun danmakuOnIsCharacterShapedNotSubtitleBoxAndMatchesStrokeWeight() {
        play()
        view.showController()
        idle(500)
        bar.showDanmakuOn(true)
        val dmBmp = renderIcon(R.id.button_dm_switch)
        val subBmp = renderIcon(R.id.button_subtitle)
        val subFrame = frameCoverage(subBmp)
        assertTrue("subtitle should stay a box frame, got $subFrame", subFrame > 0.75)

        val dm = measureIcon(dmBmp)
        assertTrue(
            "dm ON border coverage=${frameCoverage(dmBmp)} (subtitle box is ~0.86)",
            frameCoverage(dmBmp) < 0.35
        )
        assertTrue(
            "dm ON size=${dm.wPct}x${dm.hPct} run=${dm.medRun} dxB=${dm.dxBbox} dyB=${dm.dyBbox}",
            dm.wPct in 38.0..46.0 && dm.hPct in 38.0..46.0 && dm.medRun in 3.5..5.5 &&
                abs(dm.dxBbox) <= 1.0 && abs(dm.dyBbox) <= 1.0
        )
    }

    @Test
    fun danmakuOffCutsTransparentGapThroughGlyph() {
        play()
        view.showController()
        idle(500)
        bar.showDanmakuOn(true)
        val onBmp = renderIcon(R.id.button_dm_switch)
        bar.showDanmakuOn(false)
        val offBmp = renderIcon(R.id.button_dm_switch)
        val stats = alphaStats(onBmp, offBmp)
        assertTrue("unfocused alpha stats $stats", stats.cut >= 110 && stats.changed >= 150)
        val offShape = measureIcon(offBmp)
        assertTrue(
            "dm OFF bbox offset (${offShape.dxBbox}, ${offShape.dyBbox})",
            abs(offShape.dxBbox) <= 1.0 && abs(offShape.dyBbox) <= 1.5
        )
    }

    @Test
    fun quarterSizeSeparatesDanmakuFromSubtitleAndOnFromOff() {
        play()
        view.showController()
        idle(500)
        bar.showDanmakuOn(true)
        val onQ = quarterPatch(renderIcon(R.id.button_dm_switch))
        bar.showDanmakuOn(false)
        val offQ = quarterPatch(renderIcon(R.id.button_dm_switch))
        val subQ = quarterPatch(renderIcon(R.id.button_subtitle))
        val onSub = detailNcc(onQ, subQ)
        val offSub = detailNcc(offQ, subQ)
        val onOff = detailNcc(onQ, offQ)
        assertTrue("quarter detail NCC on/sub=$onSub (expect <0.40)", onSub < 0.40)
        assertTrue("quarter detail NCC off/sub=$offSub (expect <0.40)", offSub < 0.40)
        assertTrue("quarter detail NCC on/off=$onOff (expect <0.78)", onOff < 0.78)
    }

    @Test
    fun focusedBlackOnWhiteAlsoSeparatesOnFromOff() {
        play()
        view.showController()
        idle(500)
        bar.showDanmakuOn(true)
        val onBmp = renderIcon(R.id.button_dm_switch, focused = true)
        bar.showDanmakuOn(false)
        val offBmp = renderIcon(R.id.button_dm_switch, focused = true)
        val darkPx = darkOpaquePixels(onBmp)
        assertTrue("focused dark opaque pixels=$darkPx", darkPx >= 200)
        val stats = alphaStats(onBmp, offBmp)
        assertTrue("focused alpha stats $stats", stats.cut >= 110 && stats.changed >= 150)
        val onQ = quarterPatch(onBmp, Color.WHITE)
        val offQ = quarterPatch(offBmp, Color.WHITE)
        val focusedNcc = detailNcc(onQ, offQ)
        assertTrue("focused quarter detail NCC on/off=$focusedNcc", focusedNcc < 0.78)
    }

    private fun contentLabel(id: Int) = find<ImageView>(id).contentDescription.toString()

    private class AlphaStats(val cut: Int, val bar: Int, val changed: Int) {
        override fun toString() = "(cut=$cut, bar=$bar, changed=$changed)"
    }

    private fun alphaStats(a: Bitmap, b: Bitmap): AlphaStats {
        var cut = 0
        var bar = 0
        var changed = 0
        for (y in 0 until a.height) {
            for (x in 0 until a.width) {
                val aa = a.getPixel(x, y) ushr 24
                val bb = b.getPixel(x, y) ushr 24
                if (aa >= 128 && bb < 64) cut++
                if (bb >= 128 && aa < 64) bar++
                if (abs(aa - bb) > 128) changed++
            }
        }
        return AlphaStats(cut, bar, changed)
    }

    private fun darkOpaquePixels(bmp: Bitmap): Int {
        var count = 0
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                val p = bmp.getPixel(x, y)
                if (p ushr 24 > 200 && Color.red(p) < 40) count++
            }
        }
        return count
    }

    private companion object {
        val EXPECTED_ORDER = listOf(
            R.id.button_play, R.id.button_previous, R.id.button_next,
            R.id.button_rewind, R.id.button_fast_forward, R.id.button_dm_switch,
            R.id.button_subtitle, R.id.exo_settings, R.id.button_choose_episode,
            R.id.button_more, R.id.button_comments, R.id.button_up_info,
            R.id.button_chapters, R.id.button_related, R.id.button_repeat,
            R.id.button_live_settings, R.id.button_restart
        )
    }
}
