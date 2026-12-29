package com.xx.blbl.playback

import android.app.Activity
import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.xx.blbl.AppController
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.NetworkManager
import com.xx.blbl.platform.ImageCachePolicy
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.mockito.Mockito.RETURNS_DEFAULTS
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import retrofit2.Call

/** The application with a fake network. Tests answer the requests. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
abstract class AppTest {
    protected val app: AppController = RuntimeEnvironment.getApplication() as AppController

    /** Every request that the app sends. */
    protected val request: Call<*> = mock(Call::class.java)
    protected val network: NetworkManager = mock(NetworkManager::class.java) {
        when {
            it.method.returnType == Call::class.java -> request
            it.method.name == "getCurrentUA" -> "test"
            else -> RETURNS_DEFAULTS.answer(it)
        }
    }

    @Before
    fun useFakeNetwork() {
        put(app, "network", network)
        ImageCachePolicy.hosts = emptyList()
    }

    @After
    fun removeDecoders() = Decoders.clear()

    protected val preferences get() = app.getSharedPreferences("BLBL", Context.MODE_PRIVATE)

    /** Arguments of every call of [method], the callback last. A request is answered once. */
    protected fun asked(method: String): List<List<Any?>> = calls(network, method)

    protected fun calls(mock: Any, method: String): List<List<Any?>> =
        mockingDetails(mock).invocations.filter { it.method.name == method }
            .map { it.arguments.toList() }

    @Suppress("UNCHECKED_CAST")
    protected fun callback(method: String) = asked(method).last().last() as NetResultCallback<Any?>

    protected fun answer(method: String, value: Any?) = callback(method).onResponse(value)

    protected fun fail(method: String, error: Throwable) = callback(method).onFailure(error)

    protected fun lastToast(): String? = ShadowToast.getTextOfLatestToast()

    /** Presses the back key. */
    @Suppress("DEPRECATION")
    protected fun Activity.back() = onBackPressed()

    protected fun text(id: Int): String = app.getString(id)

    protected fun video(aid: Long = 1, cid: Long = 11, more: String = ""): VideoModel =
        json("""{"aid":$aid,"bvid":"BV$aid","cid":$cid,"title":"video $aid"$more}""")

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
        Gson().fromJson(text, object : TypeToken<T>() {}.type) // allow: tests are not shrunk
}
