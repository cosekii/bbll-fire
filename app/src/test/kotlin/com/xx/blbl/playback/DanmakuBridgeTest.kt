package com.xx.blbl.playback

import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.network.DanmakuItem
import org.junit.Assert.assertEquals
import org.junit.Test

class DanmakuBridgeTest {
    private fun line(at: Long, text: String) = DanmakuItem(at, at, text, 5, 25, 7)

    private fun shown(vararg lines: DanmakuItem) =
        DanmakuBridge.thin(DanmakuBridge.convert(lines.toList()))

    @Test
    fun keepsWhatALineLooksLike() {
        val lines = listOf(line(9, "one"), line(10, "twice"), line(11, "twice"))
        for ((item, text) in DanmakuBridge.thin(DanmakuBridge.convert(lines))
            .zip(listOf("one", "twice ×2"))) {
            assertEquals(text, item.content)
            assertEquals(item.danmakuId, item.position)
            assertEquals(
                listOf(5, 25, 7, 0, 0, DanmakuItemData.DANMAKU_STYLE_NONE),
                listOf(
                    item.mode,
                    item.textSize,
                    item.textColor,
                    item.score,
                    item.rank,
                    item.danmakuStyle
                )
            )
        }
    }

    @Test
    fun mergesRepeatsWithinFiveSecondsOfTheFirst() {
        val merged = shown(
            line(8_000, "a"),
            line(3_000, "a"),
            line(7_999, "a"),
            line(3_500, "b"),
            line(12_999, "a")
        )
        assertEquals(listOf("a ×2", "b", "a ×2"), merged.map { it.content })
        assertEquals(listOf(3_000L, 3_500L, 8_000L), merged.map { it.position })
    }

    @Test
    fun showsFifteenLinesASecond() {
        val second = List(20) { line(1_000L + it, "line $it") }
        val lines = shown(*second.toTypedArray(), line(1_999, "line 3"), line(2_000, "line 19"))
        assertEquals(16, lines.size)
        assertEquals("line 3 ×2", lines[3].content)
        assertEquals("a line that was left out is not a repeat", "line 19", lines[15].content)
        assertEquals(emptyList<Any>(), shown())
    }
}
