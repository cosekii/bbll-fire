package com.xx.blbl.ui.user

import android.view.View
import androidx.fragment.app.Fragment
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.series.SeriesModel
import com.xx.blbl.network.response.MyFollowingResponseWrapper
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.SeasonCard
import com.xx.blbl.ui.catalog.FOLLOW_SERIES_CHANGED
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment

private const val PAGE = 20
private const val FILMS = 2
private val RELOADS = setOf("clickTab4", "updateUserInfo", "signIn", "signOut")

/** The anime or the films that the account follows. */
class FollowedSeriesFragment : PagedListFragment<SeriesModel>() {
    private val type get() = arguments?.getInt("type") ?: 1

    override fun cacheKey() =
        if (type == FILMS) "followingSeriesCacheList" else "followingAnimationCacheList"

    override fun spanCount() = 6

    override fun createAdapter() = CardAdapter(
        { SeasonCard(it, R.layout.cell_movie) },
        { context, series, _ ->
            ScreenNavigator.openSeries(context, series.season_id, null, series.title)
        }
    )

    override fun reloadContent() {
        if (applicationState().signedIn) refresh() else hostActivity()?.showLogin()
    }

    override fun removalRequest(item: SeriesModel) =
        arrayOf("pgc/web/follow/del", "season_id", item.season_id.toString())

    override fun loadPage(page: Int) {
        if (!applicationState().signedIn) return showSignIn()
        load(page, {
            AppController.network()
                .getMyFollowingSeries(type, serverPage, PAGE, applicationState().userId, it)
        }) { answer: MyFollowingResponseWrapper? ->
            val series = answer?.list ?: return@load
            showItems(page, series, series.size >= PAGE)
        }
    }

    /** The latest follow state per season id while this page cannot show it yet. */
    private val pendingFollows = mutableMapOf<Long, Boolean>()

    override fun onMessageEvent(event: String) {
        val parts = event.split('|')
        if (parts.size == 3 && parts[0] == FOLLOW_SERIES_CHANGED) {
            val id = parts[1].toLongOrNull() ?: return
            val followed = when (parts[2]) {
                "1" -> true
                "0" -> false
                else -> return
            }
            pendingFollows[id] = followed
            if (!isHidden && isResumed) applyFollows(returning = false)
        } else if (event in RELOADS && !isHidden) {
            refresh()
        }
    }

    override fun screenHiddenChanged(hidden: Boolean) {
        if (!hidden && applyFollows(returning = true)) return
        super.screenHiddenChanged(hidden)
    }

    override fun screenResumed() {
        super.screenResumed()
        if (!isHidden) applyFollows(returning = false)
    }

    /** Drops the unfollowed rows on return, or reloads once when a new series is not listed yet. */
    private fun applyFollows(returning: Boolean): Boolean {
        if (pendingFollows.isEmpty()) return false
        val changes = HashMap(pendingFollows)
        pendingFollows.clear()
        val adapter = listAdapter ?: return false
        val listed = adapter.items.filterIsInstance<SeriesModel>()
        if (changes.any { (id, followed) -> followed && listed.none { it.season_id == id } }) {
            refresh()
            return false
        }
        val gone = listed.filter { changes[it.season_id] == false }
        if (gone.isEmpty()) return false
        val list = recyclerView
        val root = generateSequence<Fragment>(this) { it.parentFragment }.last().view
        val anchor =
            if (returning) root?.getTag(R.id.container) as? View else list?.focusedChild
        val oldPos =
            anchor?.let { list?.findContainingViewHolder(it)?.bindingAdapterPosition } ?: -1
        gone.forEach(::dropItem)
        if (oldPos >= 0) {
            if (returning) root?.setTag(R.id.container, null)
            adapter.lastFocusedItem = null
            list?.let { RecyclerFocus.request(it, minOf(oldPos, adapter.items.lastIndex)) }
        }
        return true
    }
}
