package com.xx.blbl.ui.view.exoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekPreviewTest {
    @Test
    fun findsThePictureOfASecond() {
        val starts = intArrayOf(0, 0, 5, 11, 20)
        val pictures = mapOf(-3 to 0, 0 to 0, 4 to 0, 5 to 1, 10 to 1, 11 to 2, 9999 to 3)
        for ((second, picture) in pictures) {
            val found = SeekPreviewView.frame(starts, second.toLong())
            assertEquals("$second s", picture, found)
        }
        for (empty in listOf(intArrayOf(), intArrayOf(0))) {
            assertTrue(SeekPreviewView.frame(empty, 5) < 0)
        }
    }
}
