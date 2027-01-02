package com.xx.blbl.ui.view.exoplayer

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.core.view.isVisible
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.PositionInfo
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerControlView
import androidx.media3.ui.PlayerView
import androidx.media3.ui.R.string.exo_controls_hide
import androidx.media3.ui.R.string.exo_controls_show
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.ui.DanmakuView
import com.xx.blbl.R
import com.xx.blbl.model.player.VideoCodecEnum
import com.xx.blbl.model.subtitle.SubtitleInfoModel
import com.xx.blbl.model.video.quality.AudioQuality
import com.xx.blbl.model.video.quality.VideoQuality
import com.xx.blbl.network.response.ChapterModel

private val DPAD = setOf(
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER
)

/** The video with everything over it: danmaku, controls, skipping and settings. */
@OptIn(UnstableApi::class)
class MyPlayerView(context: Context, attributes: AttributeSet) : FrameLayout(context, attributes) {
    fun interface ControllerVisibilityListener {
        fun onVisibilityChanged(visibility: Int)
    }

    /** This layer renders video. Remote focus belongs to this view and the app controls. */
    private val videoView = PlayerView(context, attributes).apply {
        useController = false
        id = View.NO_ID
        isFocusableInTouchMode = false
        isFocusable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
    }
    private val buffering: View = videoView.findViewById(androidx.media3.ui.R.id.exo_buffering)
    val appController = MyPlayerControlView(context, attributes)
    private val timeBar: RoundTimeBar = appController.findViewById(R.id.exo_progress)
    internal val seekPreview = SeekPreviewView(context)
    internal val seekOverlay = SeekOverlay(context, this, seekPreview)
    private val settingView = MyPlayerSettingView(context, attributes)
    private val danmakuView = DanmakuView(context)
    private val danmaku = PlayerDanmaku(danmakuView, settingView)
    private var videoSettings: OnVideoSettingChangeListener? = null
    private var visibilityListener: ControllerVisibilityListener? = null
    private var consumeBackUp = false
    private var waiting = false
    private var hiding = false
    private var settingsOrigin: View? = null
    internal var onQuickActions: (() -> Unit)? = null
    internal var canQuickActions: () -> Boolean = { true }
    private val holdOk = HoldOk(this, ::canHoldOk, ::toControls) { onQuickActions?.invoke() }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            if (playing) startDm() else pauseDm()
            updateController()
        }

        override fun onPositionDiscontinuity(from: PositionInfo, to: PositionInfo, reason: Int) =
            seekDmTo(to.positionMs)

        override fun onPlaybackParametersChanged(parameters: PlaybackParameters) {
            danmaku.setSpeed(parameters.speed)
            settingView.currentSpeed = parameters.speed
        }

        override fun onPlaybackStateChanged(state: Int) = updateController()
    }

    private val gestures = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(event: MotionEvent): Boolean {
                seekOverlay.seek(event.x, 0)
                return true
            }

            /** One more tap while seeking goes further. */
            override fun onSingleTapUp(event: MotionEvent): Boolean {
                if (seekOverlay.isSeeking) seekOverlay.seek(event.x, 0)
                return seekOverlay.isSeeking
            }

            override fun onSingleTapConfirmed(event: MotionEvent) =
                seekOverlay.isSeeking || performClick()
        }
    )

    var player: Player? = null
        set(value) {
            field?.removeListener(playerListener)
            field = value
            videoView.player = value
            appController.player = value
            seekOverlay.player = value
            danmaku.player = value
            if (value != null) {
                value.addListener(playerListener)
                settingView.currentSpeed = value.playbackParameters.speed
            }
            updateController()
        }

    internal var useController = true
        set(value) {
            field = value
            if (!value) hideController()
            describe()
        }

    internal val isSeekLayerShowing get() = seekOverlay.isVisible || seekPreview.active

    init {
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        isFocusable = true
        // From Android 8 the system lays a translucent white over a focused view, here the video.
        if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        isClickable = true
        danmakuView.id = R.id.dmk_view
        appController.id = R.id.exo_controller
        settingView.id = R.id.setting_view
        settingView.visibility = GONE
        for (layer in listOf(videoView, danmakuView, appController)) addView(layer)
        addView(seekOverlay, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        for (layer in listOf(seekPreview, settingView)) addView(layer)
        connectControls()
        connectSettings()
        describe()
    }

    private fun connectControls() {
        appController.hideImmediately()
        appController.attach(seekPreview) {
            describe()
            visibilityListener?.onVisibilityChanged(it)
        }
        appController.showDanmakuOn(settingView.dmEnable)
        appController.bind(R.id.button_dm_switch, settingView::dmEnableClick)
        appController.bind(R.id.exo_settings) { showHideSettingView(true) }
        appController.bind(R.id.button_subtitle) {
            showHideSettingView(true)
            settingView.showSubtitles(closeOnBack = true)
        }
        appController.bind(R.id.button_chapters) {
            showHideSettingView(true)
            settingView.showChapters(
                timeBar.chapters,
                timeBar.chapterAt(player?.currentPosition ?: 0),
                closeOnBack = true
            )
        }
        appController.bind(R.id.button_live_settings) { showHideSettingView(true) }
        settingView.onLiveQualityLabel = { appController.qualityLabel = it }
    }

    private fun connectSettings() {
        settingView.onClose = closed@{
            val origin = settingsOrigin
            settingsOrigin = null
            val fromBar = generateSequence(origin) { it.parent as? View }.contains(appController)
            if (fromBar) showController()
            if (origin?.isShown == true && origin.requestFocus()) return@closed
            if (fromBar) appController.restoreActionFocus() else requestFocus()
        }
        settingView.onPlayerSettingInnerChange = object : OnPlayerSettingInnerChange {
            override fun onAspectRatioChange(ratio: Int) = setResizeMode(ratio)

            override fun onPlaybackSpeedChange(speed: Float) {
                player?.setPlaybackSpeed(speed)
                danmaku.setSpeed(speed)
                settingView.currentSpeed = speed
            }

            override fun onChapterChange(chapter: ChapterModel) {
                player?.seekTo(chapter.from * 1000)
            }

            override fun onDanmakuChange(update: DanmakuConfig.() -> Unit) {
                danmaku.change(update)
                appController.showDanmakuOn(settingView.dmEnable)
            }
        }
    }

    fun settings() = settingView

    fun initDmPlayer() = danmaku.reset()

    fun addOneDm(item: DanmakuItemData) = danmaku.send(item)

    fun updateDmData(items: List<DanmakuItemData>) = danmaku.add(items)

    fun startDm() = danmaku.start()

    fun pauseDm() = danmaku.pause()

    val currentDmTimeMs get() = danmaku.time

    fun seekDmTo(position: Long) = danmaku.seekTo(position)

    fun loadSeekPreview(aid: Long, cid: Long) = seekPreview.load(aid, cid)

    fun setChapters(chapters: List<ChapterModel>) {
        timeBar.chapters = chapters
        seekOverlay.chapters = chapters
        appController.setShown(chapters.isNotEmpty(), R.id.button_chapters)
    }

    /** Null hides the curve. */
    fun setHeat(seconds: FloatArray?, durationMs: Long) {
        appController.findViewById<HeatBarView>(R.id.heat_bar).levels =
            HeatBarView.levels(seconds, durationMs)
    }

    fun onPause() {
        videoView.onPause()
        pauseDm()
    }

    fun onResume() {
        videoView.onResume()
        if (player?.isPlaying == true) startDm()
    }

    fun destroy() {
        holdOk.cancel()
        appController.videoSettings = null
        player = null
        danmaku.release()
        removeAllViews()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val key = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        if (key == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP && consumeBackUp) {
            consumeBackUp = false
            return true
        }
        val player = player
        if (player?.isPlayingAd == true) return super.dispatchKeyEvent(event)
        if (key != KeyEvent.KEYCODE_DPAD_CENTER && key != KeyEvent.KEYCODE_ENTER) holdOk.cancel()
        if (settingView.isShowing) return toSettings(event)
        if (settingView.isShown && key == KeyEvent.KEYCODE_BACK) return true
        val media =
            key == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || key == KeyEvent.KEYCODE_MEDIA_REWIND
        val sideways = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT
        val hidden = useController && !appController.isVisible
        if (key == KeyEvent.KEYCODE_MENU && down) {
            showHideSettingView(true)
            return true
        }
        // Media3 would seek on every repeat of a held media key, and by steps of its own.
        if (media || (sideways && (seekOverlay.isSeeking || hidden))) {
            if (down) skip(event)
            return true
        }
        if (down && seekOverlay.isSeeking) {
            seekOverlay.finish()
            if (key == KeyEvent.KEYCODE_BACK) {
                consumeBackUp = true
                return true
            }
        }
        if (useController && key in DPAD) return holdOk.intercept(event) || toControls(event)
        val play = key == KeyEvent.KEYCODE_MEDIA_PLAY || key == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        if (play && down && ((player?.mediaItemCount ?: 0) == 0 || player?.playerError != null)) {
            appController.dispatchPlayPause()
            return true
        }
        return (useController && appController.dispatchMediaKeyEvent(event)) ||
            super.dispatchKeyEvent(event)
    }

    private fun toSettings(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.keyCode != KeyEvent.KEYCODE_BACK) {
            return settingView.dispatchKeyEvent(event)
        }
        consumeBackUp = true
        if (event.repeatCount == 0) settingView.onBack()
        return true
    }

    private fun canHoldOk() = !appController.isVisible && !isSeekLayerShowing &&
        !settingView.isShowing && canQuickActions()

    private fun toControls(event: KeyEvent): Boolean {
        val key = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        val hidden = !appController.isVisible
        if (hidden && !down) return true
        showController()
        val center = key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
        val first = hidden || (center && down && appController.lacksFocus())
        if (first || (!navigates(event) && down)) appController.onFirstKey(key)
        return true
    }

    private fun navigates(event: KeyEvent) =
        appController.navigate(event) || super.dispatchKeyEvent(event)

    private fun skip(event: KeyEvent) {
        val forward = event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
            event.keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
        seekOverlay.seek(if (forward) width.toFloat() else 0f, event.repeatCount)
    }

    @SuppressLint("ClickableViewAccessibility") // The gestures call performClick.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestures.onTouchEvent(event)
        return true
    }

    override fun performClick(): Boolean {
        if (useController) if (appController.isVisible) hideController() else showController()
        super.performClick()
        return true
    }

    fun showController() {
        if (!useController) return
        hiding = false
        val player = player
        val stays = player == null || !player.playWhenReady ||
            player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED
        appController.showTimeoutMs = if (stays) 0 else PlayerControlView.DEFAULT_SHOW_TIMEOUT_MS
        appController.show()
    }

    fun hideController() {
        hiding = true
        appController.hide()
    }

    /** False when they are gone, or on their way out because BACK was pressed before. */
    fun hideControllerOnBack(): Boolean {
        // They go by themselves in two steps, and the progress bar stays longer than the buttons.
        val shown = appController.isVisible && !hiding
        if (shown) hideController()
        return shown
    }

    val isControllerFullyVisible get() = appController.isFullyVisible

    fun setControllerVisibilityListener(listener: ControllerVisibilityListener?) {
        visibilityListener = listener
    }

    private fun updateController() =
        if (appController.isVisible && !hiding) showController() else Unit

    private fun describe() {
        val text = if (isControllerFullyVisible) exo_controls_hide else exo_controls_show
        contentDescription = if (useController) resources.getString(text) else null
    }

    /** Until the video's address is known there is no player, or one that is done, to show this. */
    fun showWaiting() {
        waiting = true
        // After the player's own update, which hides it when a video ends.
        post { if (waiting) buffering.visibility = VISIBLE }
    }

    fun setCustomErrorMessage(message: CharSequence?) {
        waiting = false
        if (message != null) buffering.visibility = GONE
        videoView.setCustomErrorMessage(message)
    }

    fun setResizeMode(ratio: Int) {
        videoView.resizeMode = ratio
        settingView.currentScreenRatio = ratio
    }

    fun setSeekSecond(seconds: Int) {
        seekOverlay.stepMs = seconds * 1000L
        appController.stepMs = seconds * 1000L
    }

    fun setOnPlayerSettingChange(listener: OnPlayerSettingChange) {
        settingView.onPlayerSettingChange = listener
    }

    fun setOnVideoSettingChangeListener(listener: OnVideoSettingChangeListener?) {
        appController.videoSettings = listener
        videoSettings = listener
    }

    fun setPremiumMember(premium: Boolean) {
        settingView.premiumMember = premium
    }

    fun selectAudio(quality: AudioQuality) {
        settingView.currentAudioQuality = quality
    }

    fun selectQuality(quality: VideoQuality?) {
        settingView.currentVideoQuality = quality
        appController.qualityLabel = quality?.showName.orEmpty()
    }

    fun selectSubtitle(index: Int) {
        settingView.currentSubtitle = index
    }

    fun selectVideoCodec(codec: VideoCodecEnum?) {
        settingView.currentVideoCodec = codec
    }

    fun setAudiosSelect(qualities: List<AudioQuality>?) {
        settingView.audioQualities = qualities
    }

    fun setQualities(qualities: List<VideoQuality>?) =
        settingView.run { videoQualities = qualities }

    fun setSubtitles(subtitles: List<SubtitleInfoModel>?) {
        settingView.subtitles = subtitles
    }

    fun setVideoCodec(codecs: List<VideoCodecEnum>?) {
        settingView.videoCodecs = codecs
    }

    fun setPlaySpeed(speed: Float) = settingView.run { currentSpeed = speed }

    fun setTitle(title: String?) {
        appController.findViewById<TextView>(R.id.text_title).text = title
    }

    fun setSubTitle(title: String?) {
        appController.findViewById<TextView>(R.id.text_sub_title).text = title
    }

    @Suppress("DEPRECATION") // Instead, the parts would have to be one merged source.
    fun setShowMultiWindowTimeBar(show: Boolean) = appController.setShowMultiWindowTimeBar(show)

    fun setShowHideOwnerInfo(show: Boolean) = appController.setShown(show, R.id.button_up_info)

    fun showHideActionButton(show: Boolean) =
        appController.setShown(show, R.id.button_more, R.id.button_comments)

    fun showHideDmSwitchButton(show: Boolean) = appController.setShown(show, R.id.button_dm_switch)

    fun showHideEpisodeButton(show: Boolean) =
        appController.setShown(show, R.id.button_choose_episode)

    fun showHideFfRe(show: Boolean) =
        appController.setShown(show, R.id.button_rewind, R.id.button_fast_forward)

    fun showHideLiveSettingButton(show: Boolean) {
        appController.setLive(show)
        settingView.live = if (show) videoSettings else null
    }

    fun showHideNextPrevious(show: Boolean) =
        appController.setShown(show, R.id.button_previous, R.id.button_next)

    fun showHideRelatedButton(show: Boolean) = appController.setShown(show, R.id.button_related)

    fun showHideRepeatButton(show: Boolean) = appController.setShown(show, R.id.button_repeat)

    fun showHideSubtitleButton(show: Boolean) = appController.setShown(show, R.id.button_subtitle)

    fun showSettingButton(show: Boolean) = appController.setShown(show, R.id.exo_settings)

    fun dismissSettingsOnBack(): Boolean =
        settingView.isShown.also { if (settingView.isShowing) settingView.onBack() }

    fun showHideSettingView(show: Boolean) {
        if (show && !settingView.isShowing) settingsOrigin = rootView.findFocus() ?: this
        settingView.showHide(show)
    }
}
