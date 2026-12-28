package com.xx.blbl.ui.navigation

import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import androidx.core.os.bundleOf
import com.xx.blbl.AppController
import com.xx.blbl.model.favorite.FavoriteFolderModel
import com.xx.blbl.model.live.LiveAreaCategory
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.TagModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.platform.VideoModelMapper
import com.xx.blbl.ui.MainActivity
import java.io.Serializable
import java.net.MalformedURLException
import java.net.URL

/** Opens pages by name, with the arguments that each one reads. */
object ScreenNavigator {
    private tailrec fun activity(context: Context?): MainActivity? = when (context) {
        is MainActivity -> context
        is ContextWrapper -> activity(context.baseContext)
        else -> null
    }

    private fun MainActivity.open(page: String, tag: String, arguments: Bundle) {
        val fragment = supportFragmentManager.fragmentFactory
            .instantiate(classLoader, "com.xx.blbl.ui.$page")
        fragment.arguments = arguments
        showScreen(fragment, tag)
    }

    private fun showsDetails() = AppController.state().showVideoDetails

    private fun MainActivity.openVideo(details: Boolean, arguments: Bundle) = if (details) {
        open("catalog.VideoDetailFragment", "videoDetail", arguments)
    } else {
        open("playback.PlaybackFragment", "videoPlayer", arguments)
    }

    @JvmStatic
    fun openVideo(context: Context?, model: VideoModel, showDetails: Boolean) {
        activity(context)?.openVideo(showDetails && showsDetails(), bundleOf("model" to model))
    }

    @JvmStatic
    fun openPlaylist(
        context: Context?,
        model: VideoModel,
        list: List<VideoModel>,
        showDetails: Boolean
    ) {
        val arguments = bundleOf("model" to model, "list" to list as Serializable)
        activity(context)?.openVideo(showDetails && showsDetails(), arguments)
    }

    fun resumeVideo(context: Context?, model: VideoModel, progressMs: Long) {
        activity(context)?.openVideo(false, bundleOf("model" to model, "progress" to progressMs))
    }

    private fun HistoryVideoModel.url() = try {
        URL(uri)
    } catch (_: MalformedURLException) {
        null
    }

    private fun HistoryVideoModel.seasonId(): Long? {
        val name = url()?.path?.substringAfterLast('/')
        return name?.takeIf { it.startsWith("ss") }?.removePrefix("ss")?.toLongOrNull()
    }

    /** Calls [openVideo] with whether to show the details first, unless [model] is a series. */
    private fun openHistory(
        context: Context?,
        model: HistoryVideoModel,
        openVideo: MainActivity.(details: Boolean) -> Unit
    ) {
        val seasonId = model.seasonId()
        if (seasonId != null) {
            openSeries(context, seasonId, null, model.title)
        } else {
            val live = model.url()?.host.orEmpty().startsWith("live")
            activity(context)?.openVideo(showsDetails() && !live)
        }
    }

    @JvmStatic
    fun openHistoryVideo(context: Context?, model: HistoryVideoModel) =
        openHistory(context, model) { details ->
            val arguments = bundleOf("model" to VideoModelMapper.fromHistory(model))
            if (!details) arguments.putLong("progress", model.progress * 1000L)
            openVideo(details, arguments)
        }

    @JvmStatic
    fun openHistoryPlaylist(
        context: Context?,
        model: HistoryVideoModel,
        history: ArrayList<HistoryVideoModel>
    ) = openHistory(context, model) { details ->
        val arguments = bundleOf(
            "model" to VideoModelMapper.fromHistory(model),
            "list" to VideoModelMapper.fromHistoryList(history)
        )
        openVideo(details, arguments)
    }

    @JvmStatic
    fun openSeries(context: Context?, seasonId: Long, episodeId: Long?, title: String?) {
        val arguments = bundleOf("seasonId" to seasonId, "title" to title)
        if (episodeId != null) arguments.putLong("episodeId", episodeId)
        activity(context)?.open("catalog.SeriesDetailFragment", "seriesDetail", arguments)
    }

    /** The index of one kind of series, see `SeriesTypeEnum`. */
    fun openSeriesIndex(context: Context?, type: Int) {
        activity(context)
            ?.open("catalog.SeriesBrowserFragment", "allSeries", bundleOf("seasonType" to type))
    }

    fun openLiveArea(context: Context?, area: LiveAreaCategory) {
        val arguments = bundleOf(
            "areaId" to area.run { if (area_v2_id != 0L) area_v2_id else id },
            "areaParentId" to area.run {
                if (area_v2_parent_id != 0L) area_v2_parent_id else parent_id
            },
            "title" to area.name.orEmpty().ifEmpty { area.title }
        )
        activity(context)?.open("live.LiveAreaFragment", "liveCategoryDetail", arguments)
    }

    fun openFavorites(context: Context?, folder: FavoriteFolderModel) {
        val arguments = bundleOf("id" to folder.id, "title" to folder.title)
        activity(context)?.open("user.FavoriteFolderFragment", "favoriteDetail", arguments)
    }

    /** Someone else's folder, which the user can't change. */
    fun openSharedFavorites(context: Context?, id: Long, title: String?) {
        val arguments = bundleOf("id" to id, "title" to title, "shared" to true)
        activity(context)?.open("user.FavoriteFolderFragment", "favoriteDetail", arguments)
    }

    fun openCollections(context: Context?, userId: String) {
        val arguments = bundleOf("userId" to userId)
        activity(context)?.open("user.CollectionsFragment", "collections", arguments)
    }

    fun openPosts(context: Context?, userId: String) {
        val arguments = bundleOf("userId" to userId)
        activity(context)?.open("user.PostsFragment", "posts", arguments)
    }

    fun openHistorySearch(context: Context?, keyword: String) {
        val arguments = bundleOf("keyword" to keyword)
        activity(context)?.open("user.HistorySearchFragment", "historySearch", arguments)
    }

    fun openUserSearch(context: Context?, userId: String, name: String, keyword: String) {
        val arguments = bundleOf("userId" to userId, "name" to name, "keyword" to keyword)
        activity(context)?.open("user.UserSearchFragment", "userSearch", arguments)
    }

    fun openCollection(context: Context?, collection: CollectionModel) {
        val arguments = bundleOf("model" to collection)
        activity(context)?.open("user.CollectionFragment", "collection", arguments)
    }

    fun openTag(context: Context?, tag: TagModel) {
        val arguments = bundleOf("keyword" to tag.tag_name)
        activity(context)?.open("search.ClassicSearchFragment", "search", arguments)
    }

    @JvmStatic
    fun openRelationships(type: Int, context: Context?, userId: String) {
        val arguments = bundleOf("userId" to userId, "type" to type)
        activity(context)
            ?.open("user.RelationshipListFragment", "followingFollowerUser", arguments)
    }

    @JvmStatic
    fun openUserSpace(context: Context?, mid: String, name: String, avatar: String) {
        val arguments = bundleOf("mid" to mid, "name" to name, "avatar" to avatar)
        activity(context)?.open("user.UserSpaceFragment", "userSpace", arguments)
    }
}
