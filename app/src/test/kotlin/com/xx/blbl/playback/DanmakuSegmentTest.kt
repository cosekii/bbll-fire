package com.xx.blbl.playback

import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.model.proto.Dm
import com.xx.blbl.network.DanmakuItem
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.`when`

class DanmakuSegmentTest : PlaybackTest() {
    private fun line(weight: Int, mode: Int = 1, colorful: Boolean = false) =
        Dm.DanmakuElem.newBuilder().setId(1).setProgress(2000).setContent("line")
            .setFontsize(25).setColor(7).setWeight(weight).setMode(mode)
            .setColorful(
                if (colorful) Dm.DmColorfulType.VipGradualColor else Dm.DmColorfulType.NoneType
            )

    private fun segment(vararg lines: Dm.DanmakuElem.Builder): Dm.DmSegMobileReply =
        Dm.DmSegMobileReply.newBuilder().apply { lines.forEach { addElems(it) } }.build()

    @Suppress("UNCHECKED_CAST")
    private fun lines() = shown("showDanmaku").last().first() as List<DanmakuItemData>

    private fun request(): DanmakuSegmentCallback {
        state.video = video()
        return DanmakuSegmentCallback(state, playing)
    }

    @Test
    fun showsTheLines() {
        request().onResponse(segment(line(1), line(1, 4), line(1, 5), line(1, 6)))
        assertEquals(listOf(1, 4, 5, 1), lines().map { it.mode })
        val first = lines()[0]
        assertEquals(
            listOf<Any?>(1L, 2000L, "line", 25, 7),
            listOf<Any?>(
                first.danmakuId,
                first.position,
                first.content,
                first.textSize,
                first.textColor
            )
        )
        assertEquals(
            "the first segment replaces the old lines",
            true,
            shown("showDanmaku").last()[1]
        )
        state.danmakuSegment = 2
        request().onResponse(segment())
        assertEquals(false, shown("showDanmaku").last()[1])
    }

    @Test
    fun leavesOutUnimportantLines() {
        state.danmakuWeight = 5
        request().onResponse(segment(line(4), line(5), line(6)))
        assertEquals(2, lines().size)
        for (everything in listOf(0, 11)) {
            state.danmakuWeight = everything
            request().onResponse(segment(line(0), line(5)))
            assertEquals(2, lines().size)
        }
    }

    @Test
    fun marksColorfulLinesWhenAllowed() {
        request().onResponse(segment(line(1, colorful = true)))
        assertEquals(0, lines().single().rank)
        state.colorfulDanmaku = true
        request().onResponse(segment(line(1, colorful = true), line(1)))
        assertEquals(listOf(1, 0), lines().map { it.rank })
    }

    @Test
    fun ignoresSegmentsOfAnotherVideo() {
        val request = request()
        request.onResponse(null)
        state.video = video(2, 22)
        request.onResponse(segment(line(1)))
        state.video = null
        request.onResponse(segment(line(1)))
        state.video = video()
        state.fragmentReference.clear()
        request.onResponse(segment(line(1)))
        assertTrue(shown("showDanmaku").isEmpty())
    }

    @Test
    fun asksForTheOldListInstead() {
        `when`(page.isPlaybackActive).thenReturn(true)
        val request = request()
        request.onFailure(IOException())
        assertEquals(11L, asked("getDm").single().first())
        assertEquals(true, state.danmakuComplete)
        answer("getDm", listOf(DanmakuItem(1, 2, "line", 1, 25, 7)))
        assertEquals("line", lines().single().content)
        request.onFailure(IOException())
        answer("getDm", null)
        request.onFailure(IOException())
        fail("getDm", IOException())
        for (next in listOf(video(2, 22), null)) {
            state.video = video()
            request.onFailure(IOException())
            state.video = next
            answer("getDm", listOf(DanmakuItem(1, 2, "late", 1, 25, 7)))
        }
        assertEquals(1, shown("showDanmaku").size)
    }

    @Test
    fun doesNotAskAgainForAnotherVideo() {
        val request = request()
        request.onFailure(IOException())
        `when`(page.isPlaybackActive).thenReturn(true)
        state.video = video(2, 22)
        request.onFailure(IOException())
        state.video = null
        request.onFailure(IOException())
        state.fragmentReference.clear()
        request.onFailure(IOException())
        assertTrue(asked("getDm").isEmpty())
    }
}
