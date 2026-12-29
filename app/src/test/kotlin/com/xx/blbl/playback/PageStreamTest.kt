package com.xx.blbl.playback

import android.view.View
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveDUrlModel
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.ui.view.exoplayer.DebugTextViewHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.RETURNS_SELF
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.Mockito.withSettings
import org.robolectric.shadows.ShadowToast

/** From the answer with the streams to a player that plays. */
class PageStreamTest : PageTest() {
    private fun sources() = calls(player, "setMediaSource").map { it.first() as MediaSource }
        .map { (it as? RewindableSource)?.source ?: it }

    @Test
    fun startsThePlayer() {
        start(position = 5000)
        val order = inOrder(player, view)
        order.verify(player).setForegroundMode(true)
        order.verify(view).player = player
        order.verify(view).setCustomErrorMessage(null)
        order.verify(player).setMediaSource(any())
        order.verify(player).prepare()
        order.verify(player).seekTo(5000)
        order.verify(player).setPlaybackSpeed(1f)
        order.verify(player).play()
        order.verify(view).setKeepScreenOn(true)
        order.verify(view).requestFocus()
        order.verify(view).selectVideoCodec(VideoCodecEnum.AVC)
        assertTrue(sources().single() is MergingMediaSource)
        assertEquals(app.getString(R.string.tv_resumed_position), lastToast())
        assertEquals("the next quality starts from the player", 1L, state.startPosition)
    }

    @Test
    fun startsFromTheBeginningWithoutASeek() {
        start()
        verify(player, never()).seekTo(org.mockito.ArgumentMatchers.anyLong())
        assertNull(lastToast())
        state.interactive = true
        state.startPosition = 5000
        state.onPlayInfo(playInfo())
        assertTrue(
            "a story starts at its beginning",
            calls(player, "seekTo").all { it == listOf(0L) }
        )
    }

    @Test
    fun seeksAgainOnceTheKeyframesAreKnown() {
        start(position = 5000)
        val tracks = tracks()
        fake.each { onTracksChanged(androidx.media3.common.Tracks.EMPTY) }
        verify(player, times(1)).seekTo(5000)
        fake.each { onTracksChanged(tracks) }
        fake.each { onTracksChanged(tracks) }
        verify(player, times(2)).seekTo(5000)
    }

    private fun tracks(): androidx.media3.common.Tracks {
        val format = androidx.media3.common.Format.Builder().setSampleMimeType("video/avc").build()
        val group = androidx.media3.common.TrackGroup(format)
        return androidx.media3.common.Tracks(
            listOf(
                androidx.media3.common.Tracks.Group(
                    group,
                    false,
                    intArrayOf(androidx.media3.common.C.FORMAT_HANDLED),
                    booleanArrayOf(true)
                )
            )
        )
    }

    @Test
    fun offersWhatTheAnswerHolds() {
        val dash = ""","dolby":{"audio":[{"id":30250,"base_url":"https://a/d"}]},
            "flac":{"audio":{"id":30251,"base_url":"https://a/f"}}"""
        val audio = listOf(30216, 30280, 30280, 30232).map { track(it, "mp4a", "https://a/$it") }
        start(
            playInfo(audio = audio, dash = dash, more = ""","accept_quality":[127,80,64,32,16]""")
        )
        verify(view).setQualities(listOf(VideoQuality.Q1080P, VideoQuality.Q720P))
        val expected = listOf(
            AudioQuality.Lossless,
            AudioQuality.DolbyAtoms,
            AudioQuality.Q192K,
            AudioQuality.Q132K,
            AudioQuality.Q64K
        )
        verify(view).setAudiosSelect(expected)
        assertEquals(expected, state.audioQualities)
        verify(view).setVideoCodec(listOf(VideoCodecEnum.AVC))
        verify(view).selectQuality(VideoQuality.Q1080P)
        verify(view).setPlaySpeed(1f)
        verify(view).showHideLiveSettingButton(false)
        verify(view).showSettingButton(true)
        verify(view).setShowHideOwnerInfo(false)
        verify(view).loadSeekPreview(1, 11)
        state.onPlayInfo(playInfo(more = ""","accept_quality":[64]"""))
        assertEquals("the longer list stays", 2, state.qualities.size)
    }

    @Test
    fun namesTheQualityThatWasAskedForWhenTheAnswerIsUnknown() {
        open(video(more = ""","owner":{"mid":"3"}"""))
        state.videoQuality = VideoQuality.Q720P
        state.onPlayInfo(playInfo(quality = 1))
        verify(view).selectQuality(VideoQuality.Q720P)
        verify(view).setShowHideOwnerInfo(true)
        verify(view, never()).setQualities(any())
    }

    @Test
    fun asksForTheFirstDanmaku() {
        start()
        assertEquals(listOf<Any?>(11L, 1L, 1), asked("getVideoCommentWbi").single().take(3))
    }

    @Test
    fun playsAVideoInSeveralFiles() {
        open()
        state.startPosition = 3000
        state.onPlayInfo(
            json("""{"quality":64,"durl":[{"url":"https://v/1"},{"url":"https://v/2"}]}""")
        )
        assertEquals("ConcatenatingMediaSource", sources().single().javaClass.simpleName)
        verify(player).seekTo(3000)
        verify(view).selectVideoCodec(null)
        verify(view).setShowMultiWindowTimeBar(true)
    }

    @Test
    fun remembersTheMediaServers() {
        start()
        val kept = AppController.instance().getSharedPreferences("BLBL", 0)
        assertEquals("https://v", kept.getString("mediaHosts", ""))
    }

    @Test
    fun playsAVideoWithoutSound() {
        start(playInfo(audio = emptyList()))
        assertFalse(sources().single() is MergingMediaSource)
    }

    @Test
    fun saysThatThereIsNoStream() {
        open()
        page.playVideo(null)
        state.onPlayInfo(json("""{"quality":80}"""))
        assertTrue(players.isEmpty())
        assertEquals(app.getString(R.string.playback_no_stream), errors().single())
        verify(view, never()).setPlaySpeed(1f)
    }

    @Test
    fun waitsUntilThePageIsShown() {
        open()
        hide(true)
        state.onPlayInfo(playInfo())
        assertTrue(players.isEmpty())
        hide(false)
        assertEquals(1, players.size)
        assertTrue("nobody paused it", fake.playWhenReady)
    }

    @Test
    fun showsTheAddressesForDebugging() {
        preferences.edit().putBoolean("showDebug", true).commit()
        mockConstruction(DebugTextViewHelper::class.java).use { helpers ->
            start()
            val first = helpers.constructed().single()
            verify(first).setVideoUrl("v")
            verify(first).setAudioUrl("a")
            verify(first).start()
            state.onPlayInfo(playInfo(audio = emptyList()))
            verify(first).stop()
            val second = helpers.constructed().last()
            verify(second, never()).setAudioUrl(any())
            home()
            verify(second).stop()
        }
    }

    @Test
    fun tellsTheServerWhereTheVideoIsShown() {
        mockConstruction(
            DefaultHttpDataSource.Factory::class.java,
            withSettings().defaultAnswer(RETURNS_SELF)
        ).use { factories ->
            fun sent() =
                factories.constructed().flatMap { calls(it, "setDefaultRequestProperties") }
                    .map { it.single() as Map<*, *> }.toSet()
            `when`(network.currentUA).thenReturn("agent")
            start()
            verify(factories.constructed().first()).setUserAgent("agent")
            verify(factories.constructed().first()).setAllowCrossProtocolRedirects(true)
            val site = "https://www.bilibili.com/"
            assertEquals(setOf(mapOf("Origin" to site, "Referer" to site + "video/BV1")), sent())
        }
        mockConstruction(
            DefaultHttpDataSource.Factory::class.java,
            withSettings().defaultAnswer(RETURNS_SELF)
        ).use { factories ->
            startLive()
            val site = "https://live.bilibili.com/"
            val sent = calls(factories.constructed().last(), "setDefaultRequestProperties")
            assertEquals(mapOf("Origin" to site, "Referer" to site + "6"), sent.single().single())
        }
    }

    @Test
    fun changesTheAudio() {
        val audio = listOf(30216, 30280).map { track(it, "mp4a", "https://a/$it") }
        start(playInfo(audio = audio))
        fake.position = 7000
        for (index in listOf(-1, 2)) buttons.onAudioChange(index)
        assertEquals(1, sources().size)
        panel.onAudioChange(1)
        verify(view).showHideSettingView(false)
        assertEquals(2, sources().size)
        verify(player).seekTo(7000)
        assertEquals(
            listOf(AudioQuality.Q64K, AudioQuality.Q64K),
            listOf(state.playingAudio, state.preferredAudio)
        )
        verify(view).selectAudio(AudioQuality.Q64K)
    }

    @Test
    fun changesTheCodec() {
        Decoders.add("video/hevc")
        val both = listOf(track(80, "avc1", "https://v/avc"), track(80, "hev1", "https://v/hevc"))
        start(playInfo(video = both))
        val codecs = state.availableVideoCodecs
        for (index in listOf(-1, codecs.size)) buttons.onVideoCodecChange(index)
        assertEquals(1, sources().size)
        panel.onVideoCodecChange(codecs.indexOf(VideoCodecEnum.AVC))
        assertEquals(VideoCodecEnum.AVC, state.requestedVideoCodec)
        assertEquals(2, sources().size)
        page.stopVideo()
        buttons.onVideoCodecChange(0)
        assertEquals("nothing plays", 2, sources().size)
    }

    @Test
    fun changesTheQuality() {
        start(playInfo(more = ""","accept_quality":[116,64]"""))
        fake.position = 7000
        val before = asked("getVideoPlayInfoWbi").size
        for (index in listOf(-1, 2)) buttons.onResolutionChange(index)
        assertEquals(before, asked("getVideoPlayInfoWbi").size)
        panel.onVideoQualityChange(1)
        assertEquals(VideoQuality.Q720P, state.requestedQuality)
        assertEquals(VideoQuality.Q720P, state.videoQuality)
        assertEquals(7000, state.startPosition)
        assertEquals(before + 1, asked("getVideoPlayInfoWbi").size)
        assertNull(lastToast())
        panel.onVideoQualityChange(0)
        assertEquals(app.getString(R.string.change_resolution_need_vip), lastToast())
        assertEquals(before + 2, asked("getVideoPlayInfoWbi").size)
    }

    @Test
    fun saysWhatAQualityNeeds() {
        val vip = app.getString(R.string.change_resolution_need_vip)
        val login = app.getString(R.string.change_resolution_need_login)
        start(playInfo(more = ""","accept_quality":[120,80,74,64]"""))

        fun said(index: Int): String? {
            ShadowToast.reset()
            panel.onVideoQualityChange(index)
            return lastToast()
        }
        state.settings.signedIn = false
        state.settings.premiumMember = false
        assertEquals("signed out", listOf(vip, login, login, null), List(4, ::said))
        state.settings.signedIn = true
        assertEquals("no member", listOf(vip, null, null, null), List(4, ::said))
        state.settings.premiumMember = true
        assertEquals("member", listOf(null, null, null, null), List(4, ::said))
    }

    /** The old picture goes on, and can be moved, until the new streams are there. */
    @Test
    fun changesTheQualityWhereThePlayerIsByThen() {
        start(playInfo(more = ""","accept_quality":[116,64]"""))
        fake.position = 7000
        panel.onVideoQualityChange(1)
        fake.position = 60_000
        state.onPlayInfo(playInfo())
        assertEquals(2, sources().size)
        assertEquals(listOf<Any?>(60_000L), calls(player, "seekTo").map { it.single() })
    }

    @Test
    fun changesSubtitlesSpeedAndSize() {
        start()
        state.subtitles = json("""[{"lan":"zh"},{"lan":"en"}]""")
        buttons.onSubtitleChange(1)
        assertEquals(1, state.subtitle)
        panel.onSubtitleChange(0)
        assertEquals(0, state.subtitle)
        verify(view).showHideSettingView(false)
        buttons.onPlaySpeedChange(2f)
        assertEquals(2f, state.speed)
        buttons.onAspectRatioChange(3)
        verify(view).setResizeMode(3)
    }

    @Test
    fun startsAgainForAnotherAudioTrackAtAnotherSpeed() {
        val dash = ""","dolby":{"audio":[{"id":30250,"base_url":"https://a/d"}]}"""
        state(AudioQuality.DolbyAtoms.code)
        start(playInfo(dash = dash))
        fake.position = 8000
        val old = player
        fake.each { onPlaybackParametersChanged(androidx.media3.common.PlaybackParameters(1f)) }
        assertEquals(1, players.size)
        fake.each { onPlaybackParametersChanged(androidx.media3.common.PlaybackParameters(1.5f)) }
        verify(old).release()
        assertEquals(2, players.size)
        verify(player).seekTo(8000)
        verify(player).setPlaybackSpeed(1.5f)
        assertTrue(fake.playWhenReady)
    }

    @Test
    fun playsALiveRoomAfterAFastDolbyVideo() {
        state(AudioQuality.DolbyAtoms.code)
        open()
        state.speed = 2f
        val dash = ""","dolby":{"audio":[{"id":30250,"base_url":"https://a/d"}]}"""
        state.onPlayInfo(playInfo(dash = dash))
        fake.ready()
        page.stopVideo()
        state.video = json("""{"aid":6,"title":"room","redirect_url":"https://live/6"}""")
        state.kind = MediaKind.LIVE
        state.liveStreams = json<List<LiveDUrlModel>>("""[{"url":"https://l/1"}]""")
        page.playLive()
        assertEquals("a new player for the other sound", 2, players.size)
        assertTrue(fake.playWhenReady)
    }

    private fun state(audio: Int) = preferences.edit().putInt("defaultAudioTrack", audio).commit()

    @Test
    fun startsALiveRoom() {
        preferences.edit().putBoolean("showBottomProgressBar", true).commit()
        startLive()
        for (hidden in listOf(
            "showSettingButton", "showHideEpisodeButton", "showHideActionButton",
            "showHideSubtitleButton", "showHideFfRe", "showHideNextPrevious",
            "showHideRelatedButton", "showHideRepeatButton", "setShowHideOwnerInfo"
        )) {
            assertEquals(hidden, listOf<Any?>(false), viewGot(hidden))
        }
        verify(view).showHideLiveSettingButton(true)
        verify(view).setTitle("room")
        verify(view).setSubTitle(app.getString(R.string.living))
        assertEquals(View.GONE, find<View>(R.id.bottom_progress_bar).visibility)
        state.speed = 2f
        verify(player).setPlaybackSpeed(1f)
        assertEquals(1, sources().size)
        verify(view).initDmPlayer()
        assertEquals(listOf<Any?>(6L), asked("getLiveChatRoomUrl").single().dropLast(1))
    }

    @Test
    fun waitsWithALiveRoomToo() {
        open(json<VideoModel>("""{"aid":6,"redirect_url":"https://live.bilibili.com/6"}"""))
        hide(true)
        state.liveStreams = json<List<LiveDUrlModel>>("""[{"url":"https://l/1"}]""")
        page.playLive()
        assertTrue(players.isEmpty())
        hide(false)
        assertEquals(1, players.size)
        state.liveStreams = emptyList<LiveDUrlModel>()
        page.playLive()
        assertEquals(1, sources().size)
    }
}
