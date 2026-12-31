package com.xx.blbl.ui.playback

import android.app.Dialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.xx.blbl.R
import com.xx.blbl.model.interaction.InteractionEdgeQuestionChoiceModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.network.response.ChapterModel
import com.xx.blbl.platform.ContinueWatching
import com.xx.blbl.platform.Toasts
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.playback.PlaybackCoordinator
import com.xx.blbl.playback.RemoteSession
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import com.xx.blbl.ui.view.interaction.InteractionVideoHandleView

/** The player page. It keeps a player only while it is on the screen. */
@OptIn(UnstableApi::class)
class PlaybackFragment :
    Fragment(R.layout.fragment_video_player),
    MainActivity.BackHandler,
    ScreenEvents.Listener {
    @JvmField
    var playerView: MyPlayerView? = null

    @JvmField
    var player: ExoPlayer? = null

    @JvmField
    var interaction: InteractionVideoHandleView? = null

    @JvmField
    var relatedAdapter: CardAdapter<VideoModel>? = null

    /** The next back press leaves, whatever is open. */
    @JvmField
    var exiting = false

    @JvmField
    val playbackHandler = Handler(Looper.getMainLooper())

    val coordinator = PlaybackCoordinator(this)

    internal var views: PageViews? = null
    internal val recovery = PlaybackRecovery(this)
    internal val ticker = PlaybackTicker(this)
    internal val loader = PlayerLoader(this)
    internal val header = PlayerHeader(this)
    internal val progress = WatchProgress(this)
    internal val sleep = SleepTimer(this)
    internal val chat = LiveChatLink(this)
    private val related = RelatedPanel(this)
    private val danmaku = PendingDanmaku(this)
    private val verification = VerificationPrompt(this)
    internal val buttons = PlayerButtons(this)
    internal var remoteSession: RemoteSession? = null
    internal var episodePicker: EpisodePicker? = null

    private var destroyed = false
    private var started = false

    private var resumeWhenShown = false
    private var pausedByHome = false
    internal var ended = false

    val isOpen get() = isAdded && !destroyed

    val isPlaybackActive get() = isOpen && started && !isHidden && playerView != null

    val mainActivity get() = activity as? MainActivity

    private val live get() = coordinator.kind == MediaKind.LIVE

    internal val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            val view = playerView ?: return
            view.keepScreenOn = playing
            if (playing && isPlaybackActive) {
                danmaku.flush()
                view.startDm()
                view.seekDmTo(player?.currentPosition ?: 0)
            } else {
                view.pauseDm()
            }
            views?.showClock(!playing)
            progress.heartbeat(if (playing) 3 else 2)
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                ended = false
                recovery.onReady()
            } else if (state == Player.STATE_ENDED && !ended) {
                ended = true
                if (recovery.rejoinLive()) return
                player?.let(progress::keep)
                if (sleep.onEnded()) return
                if (views?.related?.isVisible != true) coordinator.playNext(false)
                if (coordinator.interactive) interaction?.askAtEnd()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (tracks.isEmpty) return
            recovery.onTracks()
            loader.onTracks()
        }

        override fun onPlayerError(error: PlaybackException) = recovery.onError(error)

        override fun onPlaybackParametersChanged(parameters: PlaybackParameters) {
            // Live only speeds up to catch up; the next video does not.
            if (live && parameters.speed != 1f) return
            if (!coordinator.speedChangesAudio(parameters.speed)) return
            // A reused audio output keeps timing Dolby by the previous speed.
            suspendPlayer()
            restoreVisibleSource()
        }

        override fun onVideoSizeChanged(size: VideoSize) {
            interaction?.setVideoViewport(size.width, size.height)
        }
    }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val state = coordinator
        arguments?.let(::readArguments)
        // The arguments name the video that was opened, which may not be the one playing now.
        ContinueWatching.decode(saved?.getString("playing"))?.let { playing ->
            state.video = playing
            state.startPosition = playing.progress
            state.startEpisode = 0
            state.resume = false
            state.resumeAnyPart = false
            state.playlist = state.playlist?.let { list ->
                list.drop(list.indexOfFirst { it.aid == playing.aid } + 1)
            }
        }
        state.context = context
        state.videoQuality =
            if (state.settings.signedIn) VideoQuality.Q1080P else VideoQuality.Q720P
    }

    @Suppress("DEPRECATION", "UNCHECKED_CAST")
    private fun readArguments(arguments: Bundle) {
        val state = coordinator
        val video = arguments.getSerializable("model") as? VideoModel
        state.video = video
        state.playlist = arguments.getSerializable("list") as? List<VideoModel>
        state.startEpisode = arguments.getInt("startEpisode")
        val position =
            video?.progress?.takeIf { it != 0L } ?: arguments.getLong("progress")
        state.resume = arguments.getBoolean("resume", position == 0L)
        // Negative in the history of a video watched to the end: play it from the start.
        state.startPosition = position.coerceAtLeast(0)
        state.resumeAnyPart =
            arguments.getBoolean("anyPart", state.resume && video?.cid == 0L)
    }

    override fun onSaveInstanceState(saved: Bundle) {
        super.onSaveInstanceState(saved)
        if (live) return
        val position = player?.currentPosition ?: coordinator.startPosition
        saved.putString("playing", ContinueWatching.encode(coordinator.video, position))
    }

    override fun onViewCreated(root: View, saved: Bundle?) {
        super.onViewCreated(root, saved)
        destroyed = false
        val state = coordinator
        val views = PageViews(root)
        this.views = views
        val view: MyPlayerView = root.findViewById(R.id.playerView)
        playerView = view
        related.setUp(views)
        state.loadPreferences()
        applySettings(view)
        view.setOnPlayerSettingChange(buttons.settings)
        view.setOnVideoSettingChangeListener(buttons)
        view.setControllerVisibilityListener(
            MyPlayerView.ControllerVisibilityListener { onControls(it == View.VISIBLE) }
        )
        interaction = root.findViewById<InteractionVideoHandleView>(R.id.interaction_view).also {
            it.callback = storyChoices
        }
        view.showHideFfRe(state.showSeekButtons)
        view.showHideNextPrevious(state.showNextPrevious)
        view.showHideDmSwitchButton(state.showDanmakuSwitch)
        view.setSeekSecond(state.seekSeconds)
        views.debug.isVisible = state.showDebug
        views.subtitle.setTextSize(TypedValue.COMPLEX_UNIT_PX, state.subtitleSize)
        views.progress.isVisible = state.showProgressBar
        sleep.setUp(view)
        state.loadVideoDetails()
    }

    private val storyChoices = object : InteractionVideoHandleView.Callback {
        override fun onPauseVideo() {
            player?.pause()
        }

        override fun onChoice(choice: InteractionEdgeQuestionChoiceModel) {
            val video = coordinator.video ?: return
            if (choice.cid == 0L) return
            recovery.reset()
            coordinator.requests.cancel()
            video.cid = choice.cid
            coordinator.lastChoice = choice.id
            coordinator.startPosition = 0
            coordinator.showSubtitles(null)
            showChapters(null)
            coordinator.requestVodPlayback()
        }
    }

    private fun onControls(visible: Boolean) {
        val views = views ?: return
        val space = if (visible) R.dimen.px300 else R.dimen.px60
        views.subtitle.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = Math.round(resources.getDimension(space))
        }
        views.progress.isVisible = coordinator.showProgressBar && !visible
        views.showClock(visible)
    }

    private fun applySettings(view: MyPlayerView) {
        view.setPremiumMember(coordinator.settings.premiumMember)
        view.appController.relatedShortcut = !coordinator.settings.simpleRemoteKeys
    }

    fun toast(message: String) {
        context?.let { Toasts.makeText(it, message, Toast.LENGTH_SHORT).show() }
    }

    // Playing.

    fun playVideo(info: PlayInfoModel?) = loader.playVideo(info)

    fun playLive() = loader.playLive()

    /** False while a video is only asked for, also when the player of the one before is kept. */
    fun loaded() = (player?.mediaItemCount ?: 0) > 0

    fun stopVideo() {
        saveProgress()
        recovery.reset()
        player?.run {
            pause()
            // In this order: a player that loses its video before it stops reports the end of it.
            stop()
            clearMediaItems()
        }
        danmaku.forget()
        views?.subtitle?.isVisible = false
        views?.progress?.progress = 0
        playerView?.initDmPlayer()
    }

    /** Pauses until [dialog] closes, unless its listener is taken away before. */
    internal fun pauseFor(dialog: Dialog) {
        val resume = player?.playWhenReady == true
        player?.pause()
        dialog.setOnDismissListener {
            val player = player
            if (player == null || !resume) return@setOnDismissListener
            if (isHidden) resumeWhenShown = true else player.play()
        }
        dialog.show()
    }

    /** Presses back until the page is gone. */
    @Suppress("DEPRECATION")
    internal fun leave() {
        exiting = true
        mainActivity?.goBack()
    }

    override fun handleBack(): Boolean {
        val view = playerView
        val stays = when {
            exiting -> false
            view?.dismissSettingsOnBack() == true -> true
            views?.related?.isVisible == true -> true.also { related.show(false) }
            views?.next?.isVisible == true -> true.also { ticker.cancelNext() }
            view?.hideControllerOnBack() == true -> true
            else -> false
        }
        if (!stays) saveProgress()
        return stays
    }

    fun saveProgress() = progress.save()

    // What the player shows.

    fun selectAudio(quality: AudioQuality) {
        if (isOpen) playerView?.selectAudio(quality)
    }

    fun showDanmaku(lines: List<DanmakuItemData>, reset: Boolean) = danmaku.show(lines, reset)

    fun showDetails() = header.showDetails()

    fun updateEpisodeHeader() {
        header.update()
        episodePicker?.refreshTitle()
    }

    fun showSubtitles(subtitles: List<SubtitleInfoModel>?) {
        if (!isOpen) return
        val off = SubtitleInfoModel().apply {
            id = "-1"
            lan = getString(R.string.off)
            lan_doc = lan
        }
        playerView?.setSubtitles(subtitles?.plus(off))
        playerView?.showHideSubtitleButton(subtitles != null)
    }

    fun showChapters(chapters: List<ChapterModel>?) {
        if (isOpen) playerView?.setChapters(chapters.orEmpty())
    }

    fun showRelatedButton(show: Boolean) {
        if (isOpen) playerView?.showHideRelatedButton(show)
    }

    fun showRelated(show: Boolean) = related.show(show, restoreFocus = show)

    // Failures.

    fun showError(message: String?) {
        if (isOpen) playerView?.setCustomErrorMessage(message)
    }

    /** Not over a video that plays on while another quality loads. */
    fun showWaiting() {
        if (player?.isPlaying != true) playerView?.showWaiting()
    }

    /** Asks again for a video that never started. */
    fun retry() = recovery.retry()

    /** Asks again until the network is back. Other failures would only repeat. */
    fun retryStart(failure: Throwable?) = recovery.retryStart(failure)

    fun showPlaybackRequestError(message: String) = recovery.showRequestError(message)

    /** Also what a room says while its streamer reconnects, so one that played is asked again. */
    fun showLiveOffAir() = recovery.showLiveOffAir()

    fun showPlaybackVerification() {
        verification.required = true
        player?.pause()
        views?.progress?.isVisible = false
        showError(getString(R.string.playback_verification_message))
        verification.present()
    }

    fun clearPlaybackVerification() = verification.clear()

    // Live chat.

    fun liveChatGeneration() = chat.generation

    fun acceptsLiveChat(generation: Long, room: Long) = chat.accepts(generation, room)

    /** Called on any thread. A closed or replaced chat has another generation. */
    fun liveChatLost(generation: Long, room: Long) = chat.lost(generation, room)

    // Coming and going.

    override fun onStart() {
        super.onStart()
        started = true
        ScreenEvents.register(this)
        val view = playerView
        if (!isPlaybackActive || view == null) return
        applySettings(view)
        restoreVisibleSource()
        danmaku.flush()
        view.onResume()
    }

    override fun onResume() {
        super.onResume()
        if (pausedByHome) player?.play()
        pausedByHome = false
        verification.present()
    }

    override fun onPause() {
        pausedByHome = remoteSession?.justPaused() == true
        super.onPause()
    }

    override fun onStop() {
        started = false
        verification.dismiss()
        ScreenEvents.unregister(this)
        chat.close()
        playerView?.onPause()
        suspendPlayer()
        super.onStop()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (hidden) {
            chat.close()
            // Screens stack up, and each hidden player would keep its whole buffer.
            if (player != null) suspendPlayer()
            return
        }
        val view = playerView
        if (!isPlaybackActive || view == null) return
        restoreVisibleSource()
        if (live && coordinator.liveChat == null) chat.request()
        applySettings(view)
        danmaku.flush()
    }

    private fun suspendPlayer() {
        ticker.stop()
        saveProgress()
        player?.let {
            val over = it.playbackState == Player.STATE_ENDED
            coordinator.startPosition = if (over) 0 else it.currentPosition
            resumeWhenShown = (it.playWhenReady || pausedByHome) && !over
        }
        loader.release()
    }

    private fun restoreVisibleSource() {
        if (!isPlaybackActive || verification.required) return
        val paused = !resumeWhenShown && !loader.pending
        resumeWhenShown = false
        if (live && coordinator.liveStreams != null) {
            playLive()
        } else if (player == null || loader.pending) {
            playVideo(coordinator.playInfo)
        }
        if (paused) player?.pause()
    }

    override fun onMessageEvent(event: String) {
        val view = playerView ?: return
        when (event) {
            "keyMenuPress" -> if (isVisible) view.showHideSettingView(true)

            "updateUserInfo", "signOut" ->
                view.setPremiumMember(coordinator.settings.premiumMember)
        }
    }

    override fun onDestroyView() {
        sleep.cancel()
        verification.required = false
        verification.dismiss()
        danmaku.forget()
        saveProgress()
        destroyed = true
        coordinator.requests.cancel()
        ScreenEvents.unregister(this)
        playbackHandler.removeCallbacksAndMessages(null)
        chat.close()
        loader.release()
        playerView?.destroy()
        playerView = null
        relatedAdapter = null
        views = null
        super.onDestroyView()
    }
}
