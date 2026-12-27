package com.xx.blbl.platform

import android.content.Context
import androidx.core.content.edit
import com.franmontiel.persistentcookiejar.PersistentCookieJar
import com.franmontiel.persistentcookiejar.cache.SetCookieCache
import com.franmontiel.persistentcookiejar.persistence.SharedPrefsCookiePersistor
import com.xx.blbl.network.NetworkEnvironment
import okhttp3.Cookie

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
        // Versions up to 0.3.8 saved two agents glued together, which no browser sends.
        if (userAgent().length != BASE_AGENT.length || !preferences.contains("currentUA")) {
            refreshUserAgent()
        }
    }

    override fun cookieStore() = NetworkEnvironment.CookieStore { stored.loadAll() }

    override fun cookieJar() = jar

    override fun userAgent() = preferences.getString("currentUA", null) ?: BASE_AGENT

    override fun refreshUserAgent(): String {
        val agent = BASE_AGENT.replace("Chrome/116", "Chrome/${(120..133).random()}")
        preferences.edit { putString("currentUA", agent) }
        return agent
    }

    override fun reloadCookies() = cache.addAll(stored.loadAll())

    fun clearCookies() = jar.clear()

    fun useCookies(cookies: List<Cookie>) {
        stored.saveAll(cookies)
        reloadCookies()
    }
}
