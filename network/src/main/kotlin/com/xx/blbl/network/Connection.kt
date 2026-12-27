package com.xx.blbl.network

import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.zip.Inflater
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.ByteString.Companion.encodeUtf8
import okio.InflaterSource
import okio.buffer
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.converter.scalars.ScalarsConverterFactory

private const val WEBSITE = "https://www.bilibili.com"

internal fun apiService(environment: NetworkEnvironment, userAgent: () -> String): ApiService {
    val client = OkHttpClient.Builder()
        .cookieJar(environment.cookieJar())
        .addInterceptor {
            val request = it.request()
            val headers = request.newBuilder()
                .header("Origin", request.header("Origin") ?: WEBSITE)
                .header("Referer", request.header("Referer") ?: WEBSITE)
                .header("User-Agent", userAgent())
            refuseChallenge(it.proceed(headers.build()))
        }
        .addNetworkInterceptor(::unpack)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    val retrofit = Retrofit.Builder()
        .baseUrl(environment.baseUrl())
        .client(client)
        .addConverterFactory(ScalarsConverterFactory.create())
        .addConverterFactory(DanmakuSegment.Reader)
        .addConverterFactory(GsonConverterFactory.create())
    environment.callbackExecutor()?.let(retrofit::callbackExecutor)
    return retrofit.build().create(ApiService::class.java)
}

/** An answer that says it succeeded and holds nothing but a request for a check. */
private val CHALLENGE = Regex("""\{"code":0,(.*"data":\{"v_voucher":"[^"]*"\}\})\s*""")
private const val CHALLENGE_SIZE = 1000L

/** Gives a challenge the code that Bilibili uses elsewhere, or it looks like an empty result. */
private fun refuseChallenge(response: Response): Response {
    val start = response.peekBody(CHALLENGE_SIZE).string()
    val (rest) = CHALLENGE.matchEntire(start)?.destructured ?: return response
    val body = """{"code":-352,$rest""".toResponseBody(response.body?.contentType())
    return response.newBuilder().body(body).build()
}

/** Bilibili deflates the old danmaku list without being asked, and OkHttp unpacks only gzip. */
private fun unpack(chain: Interceptor.Chain): Response {
    val response = chain.proceed(chain.request())
    PlaybackLog.api(chain.request(), response)
    val body = response.body
    val deflated = listOf("Content-Encoding", "Accept-Encoding")
        .any { response.header(it)?.contains("deflate") == true }
    if (response.code != 200 || body == null) return response
    // OkHttp asks again when a kept connection breaks in here. A POST must not run twice.
    if (chain.request().method == "GET") body.source().request(Long.MAX_VALUE)
    if (!deflated) return response
    val unpacked = InflaterSource(body.source(), Inflater(true)).buffer()
    return response.newBuilder().body(unpacked.asResponseBody(body.contentType())).build()
}

internal fun <T> Call<T>.answer(callback: NetResultCallback<T>) = answer(callback) { it }

internal fun <B, T> Call<B>.answer(callback: NetResultCallback<T>, read: (B?) -> T?) = apply {
    enqueue(
        object : Callback<B> {
            override fun onResponse(call: Call<B>, response: retrofit2.Response<B>) {
                if (!response.isSuccessful) {
                    callback.onFailure(ApiFailure.fromStatus(response.code()))
                    return
                }
                val value = try {
                    read(response.body())
                } catch (e: Exception) {
                    callback.onFailure(e)
                    return
                }
                callback.onResponse(value)
            }

            override fun onFailure(call: Call<B>, error: Throwable) = callback.onFailure(error)
        }
    )
}

/** Which characters of the two keys make the key of a signature. */
private val MIXED = intArrayOf(
    46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
    27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13
)

/** Signs a query the way the website does, which it calls WBI. */
internal fun signed(query: Map<String, String>, keys: String, now: Long): Map<String, String> {
    val timed = query.mapValues { (_, value) -> value.filterNot { it in "!'()*" } } +
        ("wts" to "$now")
    val text = timed.toSortedMap().map { (name, value) -> "$name=${encoded(value)}" }
        .joinToString("&")
    val key = MIXED.map(keys::get).joinToString("")
    return timed + ("w_rid" to (text + key).encodeUtf8().md5().hex())
}

private fun encoded(value: String) =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20").replace("%7E", "~")
