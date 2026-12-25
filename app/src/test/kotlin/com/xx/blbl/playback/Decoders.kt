package com.xx.blbl.playback

import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaFormat
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.MediaCodecInfoBuilder.CodecCapabilitiesBuilder
import org.robolectric.shadows.ShadowMediaCodecList

/** Decoders of the pretend device. Each test starts with none. */
object Decoders {
    private val added = mutableListOf<MediaCodecInfo>()

    fun add(type: String, chip: Boolean = true) {
        val capabilities = CodecCapabilitiesBuilder.newBuilder()
            .setMediaFormat(MediaFormat.createVideoFormat(type, 1920, 1080))
            .setProfileLevels(
                arrayOf(
                    CodecProfileLevel().apply {
                        profile = 1
                        level = 1
                    }
                )
            )
            .setColorFormats(intArrayOf(21))
            .build()
        added += MediaCodecInfoBuilder.newBuilder()
            .setName("c2." + type.substringAfter("/") + chip)
            .setIsHardwareAccelerated(chip)
            .setCapabilities(capabilities)
            .build()
        install()
    }

    fun clear() {
        added.clear()
        install()
    }

    /** Android reads the list once, so a change needs a reset. */
    private fun install() {
        ShadowMediaCodecList.reset()
        added.forEach(ShadowMediaCodecList::addCodec)
        MediaCodecUtil.clearDecoderInfoCache()
    }
}
