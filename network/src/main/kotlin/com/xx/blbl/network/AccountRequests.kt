package com.xx.blbl.network

import com.xx.blbl.model.WbiImage
import com.xx.blbl.model.common.CollectionResultModel
import com.xx.blbl.model.common.GiveCoinResultModel
import com.xx.blbl.model.common.TripleActionResultModel
import com.xx.blbl.model.series.FollowSeriesResult
import com.xx.blbl.model.user.SignOutModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Call

/** The state of the connection, and the requests that change something in the account. */
abstract class AccountRequests internal constructor(private val environment: NetworkEnvironment) {
    var currentUA = environment.userAgent()
        private set
    internal val api = apiService(environment) { currentUA }
    private var imageKey = ""
    private var subKey = ""

    /** Changes the keys that sign requests. Keeps the old key if Bilibili sent none. */
    fun setWbiInfo(image: WbiImage) {
        fun key(url: String?) = url.orEmpty().substringAfter("wbi/", "").substringBefore('.')
        key(image.img_url).ifEmpty { null }?.let { imageKey = it }
        key(image.sub_url).ifEmpty { null }?.let { subKey = it }
    }

    /** Leaves out what is null. Requests without a signature still work for some time. */
    internal fun signed(vararg query: Pair<String, Any?>): Map<String, String> {
        val known = query.mapNotNull { (name, value) -> value?.let { name to "$it" } }.toMap()
        if (imageKey.isEmpty() || subKey.isEmpty()) return known
        return signed(known, imageKey + subKey, System.currentTimeMillis() / 1000)
    }

    private fun form(vararg fields: Pair<String, Any?>) = FormBody.Builder().apply {
        for ((name, value) in fields) if (value != null) add(name, "$value")
    }.build()

    /** Asks with the token that Bilibili wants for every change: empty if there is no account. */
    private inline fun <T> withToken(
        callback: NetResultCallback<T>,
        request: (String) -> Call<T>
    ): Call<T>? {
        val cookies = environment.cookieStore().loadAll()
        if (cookies.isEmpty()) return callback.refuse(Throwable("No cookies"))
        val token = cookies.lastOrNull { it.name == "bili_jct" }?.value.orEmpty()
        return request(token).answer(callback)
    }

    internal fun NetResultCallback<*>.refuse(error: Throwable): Nothing? {
        onFailure(error)
        return null
    }

    /** Visits the website, which sets the cookies of a new visitor. */
    fun getMainPage() {
        api.getMainPage().answer(Ignored())
    }

    /** Live has a server of its own. From overseas a new connection takes half a second. */
    fun connectLive() {
        api.connectLive().answer(Ignored())
    }

    private class Ignored<T> : NetResultCallback<T> {
        override fun onFailure(error: Throwable?) = Unit

        override fun onResponse(value: T?) = Unit
    }

    fun loadCookie() = environment.reloadCookies()

    fun refreshUA() {
        currentUA = environment.refreshUserAgent()
    }

    fun cancelFollowSeries(season: Long, callback: SeriesAnswer<FollowSeriesResult>) =
        withToken(callback) { api.cancelFollowSeries(form("season_id" to season, "csrf" to it)) }

    fun followSeries(season: Long, callback: SeriesAnswer<FollowSeriesResult>) =
        withToken(callback) { api.followSeries(form("season_id" to season, "csrf" to it)) }

    /** Adds the video to the folder, or removes it. */
    fun collection(
        aid: Long,
        add: Boolean,
        folder: String,
        callback: Answer<CollectionResultModel>
    ) = withToken(callback) {
        api.collection(
            form(
                "rid" to aid,
                "type" to 2,
                "csrf" to it,
                "platform" to "web",
                "eab_x" to 1,
                "gaia_source" to "web_normal",
                "ga" to 1,
                (if (add) "add_media_ids" else "del_media_ids") to folder
            )
        )
    }

    /** Posts names and values in turn plus the token to the path that comes first. */
    fun postForm(
        request: Array<String>,
        callback: NetResultCallback<BaseBaseResponse>
    ): Call<BaseBaseResponse>? = withToken(callback) { token ->
        if (token.isEmpty()) return callback.refuse(Throwable("No cookies"))
        val fields = request.drop(1).chunked(2) { (name, value) -> name to value }
        api.postForm(request[0], form(*fields.toTypedArray(), "csrf" to token))
    }

    fun giveCoin(aid: Long?, bvid: String?, coins: Int, callback: Answer<GiveCoinResultModel>) =
        withToken(callback) {
            api.giveCoin(
                form(
                    "aid" to aid,
                    "bvid" to bvid,
                    "multiply" to coins,
                    "select_like" to 1,
                    "csrf" to it
                )
            )
        }

    /** Likes with action 1, takes it back with 2. */
    fun like(aid: Long?, bvid: String?, action: Int, callback: Answer<Int>) = withToken(callback) {
        api.like(form("aid" to aid, "bvid" to bvid, "like" to action, "csrf" to it))
    }

    /** Tells the account how far the video was watched, in seconds. */
    fun playHeartbeat(
        video: VideoModel,
        user: Long,
        position: Long,
        action: Int,
        startedAt: Long,
        seriesType: Int,
        callback: Answer<String>
    ): Call<BaseResponse<String>>? {
        fun Long.known() = takeIf { it != 0L }
        val bvid = video.bvid?.ifEmpty { null }
        val aid = video.aid.known()
        if (bvid == null && aid == null) return callback.refuse(Throwable("Missing id"))
        val series = video.epid != 0L || video.sid != 0L
        return withToken(callback) { token ->
            api.playHeartbeat(
                form(
                    "bvid" to bvid,
                    "aid" to aid,
                    "cid" to video.cid.known(),
                    "epid" to video.epid.known(),
                    "sid" to video.sid.known(),
                    "mid" to user.known(),
                    "played_time" to position,
                    "realtime" to position,
                    "start_ts" to startedAt,
                    "type" to if (series) 4 else 3,
                    "sub_type" to seriesType.takeIf { it != 0 },
                    "refer_url" to "https://www.bilibili.com/",
                    "play_type" to action,
                    "csrf" to token.ifEmpty { null }
                )
            )
        }
    }

    fun signOut(callback: Answer<SignOutModel>): Call<BaseResponse<SignOutModel>>? =
        withToken(callback) { token ->
            if (token.isEmpty()) return callback.refuse(Throwable("Missing bilibili csrf"))
            val type = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()
            api.signOut("biliCSRF=$token".toRequestBody(type))
        }

    /** Likes, gives coins and adds to the favorites in one request. */
    fun tripleAction(aid: Long?, bvid: String?, callback: Answer<TripleActionResultModel>) =
        withToken(callback) {
            api.tripleAction(form("aid" to aid, "bvid" to bvid, "csrf" to it))
        }

    /** Follows with action 1, stops following with 2. */
    fun userRelationModify(
        user: String,
        action: Int,
        callback: NetResultCallback<BaseBaseResponse>
    ) = withToken(callback) {
        api.userRelationModify(form("fid" to user, "act" to action, "csrf" to it, "re_src" to 14))
    }
}
