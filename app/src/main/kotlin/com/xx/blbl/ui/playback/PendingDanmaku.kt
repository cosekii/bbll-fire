package com.xx.blbl.ui.playback

import com.kuaishou.akdanmaku.data.DanmakuItemData

/** Holds danmaku that arrive while the page is away until it is back. */
internal class PendingDanmaku(private val page: PlaybackFragment) {
    private var lines: List<DanmakuItemData>? = null
    private var reset = false

    fun show(lines: List<DanmakuItemData>, reset: Boolean) {
        if (!page.isOpen || page.playerView == null) return
        this.lines = lines
        this.reset = this.reset || reset
        flush()
    }

    fun flush() {
        val view = page.playerView
        val waiting = lines
        if (!page.isPlaybackActive || view == null || waiting == null) return
        if (reset) view.initDmPlayer()
        view.updateDmData(waiting)
        lines = null
        reset = false
        page.player?.let { view.seekDmTo(it.currentPosition) }
        if (page.player?.isPlaying == true) view.startDm() else view.pauseDm()
    }

    fun forget() {
        lines = null
        reset = false
    }
}
