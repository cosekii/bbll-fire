package com.xx.blbl.ui.user

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.edit
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.favorite.FavoriteFolderModel
import com.xx.blbl.model.favorite.FolderDetailModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment

private val RELOADS =
    setOf("signIn", "updateUserInfo", "signOut", "clickTab4", "clickTopTab0", "keyMenuPress")

private fun coverKey(folder: Long) = "fav$folder"

/** The list of folders comes without covers, so the last known ones are kept. */
internal fun keepCover(context: Context, folder: Long, cover: String?) =
    Look.prefs(context).edit { putString(coverKey(folder), cover) }

/** The folders of favourites. */
class FavoriteFoldersFragment : PagedListFragment<FavoriteFolderModel>() {
    override fun cacheKey() = "collectionCacheList"

    override fun createAdapter() = CardAdapter(::FolderCard) { context, folder, _ ->
        ScreenNavigator.openFavorites(context, folder)
    }

    override fun itemKey(item: FavoriteFolderModel) = item.id

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setHasMore(false)
    }

    override fun loadPage(page: Int) {
        if (!applicationState().signedIn) return showSignIn()
        setLoading(true)
        load(page, {
            AppController.network().getFavoriteFolders(applicationState().userId, null, it)
        }, {
            setHasMore(false)
            showNetworkError()
        }) { answer: FavoriteFoldersWrapper? ->
            val folders = answer?.list ?: return@load
            val covers = Look.prefs(requireContext())
            for (folder in folders) {
                val cover = covers.getString(coverKey(folder.id), "")
                if (!cover.isNullOrEmpty()) folder.imageUrl = cover
            }
            showItems(page, folders, false)
        }
    }

    override fun onMessageEvent(event: String) {
        if (event in RELOADS && !isHidden) refresh()
    }
}

private class FolderCard(parent: ViewGroup) :
    Card<FavoriteFolderModel>(parent, R.layout.cell_folder) {
    private val cover: ImageView = itemView.findViewById(R.id.imageView)
    private val title: TextView = itemView.findViewById(R.id.textView)
    private val count: TextView = itemView.findViewById(R.id.text_sub)
    private var folder: FavoriteFolderModel? = null

    override fun bind(item: FavoriteFolderModel) {
        folder = item
        title.text = item.title
        val videos = "${item.media_count}个内容"
        count.text = videos
        val known = item.imageUrl
        if (!known.isNullOrEmpty()) {
            ImageLoader.loadThumbnail(known, cover)
        } else if (item.media_count > 0) {
            findCover(item)
        }
    }

    private fun findCover(item: FavoriteFolderModel) = AppController.network().getFavoriteDetail(
        item.id,
        object : NetResultCallback<BaseResponse<FolderDetailModel>> {
            override fun onResponse(value: BaseResponse<FolderDetailModel>?) {
                val found = value?.data?.cover ?: return
                keepCover(itemView.context, item.id, found)
                item.imageUrl = found
                if (folder === item) ImageLoader.loadThumbnail(found, cover)
            }

            override fun onFailure(error: Throwable?) = Unit
        }
    )
}
