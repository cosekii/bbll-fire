package com.xx.blbl.ui.user

import android.view.ViewGroup
import android.widget.TextView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.SubscriptionModel
import com.xx.blbl.network.response.SubscriptionsResponse
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment

private const val PAGE = 20
private val RELOADS = setOf("signIn", "updateUserInfo", "signOut", "clickTab4", "clickTopTab5")

/** The collections, and the folders of other people, that the user subscribed to. */
class SubscriptionsFragment : PagedListFragment<SubscriptionModel>() {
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

    // Subscriptions cannot be removed on TV; consuming long press stops it from opening.
    override fun askOnLongPress(item: SubscriptionModel) = true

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
