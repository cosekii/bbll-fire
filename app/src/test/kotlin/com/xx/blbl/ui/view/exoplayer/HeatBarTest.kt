package com.xx.blbl.ui.view.exoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeatBarTest {
    @Test
    fun theCurvePeaksWhereTheCommentsAre() {
        val levels = HeatBarView.levels(FloatArray(60) { 50.5f }, 100_000)
        assertEquals(listOf(1f, 0f), listOf(levels?.get(50), levels?.get(10)))
        assertNull("too few comments", HeatBarView.levels(FloatArray(3), 100_000))
    }
}
