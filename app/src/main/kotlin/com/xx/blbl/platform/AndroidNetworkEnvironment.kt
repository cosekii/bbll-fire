package com.xx.blbl.platform

import android.content.Context
import androidx.core.content.edit
import com.franmontiel.persistentcookiejar.PersistentCookieJar
import com.franmontiel.persistentcookiejar.cache.SetCookieCache
import com.franmontiel.persistentcookiejar.persistence.SharedPrefsCookiePersistor
import com.xx.blbl.network.NetworkEnvironment

private const val BASE_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko)" +
        " Chrome/116.0.0.0 Safari/537.36"

/** Keeps the cookies and the user agent of the app. */
class AndroidNetworkEnvironment(context: Context) : NetworkEnvironment {
    private val preferences = context.getSharedPreferences("BLBL", 0)
    private val stored = SharedPrefsCookiePersistor(context)
    private val cache = SetCookieCache()
    private val jar = PersistentCookieJar(cache, stored)

    init {
        if (preferences.getString("currentUA", "").isNullOrEmpty()) refreshUserAgent()
    }

    override fun cookieStore() = NetworkEnvironment.CookieStore { stored.loadAll() }

    override fun cookieJar() = jar

    override fun userAgent() = preferences.getString("currentUA", null) ?: BASE_AGENT

    override fun refreshUserAgent(): String {
        val chrome = (120..133).random()
        val mac = "${(12..15).random()}_${(1..7).random()})"
        val agent = BASE_AGENT + listOf(
            "$mac AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chrome.0.0.0 Safari/537.36",
            "$mac AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15",
            "$chrome.0.0.0 Safari/537.36 Edg/$chrome.0.0.0",
            "$chrome.0.0.0 Safari/537.36"
        ).random()
        preferences.edit { putString("currentUA", agent) }
        return agent
    }

    override fun reloadCookies() = cache.addAll(stored.loadAll())

    fun clearCookies() = jar.clear()
}
