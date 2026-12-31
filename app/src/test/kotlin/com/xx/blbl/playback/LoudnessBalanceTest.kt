package com.xx.blbl.playback

import android.media.AudioManager
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlaybackException
import com.xx.blbl.cast.CastControl
import com.xx.blbl.cast.CastReceiver
import com.xx.blbl.model.live.LiveDUrlModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.settings.ExtraSettings
import java.net.UnknownHostException
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.robolectric.Shadows.shadowOf

/** Loudness balance on the real playback page with a fake player and fake network. */
class LoudnessBalanceTest : PageTest() {
    private fun loudInfo(measured: String = "-8.0", target: String = "-16.0") =
        playInfo(more = ""","volume":{"measured_i":$measured,"target_i":$target}""")

    private fun gainOf(db: Double) = 10.0.pow(db / 20.0).toFloat()

    private fun switch(on: Boolean) =
        preferences.edit().putBoolean(ExtraSettings.LOUDNESS, on).commit()

    private fun systemVolume() =
        app.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC)

    private fun answerStreams(info: PlayInfoModel) = answer(
        "getVideoPlayInfoWbi",
        BaseResponse<PlayInfoModel>().apply {
            code = 0
            data = info
        }
    )

    @Test
    fun switchIsOffByDefaultAndLeavesVolumeAlone() {
        val before = systemVolume()
        start(loudInfo())
        assertFalse(ExtraSettings.enabled(ExtraSettings.LOUDNESS))
        assertEquals(1f, fake.volume, 0f)
        assertEquals(before, systemVolume())
    }

    @Test
    fun turnsDownLoudVideoBeforePlayingWithoutTouchingSystemVolume() {
        switch(true)
        val before = systemVolume()
        start(loudInfo("-8.0", "-16.0"))
        val expected = gainOf(-8.0)
        assertEquals(expected, fake.volume, 1e-6f)
        assertEquals(before, systemVolume())
        val order = inOrder(player)
        order.verify(player).setVolume(expected)
        order.verify(player).prepare()
        order.verify(player).play()
    }

    @Test
    fun neverBoostsQuietVideoAndDropsOldGainOnNextVideo() {
        switch(true)
        start(loudInfo("-8.0", "-16.0"))
        assertTrue(fake.volume < 1f)
        state.leaveVideo()
        state.onPlayInfo(loudInfo("-20.0", "-14.0"))
        assertEquals("quieter than target stays at 1", 1f, fake.volume, 0f)
        state.leaveVideo()
        state.onPlayInfo(loudInfo("-12.0", "-18.0"))
        assertEquals(gainOf(-6.0), fake.volume, 1e-6f)
        state.leaveVideo()
        state.onPlayInfo(playInfo())
        assertEquals("no volume data on next video resets to 1", 1f, fake.volume, 0f)
        state.leaveVideo()
        state.onPlayInfo(loudInfo("0.0", "-14.0"))
        assertEquals("implausible data resets to 1", 1f, fake.volume, 0f)
    }

    @Test
    fun turningSwitchOffRestoresFullVolumeOnNextStart() {
        switch(true)
        start(loudInfo())
        assertTrue(fake.volume < 1f)
        switch(false)
        panel.onAudioChange(0)
        assertEquals(1f, fake.volume, 0f)
    }

    @Test
    fun keepsCurrentGainAcrossAudioCodecAndQualityChanges() {
        switch(true)
        Decoders.add("video/hevc")
        val videos = listOf(
            track(80, "avc1.640032", "https://v/avc"),
            track(80, "hev1.1.6", "https://v/hevc")
        )
        val audios = listOf(
            track(30280, "mp4a.40.2", "https://a/192"),
            track(30216, "mp4a.40.2", "https://a/64")
        )
        val dash = ""","dolby":{"audio":[{"id":30250,"base_url":"https://a/dolby"}]}"""
        val more = ""","accept_quality":[80,64],"volume":{"measured_i":-8.0,"target_i":-16.0}"""
        start(playInfo(video = videos, audio = audios, dash = dash, more = more))
        val gain = gainOf(-8.0)
        assertEquals(gain, fake.volume, 1e-6f)

        val beforeAudio = calls(player, "setVolume").size
        panel.onAudioChange(state.audioQualities.indexOf(AudioQuality.Q64K))
        assertEquals(beforeAudio + 1, calls(player, "setVolume").size)
        assertEquals(gain, fake.volume, 1e-6f)

        panel.onAudioChange(state.audioQualities.indexOf(AudioQuality.DolbyAtoms))
        assertEquals(AudioQuality.DolbyAtoms, state.playingAudio)
        assertEquals(gain, fake.volume, 1e-6f)

        panel.onVideoCodecChange(state.availableVideoCodecs.indexOf(VideoCodecEnum.HEVC))
        assertEquals(gain, fake.volume, 1e-6f)

        panel.onVideoQualityChange(state.qualities.indexOf(VideoQuality.Q720P))
        idle(100)
        answerStreams(loudInfo("-10.0", "-20.0"))
        idle(100)
        assertEquals(gainOf(-10.0), fake.volume, 1e-6f)

        panel.onVideoQualityChange(state.qualities.indexOf(VideoQuality.Q1080P))
        idle(100)
        answerStreams(playInfo())
        idle(100)
        assertEquals("new quality answer without volume resets to 1", 1f, fake.volume, 0f)
    }

    @Test
    fun keepsGainOnReconnectAndUsesFreshAnswerOnErrorRetry() {
        switch(true)
        start(loudInfo("-8.0", "-16.0"))
        val gain = gainOf(-8.0)
        assertEquals(gain, fake.volume, 1e-6f)

        fake.error = mock(ExoPlaybackException::class.java)
        val networkError = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        fake.each { onPlayerError(PlaybackException("net", null, networkError)) }
        idle(4000)
        verify(player, times(2)).prepare()
        assertEquals("reconnect on same player keeps its gain", gain, fake.volume, 1e-6f)

        fake.error = mock(ExoPlaybackException::class.java)
        val badStream = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        fake.each { onPlayerError(PlaybackException("bad", null, badStream)) }
        assertTrue(page.recovery.failed)
        buttons.onPlay()
        idle(100)
        answerStreams(loudInfo("-12.0", "-18.0"))
        idle(100)
        assertEquals(gainOf(-6.0), fake.volume, 1e-6f)
    }

    @Test
    fun appliesCurrentGainAfterOfflineStartRetry() {
        switch(true)
        open()
        page.retryStart(UnknownHostException())
        idle(4000)
        answerStreams(loudInfo("-9.0", "-15.0"))
        idle(100)
        assertEquals(gainOf(-6.0), fake.volume, 1e-6f)
    }

    @Test
    fun newPlayerAfterHomeOrHiddenVideoChangeUsesCurrentVideoGain() {
        switch(true)
        start(loudInfo("-8.0", "-16.0"))
        val gain = gainOf(-8.0)
        assertEquals(gain, fake.volume, 1e-6f)
        home()
        comeBack()
        assertEquals(2, players.size)
        assertEquals("recreated player gets current video gain", gain, fake.volume, 1e-6f)

        hide(true)
        state.leaveVideo()
        state.onPlayInfo(playInfo())
        hide(false)
        assertEquals(3, players.size)
        assertEquals("video changed while away does not reuse old gain", 1f, fake.volume, 0f)
    }

    @Test
    fun liveNeverUsesVideoGainEvenWithSwitchOn() {
        switch(true)
        start(loudInfo("-8.0", "-16.0"))
        assertTrue(fake.volume < 1f)
        state.video = json(
            """{"aid":6,"title":"room","redirect_url":"https://live.bilibili.com/6"}"""
        )
        state.kind = MediaKind.LIVE
        state.liveStreams = json<List<LiveDUrlModel>>("""[{"url":"https://l/1"}]""")
        page.playLive()
        assertEquals(1f, fake.volume, 0f)
    }

    @Test
    fun exitingReleasesPlayerAndLeavesSystemVolumeUntouched() {
        switch(true)
        val before = systemVolume()
        start(loudInfo("-8.0", "-16.0"))
        val last = player
        assertTrue(fake.volume < 1f)
        activity.back()
        idle()
        verify(last).release()
        assertEquals(before, systemVolume())
    }

    @Test
    fun phoneCastVolumeStillControlsSystemStreamOnly() {
        switch(true)
        start(loudInfo("-8.0", "-16.0"))
        val playerGain = fake.volume
        assertTrue(playerGain < 1f)
        val audio = app.getSystemService(AudioManager::class.java)
        shadowOf(audio).setStreamMaxVolume(20)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 10, 0)
        val control = CastControl(app, mock(CastReceiver.Player::class.java))
        assertEquals(50, control.volume)
        control.volume = 80
        assertEquals(16, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals(80, control.volume)
        assertEquals("phone volume does not change player gain", playerGain, fake.volume, 0f)
    }
}
