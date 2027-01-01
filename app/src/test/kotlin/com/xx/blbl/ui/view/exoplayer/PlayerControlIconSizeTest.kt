package com.xx.blbl.ui.view.exoplayer

import com.xx.blbl.R
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerControlIconSizeTest : PlayerIconTestBase() {
    @Test
    fun relatedArrowMatchesBarWeightAndVisualCenter() {
        play()
        view.showController()
        idle(500)
        assertEquals(R.drawable.arrow_down, picture(R.id.button_related))
        val m = measureIcon(renderIcon(R.id.button_related))
        assertTrue(
            "related hPct=${m.hPct} (was 22.5), expected 25..32",
            m.hPct in 25.0..32.0
        )
        assertTrue(
            "related wPct=${m.wPct} (was 40.0), expected 43..50",
            m.wPct in 43.0..50.0
        )
        assertTrue(
            "related ink=${m.ink} (was 172.7), expected 230..300",
            m.ink in 230.0..300.0
        )
        assertTrue(
            "related dyMass=${m.dyMass} (was 0.98), expected |dyMass|<=0.5",
            abs(m.dyMass) <= 0.5
        )
        assertTrue(
            "related dyBbox=${m.dyBbox} (was 1.0), expected |dyBbox|<=0.5",
            abs(m.dyBbox) <= 0.5
        )
        val focused = measureIcon(renderIcon(R.id.button_related, focused = true))
        assertEquals(m.width, focused.width)
    }

    @Test
    fun restartCircleMatchesMainButtonScale() {
        play()
        view.showController()
        idle(500)
        assertEquals(R.drawable.tv_play_from_start, picture(R.id.button_restart))
        val m = measureIcon(renderIcon(R.id.button_restart))
        assertTrue(
            "restart circle px=${m.width} (was 28), expected 30..33",
            m.width in 30..33
        )
        assertTrue(
            "restart wPct=${m.wPct} (was 35.0), expected 37.5..41.5",
            m.wPct in 37.5..41.5
        )
        assertTrue(
            "restart ink=${m.ink} (was 275.4), expected 330..395",
            m.ink in 330.0..395.0
        )
        assertCentered(m, 1.6)
        val focused = measureIcon(renderIcon(R.id.button_restart, focused = true))
        assertEquals(m.width, focused.width)
    }
}
