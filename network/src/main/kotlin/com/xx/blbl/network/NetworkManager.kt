package com.xx.blbl.network

import com.google.gson.Gson
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.common.ZoneModel
import com.xx.blbl.model.favorite.FolderDetailModel
import com.xx.blbl.model.interaction.CommentPage
import com.xx.blbl.model.interaction.InteractionModel
import com.xx.blbl.model.interaction.PostPage
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.model.live.LivePlayUrlDataModel
import com.xx.blbl.model.live.LiveRoomModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.player.WatchingTotalNumberModel
import com.xx.blbl.model.search.SearchAllResponseData
import com.xx.blbl.model.search.SearchType
import com.xx.blbl.model.series.AllSeriesFilterModel
import com.xx.blbl.model.series.CheckUserSeriesResult
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.ScanQrModel
import com.xx.blbl.model.user.SignInResultModel
import com.xx.blbl.model.user.UserDetailInfoModel
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.model.user.UserSpaceInfo
import com.xx.blbl.model.user.UserStatModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.response.AllDynamicResponse
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.ChatRoomWrapper
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.network.response.FavoriteFolderDetailWrapper
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.network.response.FollowGroup
import com.xx.blbl.network.response.FollowingResponse
import com.xx.blbl.network.response.GetAllSeriesWrapper
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.network.response.GetLaneWrapper
import com.xx.blbl.network.response.GetTimeLineWrapper
import com.xx.blbl.network.response.HistoryListResponse
import com.xx.blbl.network.response.HotWordWrapper
import com.xx.blbl.network.response.LaterWatchWrapper
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.network.response.LiveCategoryDetailListWrapper
import com.xx.blbl.network.response.LiveListWrapper
import com.xx.blbl.network.response.MyFollowingResponseWrapper
import com.xx.blbl.network.response.PlayerInfoDataWrapper
import com.xx.blbl.network.response.RecommendListDataModel
import com.xx.blbl.network.response.SearchResponseWrapper
import com.xx.blbl.network.response.SearchSuggestWrapper
import com.xx.blbl.network.response.SeasonFavModel
import com.xx.blbl.network.response.SubscriptionsResponse
import com.xx.blbl.network.response.SubtitleResponse
import com.xx.blbl.network.response.SuperChatWrapper
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.network.response.WeekModel
import retrofit2.Call

/**
 * Everything that the app asks Bilibili. The callbacks run on the main thread. Most functions
 * return their request, to cancel it, or null if the callback already got the failure.
 */
class NetworkManager(environment: NetworkEnvironment) : AccountRequests(environment) {
    private val gson = Gson()

    fun checkSeriesUserState(
        season: Long?,
        episode: Long?,
        callback: SeriesAnswer<CheckUserSeriesResult>
    ) = api.checkSeriesUserState(season, episode, System.currentTimeMillis()).answer(callback)

    fun checkSignInResult(key: String, callback: Answer<SignInResultModel>) =
        api.checkSignInResult(key).answer(callback)

    fun checkUserRelation(user: String, callback: Answer<CheckRelationModel>) =
        api.checkUserRelation(user).answer(callback)

    /**
     * Comments of a video (type 1) or a post or, with a root, the replies to that comment. Order 1
     * is by likes.
     */
    fun comments(
        type: Int,
        id: Long,
        root: Long,
        order: Int,
        page: Int,
        callback: Answer<CommentPage>
    ) = api.comments(
        if (root == 0L) "x/v2/reply" else "x/v2/reply/reply",
        mapOf(
            "type" to "$type",
            "oid" to "$id",
            "pn" to "$page",
            "ps" to "20",
            if (root == 0L) "sort" to "$order" else "root" to "$root"
        )
    ).answer(callback)

    fun getAllDynamic(page: Int, offset: Long?, callback: Answer<AllDynamicResponse>) =
        api.getAllDynamic(offset, page).answer(callback)

    /** Posts of everybody the account follows, or only of [user]; videos included. */
    fun getPosts(offset: String?, user: String?, callback: Answer<PostPage>) =
        api.getPosts(offset, user).answer(callback)

    fun getAllSeries(
        page: Int,
        type: Int,
        filters: List<AllSeriesFilterModel>,
        callback: Answer<GetAllSeriesWrapper>
    ): Call<BaseResponse<GetAllSeriesWrapper>> {
        val query = mutableMapOf(
            "st" to "$type",
            "season_type" to "$type",
            "page" to "$page",
            "pagesize" to "24",
            "type" to "1",
            "sort" to "0"
        )
        for (filter in filters) {
            val option = filter.options?.getOrNull(filter.currentSelect) ?: continue
            query[filter.key ?: continue] = option.value ?: continue
        }
        return api.getAllSeries(query).answer(callback)
    }

    fun getCollections(user: String, page: Int, size: Int, callback: Answer<CollectionsResponse>) =
        api.getCollections(user, page, size).answer(callback)

    fun getCollectionVideos(
        of: CollectionModel,
        page: Int,
        size: Int,
        callback: Answer<CollectionVideosResponse>
    ) = if (of.season_id != 0L) {
        api.getSeasonVideos(of.mid, of.season_id, page, size).answer(callback)
    } else {
        api.getSeriesVideos(of.mid, of.series_id, page, size).answer(callback)
    }

    fun searchUserVideos(
        user: String,
        keyword: String,
        page: Int,
        size: Int,
        callback: Answer<CollectionVideosResponse>
    ) = api.searchUserVideos(user, keyword, page, size).answer(callback)

    /** The complete danmaku of a video, without the newest features. */
    fun getDm(cid: Long, callback: NetResultCallback<List<DanmakuItem>>) =
        api.getDanmaku(cid).answer(callback, ::readDanmaku)

    fun getFavoriteDetail(folder: Long, callback: Answer<FolderDetailModel>) =
        api.getFavoriteDetail(folder).answer(callback)

    fun getFavoriteFolderDetail(
        folder: Long,
        page: Int,
        size: Int,
        callback: Answer<FavoriteFolderDetailWrapper>
    ) = api.getFavoriteFolderDetail(folder, page, size).answer(callback)

    fun getSubscriptions(
        user: Long,
        page: Int,
        size: Int,
        callback: Answer<SubscriptionsResponse>
    ) = api.getSubscriptions(user, page, size).answer(callback)

    /** With an [aid], each folder tells whether it holds that video. */
    fun getFavoriteFolders(user: Long, aid: Long?, callback: Answer<FavoriteFoldersWrapper>) =
        api.getFavoriteFolders(user, aid).answer(callback)

    fun getFollower(user: String, page: Int, callback: Answer<GetFollowUserWrapper>) =
        api.getFollower(user, page).answer(callback)

    fun getFollowing(callback: Answer<FollowingResponse>) = api.getFollowing().answer(callback)

    fun getFollowing(user: String, page: Int, callback: Answer<GetFollowUserWrapper>) =
        api.getFollowing(user, page).answer(callback)

    fun getFollowGroups(callback: Answer<List<FollowGroup>>) =
        api.getFollowGroups().answer(callback)

    fun getFollowGroup(group: Long, page: Int, callback: Answer<List<UserInfoModel>>) =
        api.getFollowGroup(group, page).answer(callback)

    fun getHistory(before: Long, size: Int, callback: Answer<HistoryListResponse>) =
        api.getHistory(before, size).answer(callback)

    fun searchHistory(keyword: String, page: Int, callback: Answer<HistoryListResponse>) =
        api.searchHistory(keyword, page).answer(callback)

    fun getHotVideos(page: Int, size: Int, callback: Answer<ListDataModel<VideoModel>>) =
        api.getHotVideos(page, size).answer(callback)

    fun getInteractionVideoInfo(
        aid: Long?,
        bvid: String?,
        graph: String,
        edge: Long,
        callback: Answer<InteractionModel>
    ) = api.getInteractionVideoInfo(aid, bvid, graph, edge).answer(callback)

    /** Rows of films and shows for type 2, otherwise of animation. */
    fun getLane(type: Int, refresh: Int, cursor: Long, callback: Answer<GetLaneWrapper>) =
        when (type) {
            2 -> api.getCinema(refresh, cursor)
            else -> api.getAnimations(refresh, cursor)
        }.answer(callback)

    fun getLaterWatch(callback: Answer<LaterWatchWrapper>) = api.getLaterWatch().answer(callback)

    fun getLiveArea(callback: Answer<List<LiveAreaCategoryParent>>) =
        api.getLiveArea().answer(callback)

    fun getLiveCategoryDetailList(
        area: Long,
        parent: Long,
        page: Int,
        callback: Answer<LiveCategoryDetailListWrapper>
    ) = api.getLiveCategoryDetailList(parent, area, page).answer(callback)

    fun getLiveChatRoomUrl(room: Long, callback: Answer<ChatRoomWrapper>) =
        api.getLiveChatRoomUrl(signed("id" to room)).answer(callback)

    fun getSuperChatList(room: Long, callback: Answer<SuperChatWrapper>) =
        api.getSuperChatList(room).answer(callback)

    fun getLiveList(callback: Answer<LiveListWrapper>) = api.getLiveList().answer(callback)

    fun getLiveRoom(room: Long, callback: Answer<LiveRoomModel>) =
        api.getLiveRoom(room).answer(callback)

    fun getLiveUrl(room: Long, quality: Int, callback: Answer<LivePlayUrlDataModel>) =
        api.getLiveUrl(room, quality).answer(callback) { readLive(it, gson) }

    fun getMyFollowingSeries(
        type: Int,
        page: Int,
        size: Int,
        user: Long,
        callback: Answer<MyFollowingResponseWrapper>
    ) = api.getMyFollowingSeries(type, page, size, user, System.currentTimeMillis())
        .answer(callback)

    fun getPlayerInfo(
        aid: Long?,
        bvid: String?,
        cid: Long,
        callback: Answer<PlayerInfoDataWrapper>
    ) = api.getPlayerInfo(aid, bvid, cid).answer(callback)

    fun getPlayerInfoWbi(
        aid: Long?,
        bvid: String?,
        cid: Long,
        callback: Answer<PlayerInfoDataWrapper>
    ) = api.getPlayerInfoWbi(signed("avid" to aid, "bvid" to bvid, "cid" to cid)).answer(callback)

    fun getQRLoginInfo(callback: Answer<ScanQrModel>) = api.getQRLoginInfo().answer(callback)

    /** What every newcomer should see. */
    fun getPrecious(callback: Answer<ListDataModel<VideoModel>>) =
        api.getPrecious().answer(callback)

    fun getRanking(zone: Int, callback: Answer<ListDataModel<VideoModel>>) =
        api.getRanking(signed("rid" to zone, "type" to "all", "web_location" to "333.934"))
            .answer(callback)

    fun getRecommendVideos(
        page: Int,
        size: Int,
        callback: Answer<RecommendListDataModel<VideoModel>>
    ) = api.getRecommendVideos(page, page, size).answer(callback)

    fun getSearchHotWord(callback: NetResultCallback<HotWordWrapper>) =
        api.getSearchHotWord().answer(callback)

    fun getSearchSuggest(term: String, callback: SeriesAnswer<SearchSuggestWrapper>) =
        api.getSearchSuggest(term).answer(callback)

    /** Films, series or documentaries, by the number of SeriesTypeEnum. */
    fun getSeriesRanking(type: Int, callback: Answer<GetAllSeriesWrapper>) =
        api.getSeriesRanking(type).answer(callback)

    fun getSeriesTimeLine(callback: NetResultCallback<GetTimeLineWrapper>) =
        api.getSeriesTimeLine().answer(callback)

    fun getSubtitle(url: String, callback: NetResultCallback<SubtitleResponse>) =
        api.getSubtitle(url).answer(callback)

    /** The picks of a week, by the number from [getWeeks]. */
    fun getWeek(number: Int, callback: Answer<ListDataModel<VideoModel>>) =
        api.getWeek(signed("number" to number, "web_location" to "333.934")).answer(callback)

    /** The newest comes first. */
    fun getWeeks(callback: Answer<ListDataModel<WeekModel>>) = api.getWeeks().answer(callback)

    fun getUserDetailInfo(callback: Answer<UserDetailInfoModel>) =
        api.getUserDetailInfo().answer(callback)

    fun getUserDynamic(user: String, page: Int, size: Int, callback: Answer<UserDynamicResponse>) =
        api.getUserDynamic(user, page, size).answer(callback)

    fun getUserSpace(user: String, callback: Answer<UserSpaceInfo>) = api.getUserSpace(
        signed("mid" to user, "platform" to "web", "web_location" to "1550101", "token" to "")
    ).answer(callback)

    fun getUserStat(callback: Answer<UserStatModel>) = api.getUserStat().answer(callback)

    /** One segment of danmaku, which covers 6 minutes. */
    fun getVideoCommentWbi(
        cid: Long,
        aid: Long,
        segment: Int,
        callback: NetResultCallback<DanmakuSegment>
    ) = api.getVideoCommentWbi(
        signed("type" to 1, "oid" to cid, "pid" to aid, "segment_index" to segment)
    ).answer(callback)

    fun getVideoDetail(
        aid: Long?,
        bvid: String?,
        callback: Answer<VideoDetailModel>
    ): Call<BaseResponse<VideoDetailModel>> {
        val byName = !bvid.isNullOrEmpty()
        return api.getVideoDetail(aid.takeUnless { byName }, bvid.takeIf { byName })
            .answer(callback)
    }

    fun getVideoEpisodes(
        season: Long?,
        episode: Long?,
        callback: SeriesAnswer<EpisodesDetailModel>
    ) = api.getVideoEpisodes(season, episode).answer(callback)

    fun getVideoPlayInfo(
        aid: Long?,
        bvid: String?,
        cid: Long,
        quality: Int,
        formats: Int,
        ultraHd: Int,
        callback: Answer<PlayInfoModel>
    ) = api.getVideoPlayInfo(aid, bvid, cid, quality, formats, ultraHd).answer(callback)

    fun getVideoPlayInfoWbi(
        aid: Long?,
        bvid: String?,
        cid: Long,
        quality: Int,
        formats: Int,
        ultraHd: Int,
        callback: Answer<PlayInfoModel>
    ) = api.getVideoPlayInfoWbi(
        signed(
            "avid" to aid,
            "bvid" to bvid,
            "cid" to cid,
            "qn" to quality,
            "fnver" to 0,
            "fnval" to formats,
            "fourk" to ultraHd
        )
    ).answer(callback)

    fun getVideoPlayPgcInfo(
        aid: Long?,
        bvid: String?,
        episode: Long?,
        cid: Long?,
        quality: Int,
        formats: Int,
        ultraHd: Int,
        callback: SeriesAnswer<PlayInfoModel>
    ) = api.getVideoPlayPgcInfo(
        signed(
            "avid" to aid,
            "bvid" to bvid?.ifEmpty { null },
            "ep_id" to episode,
            "cid" to cid,
            "qn" to quality,
            "fnval" to formats,
            "fourk" to ultraHd,
            "fnver" to 0,
            "from_client" to "BROWSER",
            "drm_tech_type" to 2,
            "web_location" to "1315873"
        ),
        "https://www.bilibili.com/bangumi/play/ep$episode"
    ).answer(callback) { readEpisode(it, gson) }

    fun getVideoPv(aid: Long?, bvid: String?, callback: Answer<List<VideoPvModel>>) =
        api.getVideoPv(aid?.takeIf { it != 0L }, bvid?.ifEmpty { null }).answer(callback)

    fun getWatchingNumber(
        aid: Long?,
        bvid: String?,
        cid: Long,
        callback: Answer<WatchingTotalNumberModel>
    ) = api.getWatchingNumber(aid, bvid, cid).answer(callback)

    fun getZoneInfo(callback: Answer<ZoneModel>) = api.getZoneInfo().answer(callback)

    /** Tells whether the video is a favorite. Bilibili wants its number, which is asked first. */
    fun hasCollection(aid: Long?, bvid: String?, callback: Answer<CheckFavoriteModel>) {
        if (aid != null && aid > 0) {
            api.hasCollection(aid).answer(callback)
            return
        }
        if (bvid.isNullOrEmpty()) {
            callback.refuse(IllegalArgumentException("Missing video identifier"))
            return
        }
        getVideoDetail(
            null,
            bvid,
            object : Answer<VideoDetailModel> {
                override fun onFailure(error: Throwable?) = callback.onFailure(error)

                override fun onResponse(value: BaseResponse<VideoDetailModel>?) {
                    val found = value?.data?.view?.aid ?: 0
                    val error = ApiFailure.fromResponse(value)
                        ?: IllegalArgumentException("Missing video aid").takeIf { found <= 0 }
                    if (error == null) {
                        hasCollection(found, null, callback)
                    } else {
                        callback.onFailure(error)
                    }
                }
            }
        )
    }

    fun hasGiveCoin(aid: Long?, bvid: String?, callback: Answer<CheckGiveCoinModel>) =
        api.hasGiveCoin(aid, bvid).answer(callback)

    fun hasLike(aid: Long?, bvid: String?, callback: Answer<Int>) =
        api.hasLike(aid, bvid).answer(callback)

    /** Subscription state of the season a video belongs to (`season_fav`). Needs sign-in. */
    fun getSeasonFav(aid: Long?, bvid: String?, callback: Answer<SeasonFavModel>) =
        api.getSeasonFav(aid, bvid).answer(callback)

    fun searchAll(keyword: String, callback: Answer<SearchAllResponseData>) =
        api.searchAll(keyword).answer(callback)

    fun searchByTypeWbi(
        type: SearchType,
        keyword: String,
        page: Int,
        order: String,
        duration: Int,
        days: Int,
        tids: Int,
        callback: Answer<SearchResponseWrapper>
    ) {
        val now = System.currentTimeMillis() / 1000
        // Bilibili ignores a beginning without an end.
        val (begin, end) = if (days == 0) 0L to 0L else now - days * 86400L to now
        api.searchByTypeWbi(
            signed(
                "search_type" to type.value,
                "keyword" to keyword,
                "order" to order,
                "web_location" to "1430654",
                "duration" to duration,
                "pubtime_begin_s" to begin,
                "pubtime_end_s" to end,
                "tids" to tids,
                "page" to page,
                "page_size" to 42,
                "platform" to "pc",
                "highlight" to 0
            )
        ).answer(callback)
    }
}
