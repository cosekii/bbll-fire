package com.xx.blbl.playback

import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.network.DanmakuItem

/** Prepares danmaku for the renderer. */
object DanmakuBridge {
    private const val REPEAT_MS = 5_000
    private const val PER_SECOND = 15

    fun convert(source: List<DanmakuItem>, colorful: Boolean = false) = source.map {
        DanmakuItemData(
            it.id,
            it.positionMillis,
            it.content,
            it.mode,
            it.textSize,
            it.color,
            0,
            DanmakuItemData.DANMAKU_STYLE_NONE,
            if (colorful && it.colorful) 1 else 0,
            null,
            0
        )
    }

    private class Shown(val item: DanmakuItemData) {
        var times = 1
    }

    /**
     * Shows a line repeated within five seconds once, as "text ×N", and at most fifteen lines a
     * second. A wall of one line at fifty a second took the TV longer than a frame to lay out.
     */
    fun thin(source: List<DanmakuItemData>): List<DanmakuItemData> {
        val kept = mutableListOf<Shown>()
        val latest = HashMap<String, Shown>()
        var second = -1L
        var inSecond = 0
        for (item in source.sortedBy { it.position }) {
            val first = latest[item.content]
            if (first != null && item.position - first.item.position < REPEAT_MS) {
                first.times++
                continue
            }
            if (item.position / 1000 != second) {
                second = item.position / 1000
                inSecond = 0
            }
            if (++inSecond > PER_SECOND) continue
            kept += Shown(item).also { latest[item.content] = it }
        }
        return kept.map { if (it.times == 1) it.item else repeated(it.item, it.times) }
    }

    private fun repeated(item: DanmakuItemData, times: Int) = DanmakuItemData(
        item.danmakuId,
        item.position,
        "${item.content} ×$times",
        item.mode,
        item.textSize,
        item.textColor,
        item.score,
        item.danmakuStyle,
        item.rank,
        item.userId,
        item.mergedType
    )
}
