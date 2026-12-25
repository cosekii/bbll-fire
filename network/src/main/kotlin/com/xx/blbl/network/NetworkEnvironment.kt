package com.xx.blbl.network

import java.util.concurrent.Executor
import okhttp3.Cookie
import okhttp3.CookieJar

/** What the requests need from Android, or from a test. */
interface NetworkEnvironment {
    fun interface CookieStore {
        fun loadAll(): List<Cookie>
    }

    fun cookieStore(): CookieStore

    fun cookieJar(): CookieJar

    fun userAgent(): String

    fun refreshUserAgent(): String

    fun reloadCookies()

    fun baseUrl() = "https://api.bilibili.com/"

    /** Runs the callbacks. Null means the main thread. */
    fun callbackExecutor(): Executor? = null

    companion object {
        /** Does nothing. The Java class AppController calls it. */
        @JvmStatic
        fun installDefault(@Suppress("UNUSED_PARAMETER") environment: NetworkEnvironment) = Unit
    }
}
