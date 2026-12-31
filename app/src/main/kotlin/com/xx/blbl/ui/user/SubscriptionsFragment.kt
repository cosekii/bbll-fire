package com.xx.blbl.ui.user

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.SubscriptionModel
import com.xx.blbl.network.response.SubscriptionsResponse
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.ScreenEvents

private const val PAGE = 20
private const val SEASON_TYPE = 21
private val RELOADS = setOf("signIn", "updateUserInfo", "signOut", "clickTab4", "clickTopTab5")

/** The collections, and the folders of other people, that the user subscribed to. */
class SubscriptionsFragment : PagedListFragment<SubscriptionModel>() {
    private var seasonBusy = false

    override fun cacheKey() = "subscriptionCacheList"

    override fun createAdapter() = CardAdapter(::SubscriptionCard) { context, item, _ ->
        if (item.isCollection) {
            val collection = CollectionModel().apply {
                mid = item.mid
                season_id = item.id
                name = item.title
            }
            ScreenNavigator.openCollection(context, collection)
        } else {
            ScreenNavigator.openSharedFavorites(context, item.id, item.title)
        }
    }

    override fun itemKey(item: SubscriptionModel) = item.type to item.id

    override fun followChangeEvent() = SEASON_SUBSCRIBE_CHANGED

    override fun followRowId(item: SubscriptionModel) = item.type to item.id

    override fun followEventId(part: String) = part.toLongOrNull()?.let { SEASON_TYPE to it }

    // Only season cards have a menu; a folder card consumes long press so it does not open.
    override fun askOnLongPress(item: SubscriptionModel): Boolean {
        if (!item.isCollection || seasonBusy) return true
        AlertDialog.Builder(requireContext())
            .setTitle(item.title)
            .setItems(arrayOf(getString(R.string.unsubscribe_season))) { _, _ ->
                cancelSeason(item)
            }
            .show()
        return true
    }

    private fun cancelSeason(item: SubscriptionModel) {
        val context = requireContext()
        if (!applicationState().signedIn) {
            UiSupport.toast(context, getString(R.string.need_sign_in))
            return
        }
        seasonBusy = true
        val asking = screenView
        AppController.network().postForm(
            arrayOf("x/v3/fav/season/unfav", "platform", "web", "season_id", item.id.toString()),
            answer(
                { error -> seasonCancelled(asking, item, error) },
                { result: BaseBaseResponse? ->
                    seasonCancelled(asking, item, ApiFailure.fromResponse(result))
                }
            )
        )
    }

    private fun seasonCancelled(asking: View?, item: SubscriptionModel, error: Throwable?) {
        runOnMain {
            seasonBusy = false
            if (error == null) ScreenEvents.post("$SEASON_SUBSCRIBE_CHANGED|${item.id}|0")
            if (!isAdded || screenView !== asking) return@runOnMain
            val context = requireContext()
            if (error != null) {
                UiSupport.toast(context, RequestMessages.error(context, error))
                return@runOnMain
            }
            dropItem(item)
        }
    }

    override fun wanted(items: List<SubscriptionModel>) = items.filter { it.state == 0 }

    override fun loadPage(page: Int) {
        if (!applicationState().signedIn) return showSignIn()
        if (page == 1) setLoading(true)
        load(page, {
            AppController.network().getSubscriptions(applicationState().userId, page, PAGE, it)
        }) { answer: SubscriptionsResponse? ->
            showItems(page, answer?.list, answer?.has_more == true)
        }
    }

    override fun onMessageEvent(event: String) {
        super.onMessageEvent(event)
        if (event in RELOADS && !isHidden) refresh()
    }
}

private class SubscriptionCard(parent: ViewGroup) :
    Card<SubscriptionModel>(parent, R.layout.cell_folder) {
    override fun bind(item: SubscriptionModel) {
        itemView.findViewById<TextView>(R.id.textView).text = item.title
        val videos = "${item.media_count}个视频"
        itemView.findViewById<TextView>(R.id.text_sub).text = videos
        ImageLoader.loadThumbnail(item.cover.orEmpty(), itemView.findViewById(R.id.imageView))
    }
}
