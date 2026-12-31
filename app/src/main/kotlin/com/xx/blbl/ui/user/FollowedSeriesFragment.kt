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

    override fun followChangeEvent() = FOLLOW_SERIES_CHANGED

    override fun followRowId(item: SeriesModel): Any = item.season_id

    override fun followEventId(part: String): Any? = part.toLongOrNull()

    override fun onMessageEvent(event: String) {
        super.onMessageEvent(event)
        if (event in RELOADS && !isHidden) refresh()
    }
}
