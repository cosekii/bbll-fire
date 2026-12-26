package com.xx.blbl.network

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import com.xx.blbl.model.live.LiveDUrlModel
import com.xx.blbl.model.live.LivePlayUrlDataModel
import com.xx.blbl.model.live.LiveQualityModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse

/** What an answer means for playback. */
enum class VideoPlayResponse {
    PLAYABLE,
    VERIFICATION_REQUIRED,
    MISSING_STREAMS,
    FAILED;

    companion object {
        fun classify(response: BaseResponse<PlayInfoModel>?) =
            if (response == null) FAILED else classify(response.code, response.data)

        fun classifyPgc(response: Base2Response<PlayInfoModel>?) =
            if (response == null) FAILED else classify(response.code, response.result)

        private fun classify(code: Int, info: PlayInfoModel?): VideoPlayResponse {
            val files = info?.durl.orEmpty()
            return when {
                info?.requiresVerification() == true -> VERIFICATION_REQUIRED
                code != 0 -> FAILED
                info?.dash?.video.orEmpty().any { it?.playableURLs()?.any() == true } -> PLAYABLE
                files.isNotEmpty() && files.none { it?.url.isNullOrBlank() } -> PLAYABLE
                else -> MISSING_STREAMS
            }
        }
    }
}

/** Brings the streams of an episode, and what Bilibili says instead of them, to one form. */
internal fun readEpisode(body: JsonObject?, gson: Gson): Base2Response<PlayInfoModel>? {
    if (body == null) return null
    val type =
        TypeToken.getParameterized(Base2Response::class.java, PlayInfoModel::class.java).type
    val response: Base2Response<PlayInfoModel> = gson.fromJson(body, type)
    val result = body.child("result")
    val info = result?.child("video_info")
    // Bilibili may send streams together with a challenge. The challenge counts.
    val challenge = listOf(result, body.child("data"))
        .map { gson.fromJson(it, PlayInfoModel::class.java) }
        .firstOrNull { it?.requiresVerification() == true }
    if (challenge != null) {
        response.result = challenge
    } else if (info != null) {
        response.result = gson.fromJson(info, PlayInfoModel::class.java)
        val code = info.value("code")?.asInt ?: 0
        if (code != 0) {
            response.code = code
            info.value("message")?.let { response.message = it.asString }
        }
    } else if (response.code == 0) {
        // Bilibili reports success even if it does not allow playback.
        val reason = result?.child("play_check")?.value("limit_play_reason")?.asString.orEmpty()
        if (reason.isNotEmpty()) {
            response.code = -10403
            response.message =
                if (reason == "AREA_LIMIT") "抱歉，您所在地区不可观看" else "哔哩哔哩限制播放：$reason"
        }
    }
    return response
}

/** Brings the stream of a room to one address for each server, and the qualities it has. */
internal fun readLive(body: JsonObject?, gson: Gson): BaseResponse<LivePlayUrlDataModel>? {
    if (body == null) return null
    val play = body.child("data")?.child("playurl_info")?.child("playurl")
    val stream = play?.items("stream")?.firstOrNull()?.items("format")?.firstOrNull()
        ?.items("codec")?.firstOrNull()
    return BaseResponse<LivePlayUrlDataModel>().apply {
        code = body["code"].asInt
        message = body.value("message")?.asString
        if (stream != null) {
            val offered = stream["accept_qn"].asJsonArray.map { it.asInt }
            data = LivePlayUrlDataModel().apply {
                current_qn = stream["current_qn"].asInt
                durl = stream.items("url_info").map {
                    val parts = listOf(it["host"], stream["base_url"], it["extra"])
                    LiveDUrlModel().apply { url = parts.joinToString("") { it.asString } }
                }
                quality_description = play.items("g_qn_desc")
                    .map { gson.fromJson(it, LiveQualityModel::class.java) }
                    .filter { it.qn in offered }
            }
        } else if (code == 0) {
            code = -1
            message = "这个直播间没有给出直播流"
        }
    }
}

private fun JsonObject.items(name: String) =
    (this[name] as? JsonArray)?.map { it.asJsonObject }.orEmpty()

private fun JsonObject.child(name: String) = this[name] as? JsonObject

private fun JsonObject.value(name: String) = this[name]?.takeUnless { it.isJsonNull }
