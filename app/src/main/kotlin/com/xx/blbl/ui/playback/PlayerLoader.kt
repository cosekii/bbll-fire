package com.xx.blbl.ui.playback

import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import com.xx.blbl.R
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.player.loudnessGain
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.playback.PlaybackCoordinator
import com.xx.blbl.playback.PlaybackDiagnostics
import com.xx.blbl.playback.RemoteSession
import com.xx.blbl.ui.settings.ExtraSettings
import com.xx.blbl.ui.view.exoplayer.DebugTextViewHelper
import com.xx.blbl.ui.view.exoplayer.MyPlayerView

/** Creates the player, puts a video or a live room into it and lets go of it. */
@OptIn(UnstableApi::class)
internal class PlayerLoader(private val page: PlaybackFragment) {
    private val state get() = page.coordinator
    private var debugInfo: DebugTextViewHelper? = null
    private var everPlayed = false
    private var alignStart = false

    /** A video arrived while the page was away. */
    var pending = false
        private set

    /** The first seek came before the keyframe index, so it could not use it. */
    fun onTracks() {
        if (!alignStart) return
        alignStart = false
        page.player?.run { seekTo(currentPosition) }
    }

    fun playVideo(info: PlayInfoModel?) {
        if (info == null) return
        state.playInfo = info
        pending = !page.isPlaybackActive
        val view = page.playerView
        if (pending || view == null) return
        view.showHideLiveSettingButton(false)
        view.showSettingButton(true)
        offerQualities(view, info)
        // The viewer may have moved on while the new streams were asked for.
        if (page.loaded() && !state.interactive) {
            page.player?.let { state.startPosition = it.currentPosition }
        }
        val videoUrl = state.selectedVideoUrl()
        val audioUrl = if (videoUrl.isEmpty()) null else state.selectedAudioUrl()
        val segments = state.videoSegments.orEmpty()
        if (videoUrl.isNotEmpty()) {
            startDash(videoUrl, audioUrl, if (state.interactive) 0 else state.startPosition)
        } else if (segments.isNotEmpty()) {
            start(state.startPosition) { segments(segments.map { it.url.orEmpty() }) }
            view.selectVideoCodec(null)
            view.setShowMultiWindowTimeBar(true)
        } else {
            return page.showError(page.getString(R.string.playback_no_stream))
        }
        if (state.startPosition > 0) state.startPosition = 1
        view.setPlaySpeed(state.speed)
        view.selectQuality(
            VideoQuality.entries.find { it.code == info.quality } ?: state.videoQuality
        )
        page.selectAudio(state.playingAudio)
        val video = state.video
        view.setShowHideOwnerInfo(!video?.owner?.mid.isNullOrEmpty())
        state.danmakuSegment = 1
        state.danmakuComplete = false
        if (video != null) {
            page.ticker.loadHeat(video.cid)
            view.loadSeekPreview(video.aid, video.cid)
            page.ticker.loadDanmaku()
        }
        page.ticker.start()
        if (state.showDebug) showDebugInfo(videoUrl, audioUrl)
    }

    private fun offerQualities(view: MyPlayerView, info: PlayInfoModel) {
        val offered = info.accept_quality.orEmpty()
            .mapNotNull { code -> VideoQuality.entries.find { it.code == code } }
            .filter { it.code > 32 && (it.code != 127 || PlaybackCoordinator.decodes8K()) }
        if (offered.size > state.qualities.size) {
            state.qualities.clear()
            state.qualities += offered
        }
        if (state.qualities.isNotEmpty()) view.setQualities(state.qualities)
        val dash = info.dash
        // The best first, as in the list of picture qualities.
        val tracks = dash?.audio.orEmpty()
            .mapNotNull { track -> AudioQuality.entries.find { it.code == track.id } }
            .distinct()
            .sortedByDescending { it.code }
        state.audioQualities = listOfNotNull(
            AudioQuality.Lossless.takeIf { dash?.flac?.audio != null },
            AudioQuality.DolbyAtoms.takeIf { !dash?.dolby?.audio.isNullOrEmpty() }
        ) + tracks
        view.setAudiosSelect(state.audioQualities)
        state.playingAudio = state.preferredAudio
        view.setVideoCodec(state.availableVideoCodecs)
    }

    private fun startDash(videoUrl: String, audioUrl: String?, position: Long) {
        start(position) { dash(videoUrl, audioUrl) }
        page.playerView?.selectVideoCodec(state.playingVideoCodec)
    }

    private fun start(position: Long, source: MediaSources.() -> MediaSource) {
        val view = page.playerView
        pending = !page.isPlaybackActive
        if (pending || view == null) return
        val sources = MediaSources(page.requireContext(), state)
        val player = page.player ?: createPlayer(view, sources)
        // Changing codec, audio or quality reloads the same video, which keeps its decoder budget.
        page.recovery.reset(newVideo = false)
        page.ended = false
        view.setCustomErrorMessage(null)
        // A failure before had hidden it.
        if (state.showProgressBar && !view.isControllerFullyVisible) {
            page.views?.progress?.isVisible = true
        }
        // Paused while the new streams were asked for. A story pauses by itself for its choices.
        val paused = page.loaded() && !player.playWhenReady && !state.interactive
        player.setMediaSource(sources.source())
        player.volume = volumeGain()
        alignStart = position > 0
        player.prepare()
        if (position > 0) player.seekTo(position)
        // Faster than live runs out of video and stops every few seconds.
        player.setPlaybackSpeed(if (state.kind == MediaKind.LIVE) 1f else state.speed)
        // Another speed may have replaced the player for its sound.
        if (!paused) page.player?.play()
        view.keepScreenOn = !paused
        view.requestFocus()
        if (!everPlayed && position > 1) page.toast(page.getString(R.string.tv_resumed_position))
        everPlayed = true
    }

    // Passthrough tracks such as Dolby Atmos go to the TV undecoded, which ignores player volume.
    private fun volumeGain(): Float {
        if (state.kind == MediaKind.LIVE ||
            !ExtraSettings.enabled(ExtraSettings.LOUDNESS)
        ) {
            return 1f
        }
        return loudnessGain(state.playInfo?.volume)
    }

    private fun createPlayer(view: MyPlayerView, sources: MediaSources): ExoPlayer {
        val created = sources.player()
        page.player = created
        // Keeps the decoder for the next video. Android 7 leaks memory with every new one.
        created.setForegroundMode(true)
        created.addListener(page.playerListener)
        created.addAnalyticsListener(PlaybackDiagnostics())
        view.player = created
        page.remoteSession = RemoteSession(
            page.requireContext(),
            created,
            page.buttons::onNext,
            page.buttons::onPrevious,
            page::retry
        )
        page.header.describe()
        return created
    }

    private fun showDebugInfo(videoUrl: String, audioUrl: String?) {
        debugInfo?.stop()
        val player = page.player ?: return
        val text = page.views?.debugText ?: return
        debugInfo = DebugTextViewHelper(player, text).also {
            if (videoUrl.isNotEmpty()) it.setVideoUrl(videoUrl.toUri().host)
            if (!audioUrl.isNullOrEmpty()) it.setAudioUrl(audioUrl.toUri().host)
            it.start()
        }
    }

    fun changeTracks() {
        val video = state.selectedVideoUrl()
        val position = page.player?.currentPosition ?: return
        if (video.isEmpty() || !page.loaded()) return
        startDash(video, state.selectedAudioUrl(), position)
    }

    fun chooseAudio(index: Int) {
        val quality = state.audioQualities.getOrNull(index) ?: return
        state.playingAudio = quality
        state.preferredAudio = quality
        changeTracks()
    }

    fun chooseCodec(index: Int) {
        val codec = state.availableVideoCodecs.getOrNull(index) ?: return
        state.requestedVideoCodec = codec
        changeTracks()
    }

    fun chooseQuality(index: Int) {
        val quality = state.qualities.getOrNull(index) ?: return
        page.recovery.noteQualitySwitch()
        state.videoQuality = quality
        state.requestedQuality = quality
        page.player?.let { state.startPosition = it.currentPosition }
        state.settings.qualityNeeds(quality.code)?.let { page.toast(page.getString(it)) }
        state.loadCurrentMedia()
    }

    fun playLive() {
        pending = !page.isPlaybackActive
        val view = page.playerView
        if (pending || view == null) return
        view.setShowHideOwnerInfo(false)
        view.showSettingButton(false)
        view.showHideEpisodeButton(false)
        view.showHideActionButton(false)
        view.showHideSubtitleButton(false)
        view.showHideFfRe(false)
        view.showHideNextPrevious(false)
        view.showHideRelatedButton(false)
        view.showHideRepeatButton(false)
        view.showHideLiveSettingButton(true)
        state.video?.let {
            page.header.showTitle(it.title)
            page.header.showSubtitle(it.owner?.name, page.getString(R.string.living))
        }
        state.showProgressBar = false
        page.views?.progress?.isVisible = false
        state.liveStreams?.firstOrNull()?.let { stream -> start(0) { live(stream.url.orEmpty()) } }
        view.initDmPlayer()
        if (page.player?.isPlaying == true) view.startDm()
        page.views?.showClock(false)
        page.ticker.start()
        page.chat.request()
    }

    fun release() {
        debugInfo?.stop()
        debugInfo = null
        val released = page.player ?: return
        page.remoteSession?.release()
        page.remoteSession = null
        released.removeListener(page.playerListener)
        // First, while it still has its surface: Android 7 does not get the pictures back otherwise.
        released.release()
        page.playerView?.player = null
        page.player = null
    }
}
