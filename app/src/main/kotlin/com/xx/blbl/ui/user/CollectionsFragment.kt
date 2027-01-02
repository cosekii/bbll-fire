@file:Suppress("DEPRECATION")

package com.xx.blbl.ui.user

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.network.response.SeasonFavModel
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.VideosAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.ScreenEvents

private const val COLLECTIONS = 20
private const val VIDEOS = 30

/** Season id and 1 (subscribed) or 0 (not subscribed), as `<name>|<id>|<state>`. */
const val SEASON_SUBSCRIBE_CHANGED = "seasonSubscribeChanged"

/** The collections of a user. */
class CollectionsFragment : PagedListFragment<CollectionModel>() {
    /** List data has no subscribe state; long press offers subscribing without claiming it. */
    private var seasonBusy = false

    override fun hasToolbar() = true

    override fun createAdapter() = CardAdapter(::CollectionCard) { context, collection, _ ->
        ScreenNavigator.openCollection(context, collection)
    }

    override fun askOnLongPress(item: CollectionModel): Boolean {
        if (item.season_id <= 0L || seasonBusy) return true
        AlertDialog.Builder(requireContext())
            .setTitle(item.name)
            .setItems(arrayOf(getString(R.string.subscriptions))) { _, _ -> subscribeSeason(item) }
            .show()
        return true
    }

    private fun subscribeSeason(item: CollectionModel) {
        val context = requireContext()
        if (!applicationState().signedIn) {
            UiSupport.toast(context, getString(R.string.need_sign_in))
            return
        }
        seasonBusy = true
        val asking = screenView
        AppController.network().postForm(
            arrayOf(
                "x/v3/fav/season/fav",
                "platform",
                "web",
                "season_id",
                item.season_id.toString()
            ),
            answer(
                { error -> finishSubscribe(asking, item.season_id, error) },
                { result: BaseBaseResponse? ->
                    finishSubscribe(asking, item.season_id, ApiFailure.fromResponse(result))
                }
            )
        )
    }

    private fun finishSubscribe(asking: View?, seasonId: Long, error: Throwable?) {
        runOnMain {
            seasonBusy = false
            if (error == null) ScreenEvents.post("$SEASON_SUBSCRIBE_CHANGED|$seasonId|1")
            if (!isAdded || screenView !== asking) return@runOnMain
            val context = requireContext()
            val message = error?.let { RequestMessages.error(context, it) }
                ?: getString(R.string.season_subscribe_done)
            UiSupport.toast(context, message)
        }
    }

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle(getString(R.string.collections))
    }

    override fun loadPage(page: Int) {
        if (page == 1) setLoading(true)
        val user = arguments?.getString("userId").orEmpty()
        load(page, {
            AppController.network().getCollections(user, page, COLLECTIONS, it)
        }) { answer: CollectionsResponse? ->
            val lists = answer?.items_lists
            val found = lists?.seasons_list.orEmpty() + lists?.series_list.orEmpty()
            val more = (lists?.page?.total ?: 0) > page * COLLECTIONS
            showItems(page, found.mapNotNull { it.meta }, more)
            if (page == 1) focusFirst()
        }
    }
}

/** The videos of one collection. */
class CollectionFragment : PagedListFragment<VideoModel>() {
    private val collection get() = arguments?.getSerializable("model") as CollectionModel

    /** Subscription of this season; null when unknown. */
    private var seasonFav: Boolean? = null
    private var favVideo: VideoModel? = null
    private var favSignedIn = false
    private var askingFav = false
    private var favBusy = false

    override fun hasToolbar() = true

    override fun createAdapter() = VideosAdapter()

    /** Scrim under the list keeps title, UP owner and subscribe button off bright ambient covers. */
    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)
        val colors = view.context.obtainStyledAttributes(intArrayOf(R.attr.tvSettingsScrim))
        val scrim = colors.getColor(0, 0)
        colors.recycle()
        view.background = scrim.toDrawable()
    }

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle(collection.name)
        seasonFav = null
        favVideo = null
        favSignedIn = applicationState().signedIn
        showFavButton()
        favButton()?.setOnClickListener { toggleSeason() }
    }

    private fun favButton(): TextView? = screenView?.findViewById(R.id.button_group)

    private fun showFavButton() {
        val button = favButton() ?: return
        val state = seasonFav
        when {
            collection.season_id <= 0L -> button.isVisible = false

            !applicationState().signedIn -> {
                button.isVisible = true
                button.setText(R.string.subscriptions)
                button.setBackgroundResource(R.drawable.button_common)
            }

            state == null -> button.isVisible = false

            else -> {
                button.isVisible = true
                button.setText(if (state) R.string.season_subscribed else R.string.subscriptions)
                button.setBackgroundResource(
                    if (state) R.drawable.button_common_2 else R.drawable.button_common
                )
            }
        }
    }

    private fun askSeasonFav(archives: List<VideoModel?>?) {
        favVideo = archives.orEmpty().firstOrNull { it != null && it.aid != 0L }
        favVideo?.let(::askSeasonFav)
    }

    private fun askSeasonFav(video: VideoModel) {
        val seasonId = collection.season_id
        if (seasonId <= 0L || !applicationState().signedIn || askingFav || favBusy) return
        askingFav = true
        val asking = screenView
        AppController.network().getSeasonFav(
            video.aid,
            video.bvid,
            answer(
                { favStateAnswered(asking, null) },
                { response: BaseResponse<SeasonFavModel>? ->
                    favStateAnswered(asking, response?.takeIf { it.code == 0 }?.data?.season_fav)
                }
            )
        )
    }

    // signIn arrives before AccountRefresh confirms the account and posts updateUserInfo.
    override fun onMessageEvent(event: String) {
        super.onMessageEvent(event)
        if (event == "signIn" || event == "updateUserInfo" || event == "signOut") syncSignIn()
    }

    override fun screenHiddenChanged(hidden: Boolean) {
        super.screenHiddenChanged(hidden)
        if (!hidden) syncSignIn()
    }

    private fun syncSignIn() {
        if (isHidden) return
        val signedIn = applicationState().signedIn
        if (signedIn == favSignedIn) return
        favSignedIn = signedIn
        seasonFav = null
        showFavButton()
        if (signedIn) favVideo?.let(::askSeasonFav)
    }

    private fun favStateAnswered(asking: View?, fav: Boolean?) {
        runOnMain {
            askingFav = false
            if (!isAdded || screenView !== asking || favBusy) return@runOnMain
            seasonFav = fav
            showFavButton()
        }
    }

    private fun toggleSeason() {
        val context = requireContext()
        if (!applicationState().signedIn) {
            UiSupport.toast(context, getString(R.string.need_sign_in))
            return
        }
        val state = seasonFav ?: return
        val seasonId = collection.season_id
        if (favBusy || seasonId <= 0L) return
        val next = !state
        favBusy = true
        val asking = screenView
        AppController.network().postForm(
            arrayOf(
                if (next) "x/v3/fav/season/fav" else "x/v3/fav/season/unfav",
                "platform",
                "web",
                "season_id",
                seasonId.toString()
            ),
            answer(
                { error -> favChanged(asking, seasonId, next, error) },
                { result: BaseBaseResponse? ->
                    favChanged(asking, seasonId, next, ApiFailure.fromResponse(result))
                }
            )
        )
    }

    private fun favChanged(asking: View?, seasonId: Long, next: Boolean, error: Throwable?) {
        runOnMain {
            favBusy = false
            if (error == null) {
                ScreenEvents.post("$SEASON_SUBSCRIBE_CHANGED|$seasonId|${if (next) 1 else 0}")
            }
            if (!isAdded || screenView !== asking) return@runOnMain
            val context = requireContext()
            if (error != null) {
                UiSupport.toast(context, RequestMessages.error(context, error))
                return@runOnMain
            }
            seasonFav = next
            showFavButton()
        }
    }

    override fun loadPage(page: Int) {
        if (page == 1) setLoading(true)
        load(page, {
            AppController.network().getCollectionVideos(collection, page, VIDEOS, it)
        }) { answer: CollectionVideosResponse? ->
            showItems(page, answer?.archives, (answer?.page?.total ?: 0) > page * VIDEOS)
            if (page == 1) {
                focusFirst()
                askSeasonFav(answer?.archives)
            }
        }
    }
}

internal fun PagedListFragment<*>.focusFirst() {
    if (listAdapter?.items?.isNotEmpty() ==
        true
    ) {
        RecyclerFocus.request(checkNotNull(recyclerView), 0)
    }
}

private class CollectionCard(parent: ViewGroup) :
    Card<CollectionModel>(parent, R.layout.cell_folder) {
    override fun bind(item: CollectionModel) {
        itemView.findViewById<TextView>(R.id.textView).text = item.name
        val videos = "${item.total}个视频"
        itemView.findViewById<TextView>(R.id.text_sub).text = videos
        ImageLoader.loadThumbnail(item.cover.orEmpty(), itemView.findViewById(R.id.imageView))
    }
}
