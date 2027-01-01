package com.xx.blbl.network

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.xx.blbl.model.WbiImage
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.model.series.AllSeriesFilterModel
import com.xx.blbl.model.series.AllSeriesFilterOption
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.CollectionModel
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Every request of the app: what it asks for, and that the model holds what Bilibili answered.
 * api.json holds the requests, and answers without personal data. "understood" is there where the
 * app brings an answer to another form.
 */
@RunWith(Parameterized::class)
class RequestsTest(private val name: String) {
    private val expected = samples.getAsJsonObject(name)
    private val answered = CompletableFuture<Any?>()

    @Suppress("UNCHECKED_CAST")
    private fun <T> got() = object : NetResultCallback<Any?> {
        override fun onFailure(error: Throwable?) {
            answered.completeExceptionally(error)
        }

        override fun onResponse(value: Any?) {
            answered.complete(value)
        }
    } as NetResultCallback<T>

    private val video = VideoModel().apply {
        aid = 170001
        bvid = "BV17x411w7KC"
        cid = 279786
    }
    private val filters = listOf(
        AllSeriesFilterModel().apply {
            key = "area"
            currentSelect = 1
            options = listOf("-1", "2").map { AllSeriesFilterOption().apply { value = it } }
        },
        AllSeriesFilterModel().apply { currentSelect = 3 }
    )

    private fun collection(ids: CollectionModel.() -> Unit) = CollectionModel().apply {
        mid = 42
        ids()
    }

    private fun NetworkManager.call(name: String): Any? = when (name) {
        "cancelFollowSeries" -> cancelFollowSeries(374576, got())

        "checkSeriesUserState" -> checkSeriesUserState(374576, null, got())

        "checkSignInResult" -> checkSignInResult("key", got())

        "checkUserRelation" -> checkUserRelation("42", got())

        "collection" -> collection(170001, true, "52", got())

        "comments" -> comments(1, 170001, 0, 1, 2, got())

        "commentReplies" -> comments(1, 170001, 327994568592, 1, 1, got())

        "followSeries" -> followSeries(374576, got())

        "getAllDynamic" -> getAllDynamic(2, 1147000000000000000, got())

        "getPosts" -> getPosts("1147000000000000000", "42", got())

        "getAllSeries" -> getAllSeries(3, 1, filters, got())

        "getCollections" -> getCollections("42", 1, 20, got())

        "getCollectionVideosOfSeason" ->
            getCollectionVideos(collection { season_id = 7 }, 2, 30, got())

        "getCollectionVideosOfSeries" ->
            getCollectionVideos(collection { series_id = 8 }, 2, 30, got())

        "searchUserVideos" -> searchUserVideos("42", "kw", 2, 30, got())

        "getFavoriteDetail" -> getFavoriteDetail(52, got())

        "getFavoriteFolderDetail" -> getFavoriteFolderDetail(52, 1, 20, got())

        "getFavoriteFolders" -> getFavoriteFolders(42, null, got())

        "getFavoriteFoldersOfVideo" -> getFavoriteFolders(42, 170001, got())

        "getSubscriptions" -> getSubscriptions(42, 2, 20, got())

        "getFollower" -> getFollower("42", 2, got())

        "getFollowing" -> getFollowing(got())

        "getFollowGroups" -> getFollowGroups(got())

        "getFollowGroup" -> getFollowGroup(-10, 2, got())

        "getFollowingOf" -> getFollowing("42", 2, got())

        "getHistory" -> getHistory(1766600000, 20, got())

        "searchHistory" -> searchHistory("kw", 2, got())

        "getHotVideos" -> getHotVideos(1, 20, got())

        "getInteractionVideoInfo" -> getInteractionVideoInfo(170001, null, "1273647", 8, got())

        "getLane" -> getLane(1, 0, 16, got())

        "getLaneCinema" -> getLane(2, 1, 0, got())

        "getLaterWatch" -> getLaterWatch(got())

        "getLiveArea" -> getLiveArea(got())

        "getLiveCategoryDetailList" -> getLiveCategoryDetailList(86, 2, 1, got())

        "getLiveChatRoomUrl" -> getLiveChatRoomUrl(5440, got())

        "getLiveList" -> getLiveList(got())

        "getLiveRoom" -> getLiveRoom(5440, got())

        "getLiveUrl" -> getLiveUrl(5440, 10000, got())

        "getMyFollowingSeries" -> getMyFollowingSeries(1, 1, 30, 42, got())

        "getPlayerInfo" -> getPlayerInfo(170001, null, 279786, got())

        "getPlayerInfoWbi" -> getPlayerInfoWbi(170001, "BV17x411w7KC", 279786, got())

        "getQRLoginInfo" -> getQRLoginInfo(got())

        "getPrecious" -> getPrecious(got())

        "getWeek" -> getWeek(405, got())

        "getWeeks" -> getWeeks(got())

        "getRanking" -> getRanking(1005, got())

        "getRecommendVideos" -> getRecommendVideos(1, 20, got())

        "getSearchHotWord" -> getSearchHotWord(got())

        "getSearchSuggest" -> getSearchSuggest("海贼 王", got())

        "getSeriesRanking" -> getSeriesRanking(2, got())

        "getSeriesTimeLine" -> getSeriesTimeLine(got())

        "getSubtitle" -> getSubtitle("https://example.com/subtitle", got())

        "getSuperChatList" -> getSuperChatList(5440, got())

        "getUserDetailInfo" -> getUserDetailInfo(got())

        "getUserDynamic" -> getUserDynamic("42", 1, 20, got())

        "getUserSpace" -> getUserSpace("42", got())

        "getUserStat" -> getUserStat(got())

        "getVideoDetail" -> getVideoDetail(170001, "BV17x411w7KC", got())

        "getVideoDetailByNumber" -> getVideoDetail(170001, "", got())

        "getVideoEpisodes" -> getVideoEpisodes(374576, null, got())

        "getVideoPlayInfo" -> getVideoPlayInfo(170001, null, 279786, 80, 4048, 1, got())

        "getVideoPlayInfoWbi" ->
            getVideoPlayInfoWbi(170001, "BV17x411w7KC", 279786, 80, 4048, 1, got())

        "getVideoPlayPgcInfo" ->
            getVideoPlayPgcInfo(170001, "BV17x411w7KC", 8558172, 279786, 80, 4048, 1, got())

        "getVideoPv" -> getVideoPv(0, "BV17x411w7KC", got())

        "getWatchingNumber" -> getWatchingNumber(170001, "BV17x411w7KC", 279786, got())

        "getZoneInfo" -> getZoneInfo(got())

        "giveCoin" -> giveCoin(170001, "BV17x411w7KC", 2, got())

        "hasCollection" -> hasCollection(170001, null, got())

        "hasGiveCoin" -> hasGiveCoin(null, "BV17x411w7KC", got())

        "hasLike" -> hasLike(170001, "BV17x411w7KC", got())

        "getSeasonFav" -> getSeasonFav(170001, "BV17x411w7KC", got())

        "like" -> like(170001, "BV17x411w7KC", 2, got())

        "playHeartbeat" -> playHeartbeat(video, 42, 35, 1, 1766600000, 0, got())

        "playHeartbeatOfSeries" -> {
            video.epid = 8558172
            video.sid = 374576
            playHeartbeat(video, 0, 35, 0, 1766600000, 4, got())
        }

        "postForm" -> postForm(arrayOf("x/v2/reply/action", "oid", "1&2", "action", "1"), got())

        "seasonFav" ->
            postForm(arrayOf("x/v3/fav/season/fav", "platform", "web", "season_id", "7"), got())

        "seasonUnfav" ->
            postForm(arrayOf("x/v3/fav/season/unfav", "platform", "web", "season_id", "7"), got())

        "removeFromCollection" -> collection(170001, false, "52", got())

        "searchAll" -> searchAll("海贼 王", got())

        "searchByTypeWbi" ->
            searchByTypeWbi(SearchType.Video, "(海贼 王)", 2, "totalrank", 4, 0, 0, got())

        "signOut" -> signOut(got())

        "tripleAction" -> tripleAction(170001, "BV17x411w7KC", got())

        "userRelationModify" -> userRelationModify("42", 1, got())

        else -> error(name)
    }

    @Test
    fun asksAndUnderstands() {
        val requests = mutableListOf<String>()
        val answer = expected["response"] ?: JsonParser.parseString("""{"code":0,"message":"0"}""")
        val manager = NetworkManager(TestEnvironment())
        manager.setWbiInfo(
            WbiImage().apply {
                img_url = "https://example.com/wbi/7cd084941338484aae1ad9425b84077c.png"
                sub_url = "https://example.com/wbi/4932caff0ff746eab6f01bf08b70ac45.png"
            }
        )
        manager.answerWith {
            requests += describe(it)
            Response.Builder().request(it).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(answer.toString().toResponseBody("application/json".toMediaType())).build()
        }
        manager.call(name)
        val value = answered.get(20, TimeUnit.SECONDS)
        assertEquals(expected["request"]?.asString, requests.single())
        assertHolds(expected["understood"] ?: answer, Gson().toJsonTree(value), name)
    }

    /** The model may hold more than the sample: its defaults. */
    private fun assertHolds(sample: JsonElement, model: JsonElement?, path: String) {
        when {
            sample.isJsonObject -> sample.asJsonObject.entrySet().forEach { (key, value) ->
                val held = (model as? JsonObject)?.get(key)
                if (!value.isJsonNull) assertHolds(value, held, "$path.$key")
            }

            sample.isJsonArray -> {
                val held = checkNotNull(model) { path }.asJsonArray
                assertEquals(path, sample.asJsonArray.size(), held.size())
                sample.asJsonArray.forEachIndexed { at, value ->
                    assertHolds(value, held[at], "$path[$at]")
                }
            }

            sample.asJsonPrimitive.isBoolean -> assertEquals(path, sample, model)

            else -> {
                val held = checkNotNull(model) { path }.asString
                val same = sample.asString == held ||
                    sample.asString.toDoubleOrNull()?.equals(held.toDoubleOrNull()) == true
                assertTrue("$path: $sample became $held", same)
            }
        }
    }

    companion object {
        private val samples = checkNotNull(RequestsTest::class.java.getResource("/api.json"))
            .readText().let(JsonParser::parseString).asJsonObject

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun names() = samples.keySet().toList()

        /** The parameters are sorted, and what changes with the clock is left out. */
        private fun describe(request: Request): String {
            val url = request.url
            val query = (0 until url.querySize)
                .map { "${url.queryParameterName(it)}=${url.queryParameterValue(it)}" }.sorted()
                .joinToString("&").replace(Regex("\\b(wts|ts)=\\d+|w_rid=\\w{32}"), "$1*")
            val body = request.body?.let { " " + Buffer().apply(it::writeTo).readUtf8() }.orEmpty()
            val headers = request.headers.filter { it.first in listOf("Origin", "Referer") }
                .sortedBy { it.first }
                .filter { it.second != "https://www.bilibili.com" }.joinToString("") { " $it" }
            return "${request.method} ${url.newBuilder().query(null)}?$query$body$headers"
        }
    }
}
