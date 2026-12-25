package com.xx.blbl.ui.view.exoplayer

import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.util.DebugTextViewHelper as Media3Helper

/** Media3's text about the decoders, below the servers that the video comes from. */
@OptIn(UnstableApi::class)
class DebugTextViewHelper(player: ExoPlayer, text: TextView) : Media3Helper(player, text) {
    private var servers = ""

    fun setVideoUrl(host: String?) {
        if (!host.isNullOrEmpty()) servers = "VideoHost: $host$servers"
    }

    fun setAudioUrl(host: String?) {
        if (!host.isNullOrEmpty()) servers += "\nAudioHost: $host"
    }

    override fun getDebugString() = "$servers\n$playerStateString$videoString$audioString"
}
