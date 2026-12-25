package com.xx.blbl.platform

import android.app.ActivityManager
import android.os.Build
import android.os.Looper
import android.provider.Settings
import android.webkit.WebView
import android.widget.Toast
import com.bumptech.glide.Glide
import com.bumptech.glide.GlideBuilder
import com.bumptech.glide.load.engine.bitmap_recycle.LruBitmapPool
import com.bumptech.glide.load.engine.cache.LruResourceCache
import com.xx.blbl.AppController
import com.xx.blbl.FakeWeb
import com.xx.blbl.R
import com.xx.blbl.playback.AppTest
import com.xx.blbl.state.AppState
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.verify
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

/** The state, the settings and the storage of the app. */
class AppStateTest : AppTest() {
    private val looks = arrayOf(
        Look.BACKGROUND,
        Look.FONT,
        Look.FOCUS,
        Look.ACCENT,
        Look.RADIUS,
        Look.REDUCE_MOTION
    )

    @After
    fun plainLook() {
        preferences.edit().apply { looks.forEach(::remove) }.commit()
        speed(1f)
        Look.apply(app)
    }

    private fun speed(scale: Float) = Settings.Global.putFloat(
        app.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        scale
    )

    @Test
    fun startsWithDefaults() {
        val state = AppState()
        assertFalse(state.signedIn || state.premiumMember)
        assertFalse(state.showVideoDetails || state.simpleRemoteKeys)
        assertEquals(listOf("", "", ""), listOf(state.avatar, state.nickname, state.vipLabel))
        assertEquals(listOf(1920, 1080, 0, 1, 0), state.numbers())
    }

    private fun AppState.numbers() =
        listOf(displayWidth, displayHeight, continuationMode, imageQuality, userLevel)

    @Test
    fun forgetsTheAccountOnly() {
        preferences.edit().putString("avatar", "a").putString("nickname", "n")
            .putLong("user_mid", 5).putInt("user_level", 6).putString("user_vip", "v")
            .putFloat("coinMoney", 1.5f).putLong("defaultFavoriteId", 7)
            .putInt("continuationPlayType", 2).putInt("imageQualityLevel", 3)
            .putBoolean("showVideoDetail", true).putBoolean("simpleKeyPress", true)
            .putString("cookies", "c").commit()
        val state = AppState()
        assertTrue(state.signedIn && state.showVideoDetails && state.simpleRemoteKeys)
        assertEquals(listOf("a", "n", "v"), listOf(state.avatar, state.nickname, state.vipLabel))
        assertEquals(listOf(1920, 1080, 2, 3, 6), state.numbers())
        assertEquals(listOf(5L, 7L), listOf(state.userId, state.defaultFavoriteId))
        assertEquals(1.5f, state.coinBalance)

        state.premiumMember = true
        state.cache.b("historyCacheList", "private")
        state.cache.b("other", "public")
        state.clearAccount()
        assertFalse(state.signedIn || state.premiumMember)
        assertEquals(listOf("", "", ""), listOf(state.avatar, state.nickname, state.vipLabel))
        assertEquals(listOf(1920, 1080, 2, 3, 0), state.numbers())
        assertEquals(listOf(0L, 7L), listOf(state.userId, state.defaultFavoriteId))
        assertEquals(0f, state.coinBalance)
        assertNull(state.cache.a("historyCacheList"))
        assertEquals("public", state.cache.a("other"))
        assertFalse("cookies" in preferences)
        assertFalse(AppState().signedIn)

        state.cache.b("historyCacheList", "signed out")
        state.clearAccount()
        assertEquals("signed out", state.cache.a("historyCacheList"))
        state.cache.clear()
        assertNull(state.cache.a("other"))
    }

    @Test
    fun appliesTheChosenLook() {
        val theme = { id: Int ->
            android.util.TypedValue().also { app.theme.resolveAttribute(id, it, true) }.data
        }
        memory(2000)
        Look.apply(app)
        val plain = listOf(Look.background, Look.focus, Look.radius)
        assertEquals(listOf(0, Look.SHADOW, Look.px(18)), plain)
        val accent = theme(R.attr.colorAccent)
        preferences.edit().putInt(Look.BACKGROUND, 1).putInt(Look.FOCUS, Look.OUTLINE)
            .putInt(Look.RADIUS, 99).putInt(Look.ACCENT, 1).putInt(Look.FONT, 1)
            .putInt(Look.REDUCE_MOTION, 1).commit()
        Look.apply(app)
        val chosen = listOf(Look.background, Look.focus, Look.radius)
        assertEquals(listOf(1, Look.OUTLINE, Look.px(30)), chosen)
        assertNotSame(accent, theme(R.attr.colorAccent))
        assertEquals(0, TvMotion.duration(100))
        assertEquals(preferences, Look.prefs(app))
        preferences.edit().putInt(Look.RADIUS, -5).commit()
        Look.apply(app)
        assertEquals(Look.px(18), Look.radius)
    }

    private fun memory(megabytes: Long) =
        shadowOf(app.getSystemService(ActivityManager::class.java))
            .setMemoryInfo(ActivityManager.MemoryInfo().apply { totalMem = megabytes shl 20 })

    @Test
    fun smallSticksStartWithoutArtwork() {
        memory(1300)
        Look.apply(app)
        assertEquals(0, Look.background)
        memory(1299)
        Look.apply(app)
        assertEquals(Look.NO_ARTWORK, Look.background)
        preferences.edit().putInt(Look.BACKGROUND, 0).commit()
        Look.apply(app)
        assertEquals(0, Look.background)
    }

    @Test
    fun keepsAnimationsAtTheirLength() {
        val lengths = mapOf(1f to 100L, .5f to 200L, 0f to 100L, 2f to 100L)
        lengths.forEach { (scale, length) ->
            speed(scale)
            Look.apply(app)
            assertEquals(length, TvMotion.duration(100))
        }
    }

    @Test
    fun showsOneToast() {
        val first = Toasts.makeText(app, "one", Toast.LENGTH_LONG)
        first.show()
        val second = Toasts.makeText(app, R.string.net_error, Toast.LENGTH_SHORT)
        assertSame(first, second)
        assertEquals(Toast.LENGTH_SHORT, second.duration)
        UiSupport.toast(app, "three")
        assertEquals("three", lastToast())
        UiSupport.toast(app, null)
        assertEquals("", lastToast())
        Toasts.cancel()
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 29)
        try {
            assertNotSame(first, Toasts.makeText(app, "four", Toast.LENGTH_SHORT))
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 34)
        }
    }

    private fun waitFor(what: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!what()) {
            check(System.nanoTime() < end) { "nothing happened" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(2)
        }
    }

    @Test
    fun clearsTheCachesOverTheLimit() {
        val file = File(app.cacheDir, "deep/file")
        val web = File(app.applicationInfo.dataDir, "app_webview/file")
        listOf(file, web).forEach { it.parentFile?.mkdirs() }
        val before = CacheMaintenance.size(app)
        file.writeBytes(ByteArray(1 shl 20))
        web.writeBytes(ByteArray(10))
        assertEquals(before + (1 shl 20) + 10, CacheMaintenance.size(app))

        val cache = AppController.state().cache

        fun cached() = cache.a("key") != null
        cache.b("key", "value")

        fun limit(megabytes: Int) {
            preferences.edit().putInt("cacheLimit", megabytes).commit()
            CacheMaintenance.enforceLimit(app)
        }
        limit(0)
        limit(500)
        limit(1)
        waitFor { !cached() }
        cache.b("key", "value")
        var done = false
        CacheMaintenance.clear(app) { done = true }
        waitFor { done }
        assertFalse(cached())
        file.delete()
        web.delete()
    }

    @Test
    fun clearsWithoutAWebView() {
        var done = false
        val broken = mockConstruction(WebView::class.java) { _, _ -> error("no provider") }
        broken.use {
            CacheMaintenance.clear(app) { done = true }
            waitFor { done }
        }
    }

    @Test
    fun keepsImagesSmall() {
        val builder = mock(GlideBuilder::class.java)
        ImageCachePolicy().applyOptions(app, builder)
        val manager = app.getSystemService(ActivityManager::class.java)
        shadowOf(manager).setIsLowRamDevice(true)
        shadowOf(manager).setMemoryClass(256)
        ImageCachePolicy().applyOptions(app, builder)
        shadowOf(manager).setIsLowRamDevice(false)
        ImageCachePolicy().applyOptions(app, builder)
        val memory = calls(builder, "setMemoryCache").map { (it[0] as LruResourceCache).maxSize }
        val pool = calls(builder, "setBitmapPool").map { (it[0] as LruBitmapPool).maxSize }
        assertEquals(listOf(4L, 8L, 12L).map { it shl 20 }, memory)
        assertEquals(listOf(4L, 2L, 4L).map { it shl 20 }, pool)
        ImageCachePolicy().registerComponents(app, mock(Glide::class.java), mock())
    }

    private val address = "https://api.bilibili.com/x".toHttpUrl()

    private fun cookie(name: String) = Cookie.Builder().name(name).value("v").domain("bilibili.com")
        .expiresAt(Long.MAX_VALUE).build()

    @Test
    fun keepsCookies() {
        val environment = AndroidNetworkEnvironment(app)

        fun stored() = environment.cookieStore().loadAll().map { it.name }
        environment.cookieJar().saveFromResponse(address, listOf(cookie("a")))
        assertEquals(listOf("a"), stored())
        val other = AndroidNetworkEnvironment(app)
        other.cookieJar().saveFromResponse(address, listOf(cookie("b")))

        fun sent() = environment.cookieJar().loadForRequest(address).map { it.name }.sorted()
        assertEquals(listOf("a"), sent())
        environment.reloadCookies()
        assertEquals(listOf("a", "b"), sent())
        environment.clearCookies()
        assertEquals(emptyList<String>(), sent() + stored())
    }

    @Test
    fun looksLikeABrowser() {
        val kotlin = AndroidNetworkEnvironment::class.java.isAnnotationPresent(Metadata::class.java)
        assumeTrue("the Java version sends an agent that no browser has", kotlin)
        preferences.edit().remove("currentUA").commit()
        val environment = AndroidNetworkEnvironment(app)
        val first = environment.userAgent()
        assertEquals(first, preferences.getString("currentUA", ""))
        assertEquals(first, AndroidNetworkEnvironment(app).userAgent())
        val agents = List(200) { environment.refreshUserAgent() }
        assertEquals(agents.last(), environment.userAgent())
        val base =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko)" +
                " Chrome/116.0.0.0 Safari/537.36"
        val versions = (120..133).map { base.replace("116", "$it") }
        assertEquals(versions.toSet(), agents.toSet())
        preferences.edit().putString("currentUA", base + "13_4) AppleWebKit/537.36").commit()
        assertTrue(AndroidNetworkEnvironment(app).userAgent() in versions)
        preferences.edit().remove("currentUA").commit()
        assertEquals(base, environment.userAgent())
    }

    @Test
    fun asksPublicPagesWithoutTheAccount() {
        val packed = ByteArrayOutputStream().also { out ->
            DeflaterOutputStream(out, Deflater(9, true)).use { it.write("弹幕".toByteArray()) }
        }
        val api = "https://api.bilibili.com/list"
        val other = "https://example.com/big"
        FakeWeb.serve(
            api to FakeWeb.Page(packed.toByteArray(), mapOf("Content-Encoding" to "deflate")),
            other to FakeWeb.Page(ByteArray(9 shl 20) { 'a'.code.toByte() })
        )
        assertEquals("弹幕", PublicHttp.get(api))
        assertEquals(8 shl 20, PublicHttp.get(other).length)
        val (first, second) = FakeWeb.requests
        assertEquals("https://www.bilibili.com/", first.getRequestProperty("Referer"))
        assertEquals(setOf("User-Agent"), second.requestProperties.keys)
        assertEquals("Mozilla/5.0", second.getRequestProperty("User-Agent"))
        assertTrue(first.closed && second.closed)
        assertThrows(java.io.IOException::class.java) { PublicHttp.get("https://gone/") }
    }

    @Test
    fun providesTheApp() {
        assertSame(app, ApplicationAccessor().application())
        val services = (6..21).filter { it <= 11 || it in listOf(18, 20, 21) }
            .groupBy({ AppServiceProvider(this, it).invoke() }, { it })
        assertEquals(listOf(18, 20), services[network])
        assertEquals(listOf(6, 7, 8, 9, 10, 11, 21), services[AppController.state()])
    }
}
