package com.xx.blbl.ui

import android.view.View
import android.webkit.CookieManager
import android.webkit.WebView
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.drawable.toBitmap
import com.franmontiel.persistentcookiejar.persistence.SharedPrefsCookiePersistor
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.xx.blbl.R
import com.xx.blbl.model.user.ScanQrModel
import com.xx.blbl.model.user.SignInResultModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.auth.BrowserLoginFragment
import com.xx.blbl.ui.auth.QrLoginFragment
import com.xx.blbl.ui.screen.ScreenEvents
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** Signing in with the phone app, or on the website. */
class LoginTest : ScreenTest() {
    private val events = ArrayList<String>()
    private val listener = ScreenEvents.Listener { events += it }

    @Before
    fun listen() = ScreenEvents.register(listener)

    @After
    fun stopListening() {
        ScreenEvents.unregister(listener)
        CookieManager.getInstance().removeAllCookies(null)
        SharedPrefsCookiePersistor(app).clear()
    }

    private fun code(key: String, url: String = "https://sign.in/$key"): BaseResponse<ScanQrModel> =
        json("""{"code":0,"data":{"url":"$url","qrcode_key":"$key"}}""")

    private fun state(code: Int, message: String): BaseResponse<SignInResultModel> =
        json("""{"code":0,"data":{"code":$code,"message":"$message"}}""")

    private fun QrLoginFragment.message() =
        requireView().findViewById<TextView>(R.id.text_result).text.toString()

    private fun QrLoginFragment.waits() =
        requireView().findViewById<View>(R.id.progressBar).visibility == View.VISIBLE

    private fun QrLoginFragment.check() {
        requireView().findViewById<View>(R.id.button_check_result).performClick()
    }

    private fun QrLoginFragment.picture() =
        requireView().findViewById<ImageView>(R.id.imageView).drawable?.toBitmap()

    private fun checked() = asked(CHECK).size

    private fun showCode(): QrLoginFragment {
        val page = show(QrLoginFragment())
        answer(CODE, code("k1"))
        waitFor("shows the code") { page.picture() != null }
        return page
    }

    @Test
    fun showsACodeForThePhone() {
        val page = show(QrLoginFragment())
        assertTrue(page.requireView().findViewById<View>(R.id.button_check_result).isFocused)
        assertTrue(page.waits())
        answer(CODE, code("k1"))
        waitFor("shows the code") { !page.waits() }
        val picture = checkNotNull(page.picture())
        val pixels = IntArray(500 * 500)
        picture.getPixels(pixels, 0, 500, 0, 0, 500, 500)
        val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(500, 500, pixels)))
        assertEquals("https://sign.in/k1", QRCodeReader().decode(image).text)
    }

    @Test
    fun asksUntilThePhoneHasAgreed() {
        val page = showCode()
        idle(1500)
        assertEquals("k1", asked(CHECK).single().first())
        idle(5000)
        assertEquals("not before the answer", 1, checked())
        answer(CHECK, state(86101, "未扫码"))
        assertEquals("", page.message())
        idle(1600)
        assertEquals(2, checked())
        fail(CHECK, IOException("no"))
        assertEquals(text(R.string.no_connection), page.message())
        idle(1600)
        assertEquals(3, checked())
        assertFalse("signIn" in events)
        answer(CHECK, state(0, ""))
        idle(5000)
        assertTrue("signIn" in events)
        assertFalse(page.isAdded)
        assertEquals(3, checked())
    }

    @Test
    fun theButtonSaysHowFarItIs() {
        val page = showCode()
        page.check()
        assertEquals(1, checked())
        answer(CHECK, state(86090, "已扫码未确认"))
        assertEquals("已扫码未确认", page.message())
    }

    @Test
    fun anExpiredCodeIsReplaced() {
        val page = showCode()
        idle(1600)
        answer(CHECK, state(86038, "已失效"))
        assertEquals(2, asked(CODE).size)
        assertTrue(page.waits())
        answer(CODE, code("k2"))
        idle(1600)
        assertEquals("k2", asked(CHECK).last().first())
    }

    @Test
    fun saysWhyThereIsNoCode() {
        val page = show(QrLoginFragment())
        fail(CODE, IOException("no"))
        assertEquals(text(R.string.no_connection), page.message())
        assertFalse(page.waits())
        idle(5000)
        assertEquals(0, checked())
        page.check()
        assertEquals("asks for another", 2, asked(CODE).size)
        assertEquals("", page.message())
        answer(CODE, json<BaseResponse<ScanQrModel>>("""{"code":-1,"message":"busy"}"""))
        assertEquals("busy", page.message())
        assertFalse(page.waits())
        page.reloadContent()
        assertEquals(3, asked(CODE).size)
    }

    @Test
    fun anOldAnswerChangesNothing() {
        val page = showCode()
        idle(1600)
        val old = callback(CHECK)
        page.reloadContent()
        old.onResponse(state(0, ""))
        old.onFailure(IOException("no"))
        assertTrue(page.isAdded)
        assertEquals("", page.message())
        val late = callback(CODE)
        activity.back()
        late.onResponse(code("k3"))
        late.onFailure(IOException("no"))
        idle(5000)
        assertEquals(1, checked())
    }

    private fun browser(): Pair<BrowserLoginFragment, WebView> {
        val page = show(BrowserLoginFragment())
        val frame = page.requireView().findViewById<android.view.ViewGroup>(R.id.web_container)
        return page to frame.getChildAt(0) as WebView
    }

    @Test
    fun theOtherWayIsTheWebsite() {
        val page = show(QrLoginFragment())
        page.requireView().findViewById<View>(R.id.button_other_way_login).performClick()
        idle()
        assertFalse(page.isAdded)
        val pages = activity.supportFragmentManager
        assertTrue(pages.findFragmentByTag("otherWayLogin") is BrowserLoginFragment)
        assertEquals(1, pages.backStackEntryCount)
    }

    @Suppress("DEPRECATION")
    @Test
    fun opensTheWebsiteAsADesktopBrowser() {
        val (page, web) = browser()
        assertEquals("https://passport.bilibili.com/login", shadowOf(web).lastLoadedUrl)
        assertTrue(web.settings.javaScriptEnabled)
        assertTrue("Windows NT 10.0" in web.settings.userAgentString)
        shadowOf(web).setCanGoBack(true)
        activity.back()
        assertEquals(1, shadowOf(web).goBackInvocations)
        assertTrue(page.isAdded)
        shadowOf(web).setCanGoBack(false)
        activity.back()
        idle()
        assertFalse(page.isAdded)
        assertTrue(shadowOf(web).wasDestroyCalled())
    }

    private fun saved() = SharedPrefsCookiePersistor(app).loadAll().associateBy { it.name }

    @Test
    fun takesTheCookiesOfTheWebsite() {
        val (page, web) = browser()
        val cookies = CookieManager.getInstance()
        val home = "https://www.bilibili.com/"
        val client = shadowOf(web).webViewClient
        client.onPageFinished(web, home)
        client.onPageFinished(web, null)
        assertTrue(saved().isEmpty())
        cookies.setCookie(home, "buvid3=b")
        client.onPageFinished(web, home)
        assertEquals(setOf("buvid3"), saved().keys)
        assertTrue("not signed in yet", page.isAdded)
        cookies.setCookie(home, "bili_jct=c=d")
        cookies.setCookie("https://notbilibili.com/", "bili_jct=x")
        client.onPageFinished(web, "https://notbilibili.com/")
        assertTrue(page.isAdded)
        client.onPageFinished(web, home)
        idle()
        assertFalse(page.isAdded)
        assertEquals(1, asked("loadCookie").size)
        assertEquals(listOf("signIn"), events.filter { it == "signIn" })
        val token = checkNotNull(saved()["bili_jct"])
        assertEquals("c=d", token.value)
        assertEquals("bilibili.com" to "/", token.domain to token.path)
        assertTrue(token.httpOnly)
        assertTrue(token.persistent)
        client.onPageFinished(web, home)
        assertEquals(1, asked("loadCookie").size)
    }

    @Suppress("DEPRECATION")
    @Test
    fun closesAfterSigningInDespiteTheHistoryOfTheWebsite() {
        val (page, web) = browser()
        val home = "https://www.bilibili.com/"
        shadowOf(web).setCanGoBack(true)
        CookieManager.getInstance().setCookie(home, "bili_jct=c")
        shadowOf(web).webViewClient.onPageFinished(web, home)
        idle()
        assertEquals(0, shadowOf(web).goBackInvocations)
        assertFalse(page.isAdded)
    }

    @Test
    fun theLastSignInOnTheWebsiteDoesNotCount() {
        val login = "https://passport.bilibili.com/login"
        CookieManager.getInstance().setCookie(login, "bili_jct=old")
        val (page, web) = browser()
        assertEquals(login, shadowOf(web).lastLoadedUrl)
        shadowOf(web).webViewClient.onPageFinished(web, login)
        idle()
        assertTrue(page.isAdded)
        assertFalse("signIn" in events)
        assertTrue(saved().isEmpty())
    }

    private companion object {
        const val CODE = "getQRLoginInfo"
        const val CHECK = "checkSignInResult"
    }
}
