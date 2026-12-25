package com.xx.blbl.network

import java.util.concurrent.Executor
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import retrofit2.Retrofit

/** What the app gives the network code, without Android. */
class TestEnvironment(
    var cookies: List<Cookie> = listOf(cookie("SESSDATA", "session"), cookie("bili_jct", "csrf")),
    private val address: String = "https://api.bilibili.com/"
) : NetworkEnvironment {
    val saved = mutableListOf<Cookie>()
    var reloads = 0
    private var agent = "agent"

    override fun cookieStore() = NetworkEnvironment.CookieStore { cookies }

    override fun cookieJar() = object : CookieJar {
        override fun loadForRequest(url: HttpUrl) = cookies

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            saved += cookies
        }
    }

    override fun userAgent() = agent

    override fun refreshUserAgent(): String {
        agent = "new agent"
        return agent
    }

    override fun reloadCookies() {
        reloads++
    }

    override fun baseUrl() = address

    override fun callbackExecutor() = Executor { it.run() }

    companion object {
        fun cookie(name: String, value: String) =
            Cookie.Builder().domain("localhost").name(name).value(value).build()
    }
}

/** Answers every request of this object without a connection. */
fun NetworkManager.answerWith(answer: (Request) -> Response) {
    val service = generateSequence<Class<*>>(javaClass) { it.superclass }
        .flatMap { fields(this, it) }.filterIsInstance<java.lang.reflect.Proxy>().single()
    val handler = java.lang.reflect.Proxy.getInvocationHandler(service)
    val retrofit = fields(handler).filterIsInstance<Retrofit>().single()
    val client = (retrofit.callFactory() as OkHttpClient).newBuilder()
        .apply { interceptors().add(0) { answer(it.request()) } }.build()

    fun field(name: String) =
        Retrofit::class.java.getDeclaredField(name).apply { isAccessible = true }
    field("callFactory")[retrofit] = client
    // Retrofit remembers the client of each function that was used before.
    (field("serviceMethodCache")[retrofit] as MutableMap<*, *>).clear()
}

private fun fields(owner: Any, type: Class<*> = owner.javaClass) = type.declaredFields.map {
    it.isAccessible = true
    it[owner]
}
