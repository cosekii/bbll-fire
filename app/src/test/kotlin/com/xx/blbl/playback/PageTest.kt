package com.xx.blbl.playback

import android.os.Bundle
import android.os.Looper
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import com.xx.blbl.model.live.LiveDUrlModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.settings.ExtraSettings
import com.xx.blbl.ui.view.exoplayer.MyPlayerControlView
import com.xx.blbl.ui.view.exoplayer.MyPlayerSettingView
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import com.xx.blbl.ui.view.exoplayer.OnPlayerSettingChange
import com.xx.blbl.ui.view.exoplayer.OnVideoSettingChangeListener
import java.time.Duration
import org.junit.After
import org.junit.Before
import org.mockito.MockedConstruction
import org.mockito.Mockito.RETURNS_DEFAULTS
import org.mockito.Mockito.RETURNS_SELF
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.`when`
import org.mockito.Mockito.withSettings
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController

/** A player that does what it is told at once. Tests set the rest and call [each] listener. */
class FakePlayer {
    var state = Player.STATE_IDLE
    var position = 0L
    var duration = 600_000L
    var buffered = 0L
    var items = 0
    var playWhenReady = false
    var error: ExoPlaybackException? = null
    var repeatMode = Player.REPEAT_MODE_OFF
    var volume = 1f
    private var speed = 1f
    private val listeners = mutableListOf<Player.Listener>()

    val player: ExoPlayer = mock(ExoPlayer::class.java) { call ->
        when (call.method.name) {
            "addListener" -> listeners += call.getArgument<Player.Listener>(0)
            "removeListener" -> listeners -= call.getArgument<Player.Listener>(0)
            "setMediaSource" -> items = 1
            "clearMediaItems" -> items = 0
            "getMediaItemCount" -> return@mock items
            "play" -> playWhenReady = true
            "pause" -> playWhenReady = false
            "setPlayWhenReady" -> playWhenReady = call.getArgument(0)
            "getPlayWhenReady" -> return@mock playWhenReady
            "isPlaying" -> return@mock playWhenReady && state == Player.STATE_READY
            "getPlaybackState" -> return@mock state
            "seekTo" -> position = call.arguments.last() as Long
            "getCurrentPosition" -> return@mock position
            "getDuration" -> return@mock duration
            "getTotalBufferedDuration" -> return@mock buffered
            "getPlayerError" -> return@mock error
            "setPlaybackSpeed" -> changeSpeed(call.getArgument(0))
            "getPlaybackParameters" -> return@mock PlaybackParameters(speed)
            "getRepeatMode" -> return@mock repeatMode
            "setRepeatMode" -> repeatMode = call.getArgument(0)
            "setVolume" -> volume = call.getArgument(0)
            "getVolume" -> return@mock volume
            "getContentPosition" -> return@mock position
            "getContentDuration" -> return@mock duration
            "getContentBufferedPosition", "getBufferedPosition" -> return@mock position + buffered
            "isCommandAvailable" -> return@mock true
            "getApplicationLooper" -> return@mock Looper.getMainLooper()
            "getCurrentTimeline" -> return@mock Timeline.EMPTY
            "getCurrentTracks" -> return@mock Tracks.EMPTY
            "getVideoSize" -> return@mock VideoSize.UNKNOWN
            "getCurrentCues" -> return@mock CueGroup.EMPTY_TIME_ZERO
            "isCurrentMediaItemSeekable" -> return@mock duration != C.TIME_UNSET
        }
        RETURNS_DEFAULTS.answer(call)
    }

    fun each(call: Player.Listener.() -> Unit) = listeners.toList().forEach(call)

    /** As the real player does, it tells the listeners before it returns. */
    private fun changeSpeed(to: Float) {
        if (to == speed) return
        speed = to
        each { onPlaybackParametersChanged(PlaybackParameters(to)) }
    }

    fun ready() {
        state = Player.STATE_READY
        each { onPlaybackStateChanged(state) }
        each { onIsPlayingChanged(playWhenReady) }
    }

    fun end() {
        state = Player.STATE_ENDED
        each { onPlaybackStateChanged(state) }
    }
}

/** The real player page in the real activity, with a fake player and a fake player view. */
abstract class PageTest : AppTest() {
    private lateinit var controller: ActivityController<MainActivity>
    private lateinit var builders: MockedConstruction<ExoPlayer.Builder>
    protected val activity: MainActivity get() = controller.get()
    protected lateinit var page: PlaybackFragment
    protected val view: MyPlayerView = mock(MyPlayerView::class.java)
    protected val controls: MyPlayerControlView = mock(MyPlayerControlView::class.java)
    protected val settings: MyPlayerSettingView = mock(MyPlayerSettingView::class.java)

    /** What the buttons and the settings panel call. */
    protected lateinit var buttons: OnVideoSettingChangeListener
    protected lateinit var panel: OnPlayerSettingChange
    protected lateinit var onControls: MyPlayerView.ControllerVisibilityListener

    /** Every player the page made, the current one last. */
    protected val players = mutableListOf<FakePlayer>()
    protected val fake get() = players.last()
    protected val player get() = fake.player
    protected val state get() = page.coordinator

    /** What the page told the other screens. */
    protected val events = mutableListOf<String>()
    private val eventListener = ScreenEvents.Listener { events += it }

    @Before
    fun openApp() {
        preferences.edit().putBoolean("userAgree", true).putInt("source_ui_schema", 3)
            .putBoolean(ExtraSettings.HEAT, false).commit()
        builders = mockConstruction(
            ExoPlayer.Builder::class.java,
            withSettings().defaultAnswer(RETURNS_SELF)
        ) { builder, _ ->
            players += FakePlayer()
            `when`(builder.build()).thenReturn(players.last().player)
        }
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ScreenEvents.register(eventListener)
        `when`(network.currentUA).thenReturn("agent")
        `when`(view.appController).thenReturn(controls)
        `when`(view.settings()).thenReturn(settings)
    }

    @After
    fun closeApp() {
        builders.use {
            ScreenEvents.unregister(eventListener)
            if (activity.lifecycle.currentState == Lifecycle.State.RESUMED) home()
            controller.destroy()
        }
        Decoders.clear()
    }

    protected fun open(arguments: Bundle, useFakeView: Boolean = true) {
        page = PlaybackFragment()
        page.arguments = arguments
        activity.showScreen(page, "videoPlayer")
        idle()
        val real = checkNotNull(page.playerView)
        buttons = get(real, "videoSettings")
        onControls = get(real, "visibilityListener")
        panel = get<MyPlayerSettingView>(real, "settingView").onPlayerSettingChange
        if (useFakeView) page.playerView = view
    }

    protected fun open(video: VideoModel = video()) =
        open(Bundle().apply { putSerializable("model", video) })

    /** Opens the page and plays [info] from [position]. */
    protected fun start(info: PlayInfoModel = playInfo(), position: Long = 0) {
        open()
        state.startPosition = position
        state.onPlayInfo(info)
        fake.ready()
    }

    protected fun startLive(streams: String = """[{"url":"https://l/1"}]""") {
        open(
            json<VideoModel>(
                """{"aid":6,"title":"room","redirect_url":"https://live.bilibili.com/6"}"""
            )
        )
        state.liveStreams = json<List<LiveDUrlModel>>(streams)
        // Tests count what is asked for from here on.
        clearInvocations(network)
        page.playLive()
    }

    protected fun idle(milliseconds: Long = 0) =
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(milliseconds))

    protected fun home() = controller.pause().stop()

    protected fun comeBack() = controller.restart().start().resume()

    protected fun hide(hidden: Boolean) {
        val change = activity.supportFragmentManager.beginTransaction()
        (if (hidden) change.hide(page) else change.show(page)).commitNow()
    }

    protected fun <T : View> find(id: Int): T = page.requireView().findViewById(id)

    protected fun viewGot(method: String) = calls(view, method).map { it.single() }

    protected fun errors() = viewGot("setCustomErrorMessage")

    @Suppress("UNCHECKED_CAST")
    protected fun <T> get(target: Any, field: String): T =
        target.javaClass.getDeclaredField(field).apply { isAccessible = true }.get(target) as T
}
