package com.xx.blbl.ui.view.exoplayer

import com.kuaishou.akdanmaku.DanmakuConfig
import com.xx.blbl.network.response.ChapterModel

/** The buttons of the player, for the page around it. */
interface OnVideoSettingChangeListener {
    fun onButtonClick(button: Int)

    fun onMenuDown()

    /** Play was pressed while there is no video. */
    fun onPlay()

    fun onNext()

    fun onPrevious()

    fun onPlaySpeedChange(speed: Float)

    fun onAspectRatioChange(ratio: Int)

    fun onAudioChange(index: Int)

    fun onResolutionChange(index: Int)

    fun onLiveQualityChange(quality: Int)

    fun onSubtitleChange(index: Int)

    fun onVideoCodecChange(index: Int)
}

/** What was chosen in the settings, by its place in the list that the page gave. */
interface OnPlayerSettingChange {
    fun onAudioChange(index: Int)

    fun onSubtitleChange(index: Int)

    fun onVideoCodecChange(index: Int)

    fun onVideoQualityChange(index: Int)
}

/** Settings that the player view carries out by itself. */
interface OnPlayerSettingInnerChange {
    fun onAspectRatioChange(ratio: Int)

    fun onPlaybackSpeedChange(speed: Float)

    fun onChapterChange(chapter: ChapterModel)

    /** The settings hold the new values; [update] tells the danmaku engine what they touch. */
    fun onDanmakuChange(update: DanmakuConfig.() -> Unit)
}
