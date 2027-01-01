package com.xx.blbl.playback

import android.view.View
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlaybackException
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveQualityModel
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.subtitle.SubtitleModel
import com.xx.blbl.model.video.VideoPvModel
import java.io.IOException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify

/** What the page does when something fails or stalls. */
class PageRecoveryTest : PageTest() {
    private fun failure(code: Int) = PlaybackException("test", null, code)

    private fun rendererFailure(type: String, code: Int): ExoPlaybackException =
        ExoPlaybackException.createForRenderer(
            IOException(),
            "renderer",
            0,
            Format.Builder().setSampleMimeType(type).build(),
            C.FORMAT_HANDLED,
            false,
            code
        )

    private fun crash(error: PlaybackException) {
        fake.error = mock(ExoPlaybackException::class.java)
        fake.each { onPlayerError(error) }
    }

    private fun failed(advice: Int, code: Int) =
        app.getString(R.string.playback_failed, text(advice), code)

    private fun prepared() = calls(player, "prepare").size

    private fun reloads() = asked("getVideoPv").size

    private val offline = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED

    @Test
    fun goesOnWhenTheNetworkIsBack() {
        start()
        crash(failure(offline))
        crash(failure(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT))
        assertEquals(text(R.string.playback_reconnecting), errors().last())
        idle(2900)
        assertEquals(1, prepared())
        idle(200)
        assertEquals("two failures are one try", 2, prepared())
        fake.ready()
        assertNull(errors().last())
        crash(failure(offline))
        fake.error = null
        idle(3000)
        assertEquals(2, prepared())
    }

    @Test
    fun renewsAnExpiredAddressOnceAMinute() {
        start()
        fake.position = 7000
        val before = asked("getVideoPlayInfoWbi").size
        val expired = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        crash(failure(expired))
        assertEquals(7000, state.startPosition)
        assertEquals(before + 1, asked("getVideoPlayInfoWbi").size)
        crash(failure(expired))
        assertEquals(before + 1, asked("getVideoPlayInfoWbi").size)
        assertEquals(failed(R.string.playback_not_loading, expired), errors().last())
        idle(60_001)
        crash(failure(expired))
        assertEquals(before + 2, asked("getVideoPlayInfoWbi").size)
    }

    @Test
    fun goesOnWhenTheDecoderIsLost() {
        start(playInfo(video = listOf(track(80, "avc1", "https://v/avc"))))
        val taken = PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED
        val crashed = PlaybackException.ERROR_CODE_DECODING_FAILED
        crash(rendererFailure("video/avc", taken))
        assertFalse(page.recovery.failed)
        idle(1000)
        assertEquals(2, prepared())
        crash(rendererFailure("video/avc", taken))
        idle(1000)
        assertEquals("once a minute", 2, prepared())
        assertEquals(failed(R.string.decoder_stuck, taken), errors().last())
        idle(60_001)
        crash(rendererFailure("video/avc", crashed))
        idle(1000)
        assertEquals(3, prepared())
    }

    @Test
    fun aNewVideoRetriesInPlaceWhenItsDecoderIsLostSoonAfter() {
        startWithTwoCodecs()
        val decoding = PlaybackException.ERROR_CODE_DECODING_FAILED
        crash(rendererFailure("video/hevc", decoding))
        idle(1000)
        assertEquals(VideoCodecEnum.HEVC, state.playingVideoCodec)

        // Another part starts within the minute, and its decoder is lost too.
        val both =
            listOf(track(80, "hev1.1", "https://v/hevc"), track(80, "avc1", "https://v/avc"))
        state.playEpisode(json<VideoPvModel>("""{"cid":12}"""))
        state.onPlayInfo(playInfo(video = both))
        fake.ready()
        crash(rendererFailure("video/hevc", decoding))
        idle(1000)

        assertEquals(
            "the new video gets its own try in place",
            VideoCodecEnum.HEVC,
            state.playingVideoCodec
        )
        assertFalse(page.recovery.failed)
    }

    @Test
    fun aStoryChoiceGetsItsOwnInPlaceDecoderRetry() {
        startWithTwoCodecs()
        val decoding = PlaybackException.ERROR_CODE_DECODING_FAILED
        crash(rendererFailure("video/hevc", decoding))
        idle(1000)
        checkNotNull(page.interaction?.callback).onChoice(json("""{"id":5,"cid":55}"""))
        val both = listOf(track(80, "hev1.1", "https://v/hevc"), track(80, "avc1", "https://v/avc"))
        state.onPlayInfo(playInfo(video = both))
        fake.ready()
        crash(rendererFailure("video/hevc", decoding))
        idle(1000)
        assertEquals(VideoCodecEnum.HEVC, state.playingVideoCodec)
        assertFalse(page.recovery.failed)
    }

    @Test
    fun goesOnWhereTheViewerMovedToWithTheNewAddress() {
        start()
        fake.position = 7000
        crash(failure(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        fake.position = 60_000
        state.onPlayInfo(playInfo())
        assertEquals(listOf<Any?>(60_000L), calls(player, "seekTo").map { it.single() })
    }

    @Test
    fun staysPausedWhenTheNewStreamArrives() {
        start()
        crash(failure(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        fake.playWhenReady = false
        state.onPlayInfo(playInfo())
        assertEquals("the new address is in", 2, calls(player, "setMediaSource").size)
        assertFalse(fake.playWhenReady)
        assertEquals("the TV may sleep", false, viewGot("setKeepScreenOn").last())
        fake.playWhenReady = true
        state.onPlayInfo(playInfo())
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun staysPausedWhenTheLiveRoomIsBack() {
        startLive()
        fake.ready()
        fake.end()
        fake.playWhenReady = false
        page.playLive()
        assertFalse(fake.playWhenReady)
    }

    @Test
    fun aStoryPlaysOnAfterItPausedForTheChoice() {
        start()
        state.interactive = true
        fake.playWhenReady = false
        state.onPlayInfo(playInfo())
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun namesWhatFailed() {
        start(playInfo(video = listOf(track(80, "avc1", "https://v/avc"))))
        val decoding = PlaybackException.ERROR_CODE_DECODING_FAILED
        crash(rendererFailure("audio/mp4a-latm", decoding))
        assertNull("the first time it tries again", errors().last())
        crash(rendererFailure("audio/mp4a-latm", decoding))
        assertEquals(failed(R.string.sound_failed, decoding), errors().last())
        crash(rendererFailure("video/avc", decoding))
        assertEquals(failed(R.string.decoder_stuck, decoding), errors().last())
        val unknown = PlaybackException.ERROR_CODE_UNSPECIFIED
        crash(rendererFailure("video/avc", unknown))
        assertEquals(failed(R.string.playback_interrupted, unknown), errors().last())
        val malformed = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        crash(failure(malformed))
        assertEquals(failed(R.string.playback_interrupted, malformed), errors().last())
        val drm = PlaybackException.ERROR_CODE_DRM_UNSPECIFIED
        crash(failure(drm))
        assertEquals(failed(R.string.playback_interrupted, drm), errors().last())
    }

    private fun startWithTwoCodecs() {
        Decoders.add("video/hevc")
        Decoders.add("video/avc")
        val both = listOf(track(80, "hev1.1", "https://v/hevc"), track(80, "avc1", "https://v/avc"))
        start(playInfo(video = both))
        assertEquals(VideoCodecEnum.HEVC, state.playingVideoCodec)
    }

    @Test
    fun triesAnotherCodecForThePicture() {
        startWithTwoCodecs()
        fake.position = 7000
        val decoding = PlaybackException.ERROR_CODE_DECODING_FAILED
        crash(rendererFailure("video/hevc", decoding))
        idle(1000)
        assertEquals(VideoCodecEnum.HEVC, state.playingVideoCodec)
        crash(rendererFailure("video/hevc", decoding))
        assertEquals(VideoCodecEnum.AVC, state.playingVideoCodec)
        assertEquals("画面放不出来，已换一种编码", lastToast())
        verify(player).seekTo(7000)
        assertEquals(3, prepared())
        crash(rendererFailure("video/avc", decoding))
        assertEquals(failed(R.string.decoder_stuck, decoding), errors().last())
    }

    @Test
    fun triesAnotherCodecWhenTheDecoderStopsAnswering() {
        startWithTwoCodecs()
        fake.state = Player.STATE_BUFFERING
        fake.buffered = 14_999
        idle(11_000)
        assertEquals("not enough loaded to blame the decoder", 1, prepared())
        fake.buffered = 15_000
        idle(9900)
        assertEquals(1, prepared())
        idle(1000)
        assertEquals(VideoCodecEnum.AVC, state.playingVideoCodec)
        assertEquals(2, prepared())
        idle(11_000)
        assertEquals(text(R.string.decoder_stuck), errors().last())
    }

    @Test
    fun saysWhenAPlayingPictureStandsStill() {
        start()
        idle(9000)
        assertTrue(errors().all { it == null })
        idle(2000)
        val told = errors().size
        assertEquals(text(R.string.playback_stuck), errors().last())
        idle(2000)
        assertEquals("told once", told, errors().size)
        fake.position = 500
        idle(500)
        assertNull(errors().last())
        assertEquals(told + 1, errors().size)
    }

    private val qualities =
        """[{"qn":10000,"desc":"原画"},{"qn":400,"desc":"蓝光"},{"qn":250,"desc":"超清"}]"""

    @Test
    fun takesASmallerLivePictureWhenTheDecoderCannot() {
        startLive()
        state.liveQualities = json<List<LiveQualityModel>>(qualities)
        val tooMuch = listOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        )
        crash(failure(tooMuch[0]))
        assertEquals("这个画质放不出来，换成蓝光", lastToast())
        assertEquals(400, state.liveQuality)
        crash(failure(tooMuch[1]))
        assertEquals(listOf<Any?>(6L, 250), asked("getLiveUrl").last().dropLast(1))
        crash(failure(tooMuch[2]))
        assertEquals(2, asked("getLiveUrl").size)
        assertEquals(text(R.string.live_too_large), errors().last())
    }

    @Test
    fun takesASmallerLivePictureWhenNoneComes() {
        startLive()
        state.liveQualities = json<List<LiveQualityModel>>(qualities)
        fake.state = Player.STATE_BUFFERING
        val group = TrackGroup(Format.Builder().setSampleMimeType("video/avc").build())
        val supported = intArrayOf(C.FORMAT_HANDLED)
        val tracks = Tracks(listOf(Tracks.Group(group, false, supported, booleanArrayOf(true))))
        fake.each { onTracksChanged(tracks) }
        idle(7900)
        assertTrue(asked("getLiveUrl").isEmpty())
        idle(100)
        assertEquals(400, state.liveQuality)
        fake.each { onTracksChanged(tracks) }
        fake.ready()
        fake.state = Player.STATE_BUFFERING
        idle(9000)
        assertEquals("it had started", 400, state.liveQuality)
    }

    @Test
    fun rejoinsALiveRoomForTwoMinutes() {
        startLive()
        fake.ready()

        fun rejoins() = asked("getLiveRoom").size
        val before = rejoins()
        fake.end()
        assertEquals(text(R.string.live_reconnecting), errors().last())
        idle()
        assertEquals("at once", before + 1, rejoins())
        crash(failure(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
        idle(9900)
        assertEquals(before + 1, rejoins())
        idle(100)
        assertEquals(before + 2, rejoins())
        repeat(10) { crash(failure(1000)) }
        assertEquals(text(R.string.live_reconnecting), errors().last())
        crash(failure(1000))
        assertEquals(text(R.string.live_stopped), errors().last())
        idle(20_000)
        assertEquals(before + 2, rejoins())
        fake.ready()
        fake.end()
        assertEquals(text(R.string.live_reconnecting), errors().last())
    }

    @Test
    fun catchesUpWithALiveRoom() {
        startLive()
        fake.ready()

        fun speed(buffered: Long): Float {
            fake.buffered = buffered
            idle(500)
            return player.playbackParameters.speed
        }
        assertEquals("the server starts with some seconds", 1f, speed(12_000))
        assertEquals(1.05f, speed(12_100))
        assertEquals(1.05f, speed(6_100))
        assertEquals("not for the next video", 1f, state.speed)
        assertEquals("before it runs out", 1f, speed(6_000))
        assertEquals(1f, speed(12_000))
        assertTrue(asked("getLiveUrl").isEmpty())
    }

    @Test
    fun joinsALiveRoomAgainAfterALongPause() {
        startLive()
        fake.ready()
        idle(60_000)

        fun joins() = asked("getLiveUrl").size
        player.pause()
        fake.buffered = 40_000
        idle(2000)
        assertEquals("not while it is paused", 0, joins())
        player.play()
        idle(500)
        assertEquals(1, joins())
        idle(59_000)
        assertEquals("the answer may take a while", 1, joins())
        idle(1000)
        assertEquals(2, joins())
    }

    @Test
    fun saysThatALiveRoomStandsStill() {
        startLive()
        fake.ready()
        idle(12_000)
        assertEquals(text(R.string.playback_stuck), errors().last())
    }

    @Test
    fun leavesTheSpeedOfAVideoAlone() {
        start()
        fake.buffered = 100_000
        idle(1000)
        assertEquals(1f, player.playbackParameters.speed)
    }

    @Test
    fun asksAgainAboutARoomThatWasPlaying() {
        startLive()

        fun rejoins() = asked("getLiveRoom").size
        page.showLiveOffAir()
        assertEquals(text(R.string.live_off_air), errors().last())
        val before = rejoins()
        idle(11_000)
        assertEquals("never played", before, rejoins())
        fake.end()
        idle()
        page.showLiveOffAir()
        idle(9000)
        assertEquals(before + 1, rejoins())
        idle(1000)
        assertEquals(before + 2, rejoins())
        repeat(10) { fake.each { onPlayerError(failure(1000)) } }
        idle(10_000)
        val last = rejoins()
        page.showLiveOffAir()
        idle(11_000)
        assertEquals("tried often enough", last, rejoins())
    }

    @Test
    fun changesTheLiveQualityAsPicked() {
        startLive()
        buttons.onLiveQualityChange(250)
        assertTrue(state.liveQualityPicked)
        assertEquals(250, state.liveQuality)
        assertEquals(listOf<Any?>(6L, 250), asked("getLiveUrl").single().dropLast(1))
        state.video = null
        buttons.onLiveQualityChange(150)
        assertEquals(1, asked("getLiveUrl").size)
    }

    @Test
    fun startsAgainOnceThereIsANetwork() {
        open()
        assertFalse(page.retryStart(IOException()))
        val before = reloads()
        assertTrue(page.retryStart(UnknownHostException()))
        assertTrue(page.retryStart(java.net.ConnectException()))
        assertTrue(page.retryStart(java.net.SocketTimeoutException()))
        assertEquals(text(R.string.playback_reconnecting), errors().last())
        idle(2900)
        assertEquals(before, reloads())
        idle(100)
        assertEquals(before + 1, reloads())
        page.retryStart(UnknownHostException())
        page.stopVideo()
        idle(4000)
        assertEquals("the viewer left the video", before + 1, reloads())
    }

    @Test
    fun retriesAVideoThatNeverStarted() {
        open()
        val before = reloads()
        buttons.onPlay()
        assertEquals("nothing failed", before, reloads())
        page.showPlaybackRequestError("没有网络，请稍后重试")
        assertEquals(app.getString(R.string.press_play_to_retry, "没有网络"), errors().last())
        buttons.onPlay()
        assertNull(errors().last())
        assertEquals(before + 1, reloads())
        state.onPlayInfo(playInfo())
        page.showPlaybackRequestError("message")
        assertEquals("message", errors().last())
        buttons.onPlay()
        assertEquals("a video that plays on", before + 1, reloads())
    }

    @Test
    fun waitsOnlyWhereNothingPlays() {
        open()
        page.showWaiting()
        verify(view).showWaiting()
        state.onPlayInfo(playInfo())
        fake.ready()
        page.showWaiting()
        verify(view, times(1)).showWaiting()
    }

    @Test
    fun stopsAVideoInThisOrder() {
        start()
        state.subtitleLines = json<List<SubtitleModel>>("""[{"content":"line","from":0,"to":9}]""")
        fake.position = 5000
        idle(500)
        val order = inOrder(player, view)
        page.stopVideo()
        order.verify(player).pause()
        order.verify(player).stop()
        order.verify(player).clearMediaItems()
        order.verify(view).initDmPlayer()
        assertEquals(View.GONE, find<View>(R.id.text_subtitle).visibility)
        assertEquals("saved while it was loaded", listOf("playUgc|1|11|5001"), events)
        assertFalse(page.loaded())
    }
}
