package com.xx.blbl.network

import com.google.gson.JsonObject
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.common.CollectionResultModel
import com.xx.blbl.model.common.GiveCoinResultModel
import com.xx.blbl.model.common.TripleActionResultModel
import com.xx.blbl.model.common.ZoneModel
import com.xx.blbl.model.favorite.FolderDetailModel
import com.xx.blbl.model.interaction.CommentPage
import com.xx.blbl.model.interaction.InteractionModel
import com.xx.blbl.model.interaction.PostPage
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.model.live.LiveRoomModel
import com.xx.blbl.model.player.PlayInfoModel
import com.xx.blbl.model.player.WatchingTotalNumberModel
import com.xx.blbl.model.search.SearchAllResponseData
import com.xx.blbl.model.series.CheckUserSeriesResult
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.series.FollowSeriesResult
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.ScanQrModel
import com.xx.blbl.model.user.SignInResultModel
import com.xx.blbl.model.user.SignOutModel
import com.xx.blbl.model.user.UserDetailInfoModel
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.model.user.UserSpaceInfo
import com.xx.blbl.model.user.UserStatModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.VideoPvModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.response.AllDynamicResponse
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.ChatRoomWrapper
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
import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.HEAD
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Url

private const val LIVE = "https://api.live.bilibili.com"
private const val PASSPORT = "https://passport.bilibili.com"
private const val SEARCH = "https://s.search.bilibili.com/main"

/** The requests of [NetworkManager]. Paths without a host belong to api.bilibili.com. */
internal interface ApiService {
    @POST("pgc/web/follow/del")
    fun cancelFollowSeries(@Body form: RequestBody): Call<Base2Response<FollowSeriesResult>>

    @GET("pgc/view/web/season/user/status")
    fun checkSeriesUserState(
        @Query("season_id") season: Long?,
        @Query("ep_id") episode: Long?,
        @Query("ts") now: Long
    ): Call<Base2Response<CheckUserSeriesResult>>

    @GET("$PASSPORT/x/passport-login/web/qrcode/poll")
    fun checkSignInResult(@Query("qrcode_key") key: String): Call<BaseResponse<SignInResultModel>>

    @GET("x/relation")
    fun checkUserRelation(@Query("fid") user: String): Call<BaseResponse<CheckRelationModel>>

    @POST("x/v3/fav/resource/deal")
    fun collection(@Body form: RequestBody): Call<BaseResponse<CollectionResultModel>>

    @GET
    fun comments(
        @Url path: String,
        @QueryMap query: Map<String, String>
    ): Call<BaseResponse<CommentPage>>

    @POST("pgc/web/follow/add")
    fun followSeries(@Body form: RequestBody): Call<Base2Response<FollowSeriesResult>>

    @GET("x/polymer/web-dynamic/desktop/v1/feed/video")
    fun getAllDynamic(
        @Query("offset") offset: Long?,
        @Query("page") page: Int
    ): Call<BaseResponse<AllDynamicResponse>>

    @GET("x/polymer/web-dynamic/v1/feed/all?type=all&features=itemOpusStyle")
    fun getPosts(
        @Query("offset") offset: String?,
        @Query("host_mid") user: String?
    ): Call<BaseResponse<PostPage>>

    @GET("pgc/season/index/result")
    fun getAllSeries(@QueryMap query: Map<String, String>): Call<BaseResponse<GetAllSeriesWrapper>>

    @GET("pgc/page/pc/bangumi/tab")
    fun getAnimations(
        @Query("is_refresh") refresh: Int,
        @Query("cursor") cursor: Long
    ): Call<BaseResponse<GetLaneWrapper>>

    @GET("pgc/page/pc/cinema/tab")
    fun getCinema(
        @Query("is_refresh") refresh: Int,
        @Query("cursor") cursor: Long
    ): Call<BaseResponse<GetLaneWrapper>>

    @GET("x/polymer/web-space/seasons_series_list")
    fun getCollections(
        @Query("mid") user: String,
        @Query("page_num") page: Int,
        @Query("page_size") size: Int
    ): Call<BaseResponse<CollectionsResponse>>

    @GET("x/polymer/web-space/seasons_archives_list?sort_reverse=false")
    fun getSeasonVideos(
        @Query("mid") user: Long,
        @Query("season_id") season: Long,
        @Query("page_num") page: Int,
        @Query("page_size") size: Int
    ): Call<BaseResponse<CollectionVideosResponse>>

    @GET("x/series/archives?only_normal=true&sort=desc")
    fun getSeriesVideos(
        @Query("mid") user: Long,
        @Query("series_id") series: Long,
        @Query("pn") page: Int,
        @Query("ps") size: Int
    ): Call<BaseResponse<CollectionVideosResponse>>

    @GET("x/series/recArchivesByKeywords")
    fun searchUserVideos(
        @Query("mid") user: String,
        @Query("keywords") keyword: String,
        @Query("pn") page: Int,
        @Query("ps") size: Int
    ): Call<BaseResponse<CollectionVideosResponse>>

    @GET("x/v1/dm/list.so")
    fun getDanmaku(@Query("oid") cid: Long): Call<String>

    @GET("x/v3/fav/folder/info")
    fun getFavoriteDetail(@Query("media_id") folder: Long): Call<BaseResponse<FolderDetailModel>>

    @GET("x/v3/fav/resource/list?order=mtime&type=0&platform=web&jsonp=jsonp")
    fun getFavoriteFolderDetail(
        @Query("media_id") folder: Long,
        @Query("pn") page: Int,
        @Query("ps") size: Int
    ): Call<BaseResponse<FavoriteFolderDetailWrapper>>

    @GET("x/v3/fav/folder/created/list-all?type=2")
    fun getFavoriteFolders(
        @Query("up_mid") user: Long,
        @Query("rid") aid: Long?
    ): Call<BaseResponse<FavoriteFoldersWrapper>>

    @GET("x/v3/fav/folder/collected/list?platform=web")
    fun getSubscriptions(
        @Query("up_mid") user: Long,
        @Query("pn") page: Int,
        @Query("ps") size: Int
    ): Call<BaseResponse<SubscriptionsResponse>>

    @GET("x/relation/followers?ps=50")
    fun getFollower(
        @Query("vmid") user: String,
        @Query("pn") page: Int
    ): Call<BaseResponse<GetFollowUserWrapper>>

    @GET("https://api.vc.bilibili.com/dynamic_svr/v1/dynamic_svr/w_dyn_uplist?teenagers_mode=0")
    fun getFollowing(): Call<BaseResponse<FollowingResponse>>

    @GET("x/relation/tags")
    fun getFollowGroups(): Call<BaseResponse<List<FollowGroup>>>

    @GET("x/relation/tag?ps=50")
    fun getFollowGroup(
        @Query("tagid") group: Long,
        @Query("pn") page: Int
    ): Call<BaseResponse<List<UserInfoModel>>>

    @GET("x/relation/followings?ps=50")
    fun getFollowing(
        @Query("vmid") user: String,
        @Query("pn") page: Int
    ): Call<BaseResponse<GetFollowUserWrapper>>

    @GET("x/web-interface/history/cursor")
    fun getHistory(
        @Query("view_at") before: Long,
        @Query("ps") size: Int
    ): Call<BaseResponse<HistoryListResponse>>

    @GET("x/web-interface/history/search?business=all")
    fun searchHistory(
        @Query("keyword") keyword: String,
        @Query("pn") page: Int
    ): Call<BaseResponse<HistoryListResponse>>

    @GET("x/web-interface/popular")
    fun getHotVideos(
        @Query("pn") page: Int,
        @Query("ps") size: Int
    ): Call<BaseResponse<ListDataModel<VideoModel>>>

    @GET("x/stein/edgeinfo_v2")
    fun getInteractionVideoInfo(
        @Query("aid") aid: Long?,
        @Query("bvid") bvid: String?,
        @Query("graph_version") graph: String,
        @Query("edge_id") edge: Long
    ): Call<BaseResponse<InteractionModel>>

    @GET("x/v2/history/toview")
    fun getLaterWatch(): Call<BaseResponse<LaterWatchWrapper>>

    /** Only for the connection: Bilibili answers 404, without a body. */
    @HEAD("$LIVE/")
    fun connectLive(): Call<Void>

    @GET("$LIVE/room/v1/Area/getList")
    fun getLiveArea(): Call<BaseResponse<List<LiveAreaCategoryParent>>>

    @GET("$LIVE/room/v3/area/getRoomList?page_size=20&sort_type=online&platform=web")
    @Headers("Referer: https://live.bilibili.com/", "Origin: https://live.bilibili.com")
    fun getLiveCategoryDetailList(
        @Query("parent_area_id") parent: Long,
        @Query("area_id") area: Long,
        @Query("page") page: Int
    ): Call<BaseResponse<LiveCategoryDetailListWrapper>>

    @GET("$LIVE/xlive/web-room/v1/index/getDanmuInfo")
    fun getLiveChatRoomUrl(
        @QueryMap query: Map<String, String>
    ): Call<BaseResponse<ChatRoomWrapper>>

    @GET("$LIVE/av/v1/SuperChat/getMessageList")
    @Headers("Referer: https://live.bilibili.com/", "Origin: https://live.bilibili.com")
    fun getSuperChatList(@Query("room_id") room: Long): Call<BaseResponse<SuperChatWrapper>>

    @GET("$LIVE/xlive/web-interface/v1/index/getList?platform=web")
    fun getLiveList(): Call<BaseResponse<LiveListWrapper>>

    @GET("$LIVE/room/v1/Room/get_info")
    fun getLiveRoom(@Query("room_id") room: Long): Call<BaseResponse<LiveRoomModel>>

    /** Asks for FLV with H.264, which every device plays. */
    @GET(
        "$LIVE/xlive/web-room/v2/index/getRoomPlayInfo?platform=web&protocol=0&format=0&codec=0"
    )
    fun getLiveUrl(@Query("room_id") room: Long, @Query("qn") quality: Int): Call<JsonObject>

    @GET("https://www.bilibili.com/")
    fun getMainPage(): Call<String>

    @GET("x/space/bangumi/follow/list?follow_status=0")
    fun getMyFollowingSeries(
        @Query("type") type: Int,
        @Query("pn") page: Int,
        @Query("ps") size: Int,
        @Query("vmid") user: Long,
        @Query("ts") now: Long
    ): Call<BaseResponse<MyFollowingResponseWrapper>>

    @GET("x/player/v2")
    fun getPlayerInfo(
        @Query("aid") aid: Long?,
        @Query("bvid") bvid: String?,
        @Query("cid") cid: Long
    ): Call<BaseResponse<PlayerInfoDataWrapper>>

    @GET("x/player/wbi/v2")
    fun getPlayerInfoWbi(
        @QueryMap query: Map<String, String>
    ): Call<BaseResponse<PlayerInfoDataWrapper>>

    @GET("$PASSPORT/x/passport-login/web/qrcode/generate")
    fun getQRLoginInfo(): Call<BaseResponse<ScanQrModel>>

    @GET("x/web-interface/popular/precious?page=1&page_size=100")
    fun getPrecious(): Call<BaseResponse<ListDataModel<VideoModel>>>

    @GET("x/web-interface/popular/series/one")
    fun getWeek(@QueryMap query: Map<String, String>): Call<BaseResponse<ListDataModel<VideoModel>>>

    @GET("x/web-interface/popular/series/list")
    fun getWeeks(): Call<BaseResponse<ListDataModel<WeekModel>>>

    @GET("x/web-interface/ranking/v2")
    @Headers("Referer: https://www.bilibili.com/v/popular/rank/all")
    fun getRanking(
        @QueryMap query: Map<String, String>
    ): Call<BaseResponse<ListDataModel<VideoModel>>>

    @GET("x/web-interface/index/top/feed/rcmd?feed_version=V1&plat=1")
    fun getRecommendVideos(
        @Query("fresh_idx") page: Int,
        @Query("fresh_type") type: Int,
        @Query("ps") size: Int
    ): Call<BaseResponse<RecommendListDataModel<VideoModel>>>

    @GET("$SEARCH/hotword")
    fun getSearchHotWord(): Call<HotWordWrapper>

    @GET("$SEARCH/suggest?main_ver=v1")
    fun getSearchSuggest(@Query("term") term: String): Call<Base2Response<SearchSuggestWrapper>>

    @GET("pgc/season/rank/web/list?day=3")
    fun getSeriesRanking(@Query("season_type") type: Int): Call<BaseResponse<GetAllSeriesWrapper>>

    @GET("pgc/web/timeline?types=1&before=6&after=6")
    fun getSeriesTimeLine(): Call<GetTimeLineWrapper>

    @GET
    fun getSubtitle(@Url url: String): Call<SubtitleResponse>

    @GET("x/web-interface/nav")
    fun getUserDetailInfo(): Call<BaseResponse<UserDetailInfoModel>>

    @GET("x/space/arc/list")
    fun getUserDynamic(
        @Query("mid") user: String,
        @Query("pn") page: Int,
        @Query("ps") size: Int
    ): Call<BaseResponse<UserDynamicResponse>>

    @GET("x/space/wbi/acc/info")
    fun getUserSpace(@QueryMap query: Map<String, String>): Call<BaseResponse<UserSpaceInfo>>

    @GET("x/web-interface/nav/stat")
    fun getUserStat(): Call<BaseResponse<UserStatModel>>

    @GET("x/v2/dm/web/seg.so")
    fun getVideoCommentWbi(@QueryMap query: Map<String, String>): Call<DanmakuSegment>

    @GET("x/web-interface/view/detail")
    fun getVideoDetail(
        @Query("aid") aid: Long?,
        @Query("bvid") bvid: String?
    ): Call<BaseResponse<VideoDetailModel>>

    @GET("pgc/view/web/season")
    fun getVideoEpisodes(
        @Query("season_id") season: Long?,
        @Query("ep_id") episode: Long?
    ): Call<Base2Response<EpisodesDetailModel>>

    @GET("x/player/playurl?fnver=0")
    fun getVideoPlayInfo(
        @Query("avid") aid: Long?,
        @Query("bvid") bvid: String?,
        @Query("cid") cid: Long,
        @Query("qn") quality: Int,
        @Query("fnval") formats: Int,
        @Query("fourk") ultraHd: Int
    ): Call<BaseResponse<PlayInfoModel>>

    @GET("x/player/wbi/playurl?voice_balance=1&gaia_source=pre-load&isGaiaAvoided=true")
    fun getVideoPlayInfoWbi(@QueryMap query: Map<String, String>): Call<BaseResponse<PlayInfoModel>>

    @GET("pgc/player/web/v2/playurl")
    fun getVideoPlayPgcInfo(
        @QueryMap query: Map<String, String>,
        @Header("Referer") referer: String
    ): Call<JsonObject>

    @GET("x/player/pagelist")
    fun getVideoPv(
        @Query("aid") aid: Long?,
        @Query("bvid") bvid: String?
    ): Call<BaseResponse<List<VideoPvModel>>>

    @GET("x/player/online/total")
    fun getWatchingNumber(
        @Query("aid") aid: Long?,
        @Query("bvid") bvid: String?,
        @Query("cid") cid: Long
    ): Call<BaseResponse<WatchingTotalNumberModel>>

    @GET("x/web-interface/zone")
    fun getZoneInfo(): Call<BaseResponse<ZoneModel>>

    @POST("x/web-interface/coin/add")
    fun giveCoin(@Body form: RequestBody): Call<BaseResponse<GiveCoinResultModel>>

    @GET("x/v2/fav/video/favoured")
    fun hasCollection(@Query("aid") aid: Long): Call<BaseResponse<CheckFavoriteModel>>

    @GET("x/web-interface/archive/coins")
    fun hasGiveCoin(
        @Query("aid") aid: Long?,
        @Query("bvid") bvid: String?
    ): Call<BaseResponse<CheckGiveCoinModel>>

    @GET("x/web-interface/archive/has/like")
    fun hasLike(@Query("aid") aid: Long?, @Query("bvid") bvid: String?): Call<BaseResponse<Int>>

    @GET("x/web-interface/archive/relation")
    fun getSeasonFav(
        @Query("aid") aid: Long?,
        @Query("bvid") bvid: String?
    ): Call<BaseResponse<SeasonFavModel>>

    @POST("x/web-interface/archive/like")
    fun like(@Body form: RequestBody): Call<BaseResponse<Int>>

    @POST("x/click-interface/web/heartbeat")
    fun playHeartbeat(@Body form: RequestBody): Call<BaseResponse<String>>

    @POST
    fun postForm(@Url path: String, @Body form: RequestBody): Call<BaseBaseResponse>

    @GET("x/web-interface/search/all/v2?platform=pc&highlight=0&page_size=20&page=1")
    fun searchAll(@Query("keyword") keyword: String): Call<BaseResponse<SearchAllResponseData>>

    @GET("x/web-interface/wbi/search/type")
    fun searchByTypeWbi(
        @QueryMap query: Map<String, String>
    ): Call<BaseResponse<SearchResponseWrapper>>

    @POST("$PASSPORT/login/exit/v2")
    fun signOut(@Body form: RequestBody): Call<BaseResponse<SignOutModel>>

    @POST("x/web-interface/archive/like/triple")
    fun tripleAction(@Body form: RequestBody): Call<BaseResponse<TripleActionResultModel>>

    @POST("x/relation/modify")
    fun userRelationModify(@Body form: RequestBody): Call<BaseBaseResponse>
}
