package com.xx.blbl.playback

import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.video.quality.AudioQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamChoiceTest : PlaybackTest() {
    private val avc = track(80, "avc1.640032", "https://v/avc")
    private val hevc = track(80, "hev1.1.6", "https://v/hevc")
    private val av1 = track(80, "av01.0.08", "https://v/av1")

    @Test
    fun playsTheRequestedCodec() {
        state.onPlayInfo(playInfo(listOf(avc, hevc, av1)))
        assertEquals("https://v/hevc", state.selectedVideoUrl())
        assertEquals(VideoCodecEnum.HEVC, state.playingVideoCodec)
        state.requestedVideoCodec = VideoCodecEnum.AV1
        assertEquals("https://v/av1", state.selectedVideoUrl())
        assertEquals(VideoCodecEnum.AV1, state.playingVideoCodec)
    }

    @Test
    fun offersEachPlayableCodecOnce() {
        val empty = track(80, "vp09", "")
        val unknown = track(80, "mystery", "https://v/unknown")
        state.onPlayInfo(playInfo(listOf(avc, avc, "null", empty, unknown, hevc)))
        assertEquals(listOf(VideoCodecEnum.AVC, VideoCodecEnum.HEVC), state.availableVideoCodecs)
    }

    @Test
    fun treatsHvc1AsHevc() {
        state.onPlayInfo(playInfo(listOf(avc, track(80, "hvc1.1", "https://v/hvc1"))))
        assertEquals("https://v/hvc1", state.selectedVideoUrl())
        assertEquals(VideoCodecEnum.HVC1, state.playingVideoCodec)
    }

    @Test
    fun fallsBackToThePreferredCodecThenToAny() {
        preferences.edit().putInt("videoCodec", VideoCodecEnum.AVC.code).apply()
        state.loadPreferences()
        state.requestedVideoCodec = VideoCodecEnum.VP9
        state.onPlayInfo(playInfo(listOf(hevc, avc)))
        assertEquals("https://v/avc", state.selectedVideoUrl())
        state.onPlayInfo(playInfo(listOf("null", av1)))
        assertEquals("https://v/av1", state.selectedVideoUrl())
    }

    @Test
    fun usesOnlyTracksOfTheReturnedQuality() {
        state.onPlayInfo(playInfo(listOf(track(64, "hev1", "https://v/720"), hevc)))
        assertEquals("https://v/hevc", state.selectedVideoUrl())
    }

    @Test
    fun usesAnyTrackWhenTheReturnedQualityHasNone() {
        state.onPlayInfo(playInfo(listOf(track(64, "hev1", "https://v/720"))))
        assertEquals("https://v/720", state.selectedVideoUrl())
    }

    @Test
    fun prefersDolbyVisionThenHvc1ForDolbyTracks() {
        val dolby = track(126, "dvh1.08", "https://v/dolby")
        val compatible = track(126, "hvc1.2", "https://v/hvc1")
        val other = track(126, "avc1", "https://v/avc")
        state.requestedVideoCodec = VideoCodecEnum.AVC
        state.onPlayInfo(playInfo(listOf(other, compatible, dolby), quality = 126))
        assertEquals("https://v/dolby", state.selectedVideoUrl())
        state.onPlayInfo(playInfo(listOf(other, compatible), quality = 126))
        assertEquals("https://v/hvc1", state.selectedVideoUrl())
        state.onPlayInfo(playInfo(listOf(other), quality = 126))
        assertEquals("https://v/avc", state.selectedVideoUrl())
    }

    @Test
    fun hasNoVideoAddressWithoutTracks() {
        assertEquals("", state.selectedVideoUrl())
        state.onPlayInfo(playInfo(emptyList()))
        assertEquals("", state.selectedVideoUrl())
        state.onPlayInfo(playInfo(listOf(track(80, "avc1", ""))))
        assertEquals("", state.selectedVideoUrl())
        assertNull(state.playingVideoCodec)
    }

    @Test
    fun triesEachDecodableCodecOnce() {
        Decoders.add("video/avc")
        Decoders.add("video/hevc")
        state.onPlayInfo(playInfo(listOf(hevc, "null", av1, avc)))
        state.selectedVideoUrl()
        assertTrue(state.tryNextVideoCodec())
        assertEquals(VideoCodecEnum.AVC, state.playingVideoCodec)
        assertFalse(state.tryNextVideoCodec())
        assertEquals(VideoCodecEnum.AVC, state.requestedVideoCodec)
    }

    @Test
    fun forgetsFailedCodecsWithTheNextVideo() {
        Decoders.add("video/avc")
        Decoders.add("video/hevc")
        repeat(2) {
            state.requestedVideoCodec = VideoCodecEnum.HEVC
            state.onPlayInfo(playInfo(listOf(hevc, avc)))
            state.selectedVideoUrl()
            assertTrue(state.tryNextVideoCodec())
        }
    }

    @Test
    fun hasNoNextCodecWithoutTracks() = assertFalse(state.tryNextVideoCodec())

    @Test
    fun playsTheChosenAudioOrTheBest() {
        val tracks = listOf(
            "null",
            track(30216, "mp4a", "https://a/64"),
            track(30280, "mp4a", "https://a/192")
        )
        state.onPlayInfo(playInfo(audio = tracks))
        state.playingAudio = AudioQuality.Q64K
        assertEquals("https://a/64", state.selectedAudioUrl())
        state.playingAudio = AudioQuality.Lossless
        assertEquals("https://a/192", state.selectedAudioUrl())
        assertEquals(AudioQuality.Q192K, state.playingAudio)
        assertEquals(listOf<Any?>(AudioQuality.Q192K), shown("selectAudio").last())
    }

    @Test
    fun knowsDolbyAndLosslessAudio() {
        val dolby = track(30250, "ec-3", "https://a/dolby")
        val flac = track(30251, "fLaC", "https://a/flac")
        val both = playInfo(dash = ""","dolby":{"audio":[$dolby]},"flac":{"audio":$flac}""")
        state.onPlayInfo(both)
        state.playingAudio = AudioQuality.DolbyAtoms
        assertEquals("https://a/dolby", state.selectedAudioUrl())
        state.playingAudio = AudioQuality.Lossless
        assertEquals("https://a/flac", state.selectedAudioUrl())
        state.onPlayInfo(playInfo(dash = ""","dolby":{},"flac":{}"""))
        assertEquals("https://a/192", state.selectedAudioUrl())
    }

    @Test
    fun changesDolbyAudioWithTheSpeed() {
        val dolby = track(30250, "ec-3", "https://a/dolby")
        assertFalse(state.speedChangesAudio(1f))
        state.preferredAudio = AudioQuality.DolbyAtoms
        state.playingAudio = AudioQuality.DolbyAtoms
        state.onPlayInfo(playInfo(dash = ""","dolby":{"audio":[$dolby]}"""))
        assertTrue(state.speedChangesAudio(1.5f))
        assertEquals(AudioQuality.Q192K, state.playingAudio)
        assertFalse(state.speedChangesAudio(2f))
        assertTrue(state.speedChangesAudio(1f))
        assertEquals(AudioQuality.DolbyAtoms, state.playingAudio)
    }

    @Test
    fun playsDolbyAtAnotherSpeedWhenNothingElseIsThere() {
        val dolby = track(30250, "ec-3", "https://a/dolby")
        state.onPlayInfo(playInfo(audio = emptyList(), dash = ""","dolby":{"audio":[$dolby]}"""))
        state.speed = 2f
        assertEquals("https://a/dolby", state.selectedAudioUrl())
    }

    @Test
    fun hasNoAudioWithoutTracks() {
        assertNull(state.selectedAudioUrl())
        state.onPlayInfo(playInfo(audio = emptyList()))
        assertNull(state.selectedAudioUrl())
    }

    @Test
    fun listsMirrorsWithoutPeerNodes() {
        val video = track(
            80,
            "avc1",
            "https://v/1",
            "https://v/2",
            "https://x.mcdn.bilivideo.cn/3",
            "https://x.szbdyd.com/4",
            ""
        )
        state.onPlayInfo(playInfo(listOf(video, "null")))
        assertEquals(listOf("https://v/1", "https://v/2"), state.mirrors("https://v/2"))
        assertEquals(listOf("https://a/192"), state.mirrors("https://a/192"))
        assertEquals(listOf("https://other"), state.mirrors("https://other"))
    }

    @Test
    fun listsMirrorsOfPlainFiles() {
        val info: PlayInfoModel = json(
            """{"durl":[{"url":"https://f/1","backup_url":["https://f/2",null]},{"url":"https://f/3"}]}"""
        )
        state.onPlayInfo(info)
        assertEquals(2, state.videoSegments?.size)
        assertEquals(listOf("https://f/1", "https://f/2"), state.mirrors("https://f/1"))
        assertEquals(listOf("https://f/3"), state.mirrors("https://f/3"))
        assertEquals("", state.selectedVideoUrl())
    }

    @Test
    fun startsThePlayerAndAsksForTheDetails() {
        state.video = video()
        val info = playInfo()
        state.onPlayInfo(info)
        assertEquals(listOf(listOf<Any?>(info)), shown("playVideo"))
        assertEquals(listOf(listOf<Any?>(true)), shown("showRelatedButton"))
        assertEquals(listOf<Any?>(1L, "BV1"), asked("getVideoDetail").single().dropLast(1))
        assertEquals(listOf<Any?>(1L, "BV1", 11L), asked("getPlayerInfoWbi").single().dropLast(1))
        assertEquals(listOf<Any?>(1L, "BV1", 11L), asked("getWatchingNumber").single().dropLast(1))
        state.kind = MediaKind.SERIES
        state.onPlayInfo(info)
        assertEquals(listOf<Any?>(false), shown("showRelatedButton").last())
    }

    @Test
    fun worksAfterThePageIsGone() {
        state.fragmentReference.clear()
        state.onPlayInfo(playInfo())
        assertEquals("https://v/avc", state.selectedVideoUrl())
        assertEquals("https://a/192", state.selectedAudioUrl())
    }
}
