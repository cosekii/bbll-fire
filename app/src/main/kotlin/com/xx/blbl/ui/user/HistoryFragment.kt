package com.xx.blbl.ui.user

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.network.response.HistoryListResponse
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.WatchedCard
import com.xx.blbl.ui.card.openWatched
import com.xx.blbl.ui.screen.PagedListFragment

private const val PAGE = 20
private val RELOADS =
    setOf("signIn", "updateUserInfo", "signOut", "clickTab4", "clickTopTab0", "keyMenuPress")

/** What the account watched, on any device. */
class HistoryFragment : PagedListFragment<HistoryVideoModel>() {
    /** When the last loaded video was watched; the next page holds older ones. */
    private var oldest = 0L

    override fun cacheKey() = "historyCacheList"

    override fun createAdapter() = CardAdapter(::WatchedCard, ::openWatched)

    override fun removalRequest(item: HistoryVideoModel) = removal(item)

    override fun loadPage(page: Int) {
        if (!applicationState().signedIn) return showSignIn()
        if (page == 1) oldest = 0
        ask(page)
    }

    private fun ask(page: Int) {
        load(page, {
            AppController.network().getHistory(oldest, PAGE, it)
        }) { answer: HistoryListResponse? ->
            val all = answer?.list.orEmpty()
            val more = all.size >= PAGE
            oldest = all.lastOrNull()?.view_at ?: 0
            val videos = all.filter(::isVideo)
            if (videos.isEmpty() && more) ask(page) else showItems(page, videos, more)
        }
    }

    override fun onMessageEvent(event: String) {
        if (event in RELOADS && !isHidden) refresh()
        val played = event.split('|')
        if (played.size == 4 && played[0] == "playUgc") {
            val (oid, cid, progress) = played.drop(1).map { it.toLongOrNull() ?: return }
            moveToTop(oid, cid, progress / 1000)
        }
    }

    private fun moveToTop(oid: Long, cid: Long, progress: Long) {
        val adapter = listAdapter ?: return
        val position =
            adapter.items.indexOfFirst { (it as HistoryVideoModel).history?.oid == oid }
        if (position < 0) return
        val video = adapter.items.removeAt(position) as HistoryVideoModel
        video.history?.cid = cid
        video.progress = progress
        adapter.items.add(0, video)
        adapter.notifyItemMoved(position, 0)
        adapter.notifyItemChanged(0)
    }
}

/** What the account watched that matches a keyword. */
class HistorySearchFragment : PagedListFragment<HistoryVideoModel>() {
    private val keyword get() = arguments?.getString("keyword").orEmpty()

    override fun hasToolbar() = true

    override fun createAdapter() = CardAdapter(::WatchedCard, ::openWatched)

    override fun removalRequest(item: HistoryVideoModel) = removal(item)

    override fun wanted(items: List<HistoryVideoModel>) = items.filter(::isVideo)

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle(getString(R.string.history_with, keyword))
    }

    override fun loadPage(page: Int) {
        if (page == 1) setLoading(true)
        load(page, {
            AppController.network().searchHistory(keyword, page, it)
        }) { answer: HistoryListResponse? ->
            showItems(page, answer?.list, answer?.has_more == true)
            if (page == 1) focusFirst()
        }
    }
}

/** Articles have several covers. */
private fun isVideo(item: HistoryVideoModel) = item.covers == null

private fun removal(item: HistoryVideoModel): Array<String>? {
    val history = item.history ?: return null
    // Episodes are filed under their season (kid), everything else under its own id.
    val id = if (history.business == "pgc") item.kid else history.oid
    return arrayOf("x/v2/history/delete", "kid", "${history.business}_$id")
}
