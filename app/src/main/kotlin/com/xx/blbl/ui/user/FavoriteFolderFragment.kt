package com.xx.blbl.ui.user

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.network.response.FavoriteFolderDetailWrapper
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.openWatched
import com.xx.blbl.ui.screen.PagedListFragment

private const val PAGE = 20
private val RELOADS = setOf("signIn", "updateUserInfo", "signOut", "clickTab4")

/** The videos of one folder of favourites, of the user or of someone else. */
class FavoriteFolderFragment : PagedListFragment<HistoryVideoModel>() {
    private val folder get() = arguments?.getLong("id") ?: 0

    override fun hasToolbar() = true

    override fun createAdapter() = CardAdapter(::SavedCard, ::openWatched)

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle(arguments?.getString("title"))
    }

    override fun reloadContent() {
        if (applicationState().signedIn) refresh() else hostActivity()?.showLogin()
    }

    override fun removalRequest(item: HistoryVideoModel) =
        if (arguments?.getBoolean("shared") == true) {
            null
        } else {
            arrayOf(
                "x/v3/fav/resource/batch-del",
                "resources",
                "${item.id}:${item.type}",
                "media_id",
                folder.toString()
            )
        }

    override fun loadPage(page: Int) {
        if (!applicationState().signedIn) return showSignIn()
        load(page, {
            AppController.network().getFavoriteFolderDetail(folder, serverPage, PAGE, it)
        }) { answer: FavoriteFolderDetailWrapper? ->
            val videos = answer?.medias.orEmpty()
            showItems(page, videos, videos.size >= PAGE)
            if (page == 1 && videos.isNotEmpty()) {
                RecyclerFocus.request(checkNotNull(recyclerView), 0)
                val cover = videos.map { it.cover }.find { !it.isNullOrEmpty() }
                keepCover(requireContext(), folder, cover)
            }
        }
    }

    override fun onMessageEvent(event: String) {
        if (event in RELOADS && !isHidden) refresh()
    }
}

/** A favourite, with when it was saved. */
private class SavedCard(parent: ViewGroup) :
    Card<HistoryVideoModel>(parent, R.layout.cell_video) {
    private val title: TextView = itemView.findViewById(R.id.textView)
    private val savedAt: TextView = itemView.findViewById(R.id.textView_owner)
    private val duration: TextView = itemView.findViewById(R.id.text_duration)
    private val views: TextView = itemView.findViewById(R.id.text_play_count)
    private val danmaku: TextView = itemView.findViewById(R.id.text_danmaku_count)
    private val counts = listOf<View>(
        views,
        danmaku,
        itemView.findViewById(R.id.icon_play_count),
        itemView.findViewById(R.id.icon_danmaku)
    )

    init {
        itemView.findViewById<View>(R.id.image_avatar).isVisible = false
    }

    override fun bind(item: HistoryVideoModel) {
        title.text = item.title
        val time = "收藏于：${DisplayFormat.ago(item.fav_time)}"
        savedAt.text = time
        ImageLoader.loadThumbnail(item.cover.orEmpty(), itemView.findViewById(R.id.imageView))
        duration.isVisible = item.duration > 0
        duration.text = DisplayFormat.time(item.duration)
        counts.forEach { it.isVisible = item.cnt_info != null }
        item.cnt_info?.let {
            views.text = DisplayFormat.count(it.play)
            danmaku.text = DisplayFormat.count(it.danmaku)
        }
    }
}
