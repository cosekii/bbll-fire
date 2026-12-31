@file:Suppress("DEPRECATION")

package com.xx.blbl.ui.user

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.VideosAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment

private const val COLLECTIONS = 20
private const val VIDEOS = 30

/** The collections of a user. */
class CollectionsFragment : PagedListFragment<CollectionModel>() {
    override fun hasToolbar() = true

    override fun createAdapter() = CardAdapter(::CollectionCard) { context, collection, _ ->
        ScreenNavigator.openCollection(context, collection)
    }

    // No collection menu on TV; consuming long press stops it from opening the detail.
    override fun askOnLongPress(item: CollectionModel) = true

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

    override fun hasToolbar() = true

    override fun createAdapter() = VideosAdapter()

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle(collection.name)
    }

    override fun loadPage(page: Int) {
        if (page == 1) setLoading(true)
        load(page, {
            AppController.network().getCollectionVideos(collection, page, VIDEOS, it)
        }) { answer: CollectionVideosResponse? ->
            showItems(page, answer?.archives, (answer?.page?.total ?: 0) > page * VIDEOS)
            if (page == 1) focusFirst()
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
