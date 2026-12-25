package com.xx.blbl.playback

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.Display
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import com.xx.blbl.AppController
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.video.quality.VideoQuality

/** What this TV can decode, and the defaults that follow from it. */
@OptIn(UnstableApi::class)
internal object DeviceDecoders {
    fun decodes8K() = listOf(MimeTypes.VIDEO_H265, MimeTypes.VIDEO_AV1)
        .flatMap(::decoders)
        .any { it.isVideoSizeAndRateSupportedV21(7680, 4320, 30.0) }

    /** Without a decoder the player would go on with the sound alone. */
    fun decodes(codecs: String?): Boolean {
        val type = MimeTypes.getMediaMimeType(codecs) ?: return false
        return decoders(type).isNotEmpty()
    }

    /** The saved codec or, until one is chosen, HEVC only where a chip decodes it. */
    fun defaultVideoCodec(): Int {
        val saved = preferences().getInt("videoCodec", -1)
        if (saved >= 0) return saved
        return (if (hasHevcChip()) VideoCodecEnum.HEVC else VideoCodecEnum.AVC).code
    }

    /** The saved quality or, until one is chosen, the best this TV can show. */
    fun defaultResolution(context: Context): Int {
        val saved = preferences().getInt("defaultResolution", 0)
        if (saved != 0 && (saved != VideoQuality.Q8K.code || decodes8K())) return saved
        // Above this, Bilibili has mostly HEVC and AV1.
        if (!hasHevcChip()) return VideoQuality.Q1080P60.code
        val types = hdrTypes(context)
        return when {
            Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in types &&
                decoders(MimeTypes.VIDEO_DOLBY_VISION).isNotEmpty() -> VideoQuality.Dolby

            Display.HdrCapabilities.HDR_TYPE_HDR10 in types -> VideoQuality.HDR

            else -> VideoQuality.Q4K
        }.code
    }

    /** Without a chip for it, HEVC plays on the processor, which old sticks are too slow for. */
    private fun hasHevcChip() = decoders(MimeTypes.VIDEO_H265).any { it.hardwareAccelerated }

    private fun hdrTypes(context: Context): List<Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return emptyList()
        val displays = context.getSystemService(DisplayManager::class.java)

        @Suppress("DEPRECATION") // The replacement needs Android 14.
        val types = displays.getDisplay(Display.DEFAULT_DISPLAY)?.hdrCapabilities?.supportedHdrTypes
        return types?.toList().orEmpty()
    }

    private fun decoders(type: String): List<MediaCodecInfo> = try {
        MediaCodecUtil.getDecoderInfos(type, false, false)
    } catch (broken: MediaCodecUtil.DecoderQueryException) {
        Log.w("BBLLPlayback", "Decoders unknown", broken)
        emptyList()
    }

    private fun preferences() = AppController.instance().getSharedPreferences("BLBL", 0)
}
