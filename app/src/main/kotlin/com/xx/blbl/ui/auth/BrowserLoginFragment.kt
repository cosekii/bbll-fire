package com.xx.blbl.ui.auth

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.net.toUri
import com.franmontiel.persistentcookiejar.persistence.SharedPrefsCookiePersistor
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenEvents
import okhttp3.Cookie

private const val DESKTOP_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko)" +
        " Chrome/91.0.4472.124 Safari/537.36"

/** The last moment of the year 9999. */
private const val NEVER = 253402300799999L

/** Signs in on the website, and takes its cookies over. */
class BrowserLoginFragment :
    BaseScreenFragment(),
    MainActivity.BackHandler {
    private var web: WebView? = null
    private var signedIn = false

    override fun layoutResource() = R.layout.fragment_web

    override fun hasToolbar() = true

    @SuppressLint("SetJavaScriptEnabled") // The login page is a script.
    override fun bindScreen(view: View) {
        setScreenTitle(getString(R.string.sign_in_other_way))
        val page = WebView(view.context)
        web = page
        view.findViewById<ViewGroup>(R.id.web_container).addView(page, -1, -1)
        page.clearCache(true)
        page.settings.javaScriptEnabled = true
        page.settings.userAgentString = DESKTOP_AGENT
        page.webViewClient = object : WebViewClient() {
            override fun onPageFinished(web: WebView, url: String?) {
                val host = url?.toUri()?.host ?: return
                if (!signedIn && ".$host".endsWith(".bilibili.com")) takeCookies(url)
            }
        }
        // The cookies of the last sign-in would count as a new one.
        CookieManager.getInstance().removeAllCookies {
            web?.loadUrl("https://passport.bilibili.com/login")
        }
    }

    private fun takeCookies(url: String) {
        val cookies = CookieManager.getInstance().getCookie(url).orEmpty().split(';')
            .filter { it.indexOf('=') > 0 }
            .map {
                Cookie.Builder().name(it.substringBefore('=').trim())
                    .value(it.substringAfter('=').trim())
                    .domain("bilibili.com").path("/").httpOnly().expiresAt(NEVER).build()
            }
        SharedPrefsCookiePersistor(AppController.instance()).saveAll(cookies)
        signedIn = cookies.any { it.name == "bili_jct" }
        if (!signedIn) return
        AppController.network().loadCookie()
        ScreenEvents.post("signIn")
        hostActivity()?.goBack()
    }

    override fun handleBack(): Boolean {
        val page = web?.takeIf { !signedIn && it.canGoBack() } ?: return false
        page.goBack()
        return true
    }

    override fun releaseScreenView() {
        web?.run {
            stopLoading()
            (parent as ViewGroup).removeView(this)
            destroy()
        }
        web = null
        super.releaseScreenView()
    }
}
