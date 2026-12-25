package com.xx.blbl.ui.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StallTest {
    private val watch = StallWatch()

    private fun ticksUntilStuck(position: Long) =
        generateSequence(1) { it + 1 }.first { watch.stuck(position) }

    @Test
    fun noticesTenSecondsWithoutProgress() {
        assertEquals("the first tick and twenty more", 21, ticksUntilStuck(5000))
        assertFalse("it moved", watch.stuck(5500))
        repeat(19) { watch.stuck(5500) }
        watch.reset()
        assertEquals(21, ticksUntilStuck(5500))
    }
}
