package com.xx.blbl.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.xx.blbl.AppController
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.NetworkManager
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.mockito.Mockito.RETURNS_DEFAULTS
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * The playback state between a fake network and a fake player page. Tests answer requests and look
 * at what the page is told.
 */
abstract class PlaybackTest : AppTest() {
    protected val page: PlaybackFragment = mock(PlaybackFragment::class.java) {
        if (it.method.name == "getString") {
            app.getString(it.getArgument(0))
        } else {
            RETURNS_DEFAULTS.answer(it)
        }
    }
    protected val playerView: MyPlayerView = mock(MyPlayerView::class.java)
    protected lateinit var state: PlaybackCoordinator

    @Before
    fun openPage() {
        `when`(page.isOpen).thenReturn(true)
        `when`(page.requireContext()).thenReturn(app)
        page.playerView = playerView
        put(page, "playbackHandler", Handler(Looper.getMainLooper()))
        state = PlaybackCoordinator(page)
        put(page, "coordinator", state)
        state.context = app
    }

    /** Arguments of every call the page got of [method]. */
    protected fun shown(method: String): List<List<Any?>> = calls(page, method)

    protected val playing get() = checkNotNull(state.video)

    protected fun play(video: VideoModel) {
        state.video = video
        state.loadVideoDetails()
    }
}
