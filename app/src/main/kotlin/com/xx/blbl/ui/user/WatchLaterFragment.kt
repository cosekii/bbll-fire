package com.xx.blbl.ui.user

import com.xx.blbl.AppController
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.LaterWatchWrapper
import com.xx.blbl.ui.card.PUT_ASIDE
import com.xx.blbl.ui.card.VideosAdapter
import com.xx.blbl.ui.screen.PagedListFragment

private val RELOADS = setOf("signIn", "updateUserInfo", "signOut", "clickTab4", "clickTopTab4")

/** The videos that the user put aside. */
class WatchLaterFragment : PagedListFragment<VideoModel>() {
    override fun cacheKey() = "watchLaterCacheList"

    override fun createAdapter() = VideosAdapter()

    override fun removalRequest(item: VideoModel) =
        arrayOf("x/v2/history/toview/del", "aid", item.aid.toString())

    override fun loadPage(page: Int) {
        if (!applicationState().signedIn) return showSignIn()
        load(page, {
            AppController.network().getLaterWatch(it)
        }) { answer: LaterWatchWrapper? ->
            showItems(page, answer?.list, false)
            scrollToTop()
        }
    }

    override fun onMessageEvent(event: String) {
        // The user puts videos aside on other pages, which hide this one.
        if (event == PUT_ASIDE || (event in RELOADS && !isHidden)) refresh()
    }
}
