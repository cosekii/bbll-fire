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
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * The playback state between a fake network and a fake player page. Tests answer requests and look
 * at what the page is told, so they run unchanged against the Java and the Kotlin version.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
abstract class PlaybackTest {
    protected val app: AppController = RuntimeEnvironment.getApplication() as AppController
    protected val network: NetworkManager = mock(NetworkManager::class.java)
    protected val page: PlaybackFragment = mock(PlaybackFragment::class.java)
    protected val playerView: MyPlayerView = mock(MyPlayerView::class.java)
    protected lateinit var state: PlaybackCoordinator

    @Before
    fun openPage() {
        put(app, "network", network)
        `when`(page.q()).thenReturn(true)
        `when`(page.requireContext()).thenReturn(app)
        `when`(page.n(org.mockito.ArgumentMatchers.anyInt())).thenAnswer {
            app.getString(it.getArgument(0))
        }
        page.playerView = playerView
        put(page, "playbackHandler", Handler(Looper.getMainLooper()))
        state = PlaybackCoordinator(page)
        put(page, "coordinator", state)
        state.context = app
    }

    @After
    fun removeDecoders() = Decoders.clear()

    protected val preferences get() = app.getSharedPreferences("BLBL", Context.MODE_PRIVATE)

    /** Arguments of every call of [method], the callback last. */
    protected fun asked(method: String): List<List<Any?>> = calls(network, method)

    /** Arguments of every call the page got of [method]. */
    protected fun shown(method: String): List<List<Any?>> = calls(page, method)

    protected fun calls(mock: Any, method: String): List<List<Any?>> =
        mockingDetails(mock).invocations.filter { it.method.name == method }
            .map { it.arguments.toList() }

    @Suppress("UNCHECKED_CAST")
    protected fun callback(method: String) = asked(method).last().last() as NetResultCallback<Any?>

    protected fun answer(method: String, value: Any?) = callback(method).onResponse(value)

    protected fun fail(method: String, error: Throwable) = callback(method).onFailure(error)

    protected fun lastToast(): String? = ShadowToast.getTextOfLatestToast()

    protected fun text(id: Int): String = app.getString(id)

    protected fun video(aid: Long = 1, cid: Long = 11, more: String = ""): VideoModel =
        json("""{"aid":$aid,"bvid":"BV$aid","cid":$cid,"title":"video $aid"$more}""")

    protected val playing get() = checkNotNull(state.video)

    protected fun play(video: VideoModel) {
        state.video = video
        state.loadVideoDetails()
    }

    /** The answer for a plain video, with [video] and [audio] made by [track]. */
    protected fun playInfo(
        video: List<String> = listOf(track(80, "avc1.640032", "https://v/avc")),
        audio: List<String> = listOf(track(30280, "mp4a.40.2", "https://a/192")),
        quality: Int = 80,
        dash: String = "",
        more: String = ""
    ): PlayInfoModel = json(
        """{"quality":$quality,"timelength":600000$more,
        "dash":{"video":$video,"audio":$audio$dash}}"""
    )

    protected fun track(id: Int, codecs: String, vararg urls: String): String {
        val backup = urls.drop(1).map { "\"$it\"" }
        return """{"id":$id,"codecs":"$codecs","base_url":"${urls[0]}","backup_url":$backup}"""
    }

    protected fun put(target: Any, field: String, value: Any) {
        val owner = generateSequence<Class<*>>(target.javaClass) { it.superclass }
            .first { type -> type.declaredFields.any { it.name == field } }
        owner.getDeclaredField(field).apply { isAccessible = true }.set(target, value)
    }

    protected inline fun <reified T> json(text: String): T =
        Gson().fromJson(text, object : TypeToken<T>() {}.type)
}
