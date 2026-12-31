package com.xx.blbl.playback

import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.`when`
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

class DefaultsTest : PlaybackTest() {
    private fun hdr(vararg types: Int) {
        val display = app.getSystemService(DisplayManager::class.java).getDisplay(0)
        shadowOf(display).setDisplayHdrCapabilities(0, 1000f, 500f, 0f, *types)
    }

    private fun resolution() = PlaybackCoordinator.defaultResolution(app)

    @Test
    fun prefersHevcOnlyWithAChipForIt() {
        assertEquals(VideoCodecEnum.AVC.code, PlaybackCoordinator.defaultVideoCodec())
        Decoders.add("video/hevc", chip = false)
        assertEquals(VideoCodecEnum.AVC.code, PlaybackCoordinator.defaultVideoCodec())
        assertEquals(VideoQuality.Q1080P60.code, resolution())
        Decoders.add("video/hevc")
        assertEquals(VideoCodecEnum.HEVC.code, PlaybackCoordinator.defaultVideoCodec())
        preferences.edit().putInt("videoCodec", VideoCodecEnum.AV1.code).apply()
        assertEquals(VideoCodecEnum.AV1.code, PlaybackCoordinator.defaultVideoCodec())
    }

    @Test
    fun asksForTheBestQualityTheTvShows() {
        Decoders.add("video/hevc")
        assertEquals(VideoQuality.Q4K.code, resolution())
        hdr(Display.HdrCapabilities.HDR_TYPE_HDR10)
        assertEquals(VideoQuality.HDR.code, resolution())
        val both = intArrayOf(
            Display.HdrCapabilities.HDR_TYPE_HDR10,
            Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION
        )
        hdr(*both)
        assertEquals("no Dolby decoder", VideoQuality.HDR.code, resolution())
        Decoders.add("video/dolby-vision")
        assertEquals(VideoQuality.Dolby.code, resolution())
    }

    @Test
    fun asksFor4kOnAndroid6() {
        Decoders.add("video/hevc")
        hdr(Display.HdrCapabilities.HDR_TYPE_HDR10)
        // Media3 reads the Android version once, so it must do that before the change.
        assertEquals(VideoQuality.HDR.code, resolution())
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 23)
        try {
            assertEquals(VideoQuality.Q4K.code, resolution())
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 34)
        }
    }

    @Test
    fun keepsTheChosenQuality() {
        preferences.edit().putInt("defaultResolution", 64).apply()
        assertEquals(64, resolution())
        preferences.edit().putInt("defaultResolution", 127).apply()
        assertEquals("8K needs a decoder", VideoQuality.Q1080P60.code, resolution())
        assertFalse(PlaybackCoordinator.decodes8K())
        // Robolectric limits every decoder to 4K, as on 32-bit devices.
        val decoder = mock(MediaCodecInfo::class.java)
        `when`(decoder.isVideoSizeAndRateSupportedV21(7680, 4320, 30.0)).thenReturn(true)
        mockStatic(MediaCodecUtil::class.java).use {
            it.`when`<List<MediaCodecInfo>> {
                MediaCodecUtil.getDecoderInfos("video/av01", false, false)
            }.thenReturn(listOf(decoder))
            assertTrue(PlaybackCoordinator.decodes8K())
            assertEquals(127, resolution())
        }
    }

    @Test
    fun readsTheSettings() {
        preferences.edit()
            .putInt("videoCodec", VideoCodecEnum.AV1.code)
            .putInt("defaultResolution", 64)
            .putInt("defaultAudioTrack", 30216)
            .putInt("showSubtitle", 1)
            .putInt("dmFilterWeight", 4)
            .putString("blockedDanmakuWords", "剧透，前方")
            .putInt("ffSeekSecond", 15)
            .putInt("subtitleTextSize", 60)
            .putFloat("defaultPlaySpeed", 1.25f)
            .putBoolean("exitPlayerAfterPlay", true)
            .putBoolean("showDebug", true)
            .putBoolean("showFfRe", true)
            .putBoolean("showNextPrevious", true)
            .putBoolean("showBottomProgressBar", true)
            .putBoolean("showDmSwitch", true)
            .putBoolean("allowVipColorfulDm", true)
            .apply()
        state.settings.displayWidth = 3840
        state.loadPreferences()
        assertEquals(VideoCodecEnum.AV1, state.requestedVideoCodec)
        assertEquals(VideoQuality.Q720P, state.videoQuality)
        assertEquals(VideoQuality.Q720P, state.requestedQuality)
        assertEquals(AudioQuality.Q64K, state.preferredAudio)
        assertEquals(listOf(4, 15), listOf(state.danmakuWeight, state.seekSeconds))
        assertEquals(listOf("剧透", "前方"), state.blockedDanmaku)
        assertEquals(120f, state.subtitleSize)
        assertEquals(1.25f, state.speed)
        val switches = listOf(
            state.exitAfterPlay,
            state.showDebug,
            state.subtitlesByDefault,
            state.showSeekButtons,
            state.showNextPrevious,
            state.showProgressBar,
            state.showDanmakuSwitch,
            state.colorfulDanmaku
        )
        assertTrue(switches.all { it })
    }

    @Test
    fun hasQuietDefaults() {
        state.loadPreferences()
        assertEquals(VideoCodecEnum.AVC, state.requestedVideoCodec)
        assertEquals(AudioQuality.DolbyAtoms, state.preferredAudio)
        assertEquals(listOf(12, 10), listOf(state.danmakuWeight, state.seekSeconds))
        assertEquals(45f, state.subtitleSize)
        assertEquals(1f, state.speed)
        val switches = listOf(
            state.exitAfterPlay,
            state.showDebug,
            state.subtitlesByDefault,
            state.showSeekButtons,
            state.showNextPrevious,
            state.showProgressBar,
            state.colorfulDanmaku
        )
        assertTrue(switches.none { it })
        assertTrue(state.showDanmakuSwitch)
    }

    @Test
    fun goesOnUnlessDisabled() {
        for (mode in ContinuationPlayEnum.entries) {
            state.settings.continuationMode = mode.order
            state.loadPreferences()
            assertEquals(mode != ContinuationPlayEnum.Disable, state.autoplay)
        }
    }
}
