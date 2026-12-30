package com.xx.blbl.ui

import android.view.View
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.network.response.GetAllSeriesWrapper
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.network.response.MyFollowingResponseWrapper
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.ui.catalog.SeriesRankingFragment
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.user.FavoriteFoldersFragment
import com.xx.blbl.ui.user.FollowedSeriesFragment
import com.xx.blbl.ui.user.HistoryFragment
import com.xx.blbl.ui.user.MyLibraryFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HOT = "getHotVideos"
private const val HISTORY = "getHistory"

/** An answer that comes late must not take the focus from where the user is by now. */
class FocusTest : ListTest() {
    private fun focused() = activity.window.decorView.findFocus()

    @Test
    fun aHiddenPageThatFails() = signedIn {
        val page = show(HistoryFragment())
        val top = show(MainActivityTest.ButtonsPage())
        top.buttons[1].requestFocus()
        fail(HISTORY, IOException())
        idle()
        assertTrue(page.showsStatus())
        assertEquals(top.buttons[1], focused())
        leave()
        idle()
        assertEquals("something on the page has it", true, focused()?.isShown)
    }

    @Test
    fun aPageBesideThatFails() = signedIn {
        val page = show(MyLibraryFragment())
        val avatar = focused()
        assertEquals(R.id.image_avatar, avatar?.id)
        fail("getFavoriteFolders", IOException())
        idle()
        assertEquals(avatar, focused())
        fail(HISTORY, IOException())
        idle()
        val open = page.childFragmentManager.fragments.first { it is HistoryFragment }
        assertEquals("on screen it may", open.view?.findViewById(R.id.button_retry), focused())
    }

    /** Hiding the focused button would send the focus to the first one of the window. */
    @Test
    fun aRetryThatWorksGoesToTheFirstCard() {
        fail(HOT, IOException())
        idle()
        val retry = activity.findViewById<View>(R.id.button_retry)
        assertTrue(retry.isShown && retry.requestFocus())
        retry.performClick()
        val videos = """{"data":{"list":[${plain(1)},${plain(2)}]}}"""
        answer(HOT, json<BaseResponse<ListDataModel<VideoModel>>>(videos))
        idle()
        assertFalse(retry.isShown)
        val list = focused()?.let { it.parent as? RecyclerView }
        assertEquals(0, list?.run { getChildAdapterPosition(focusedChild) })
    }

    @Test
    fun aRemovalAfterTheUserMovedOn() = signedIn {
        val page = show(HistoryFragment())
        answer(HISTORY, watched((9 downTo 1).map { entry(it) }))
        idle()
        for ((next, expected) in listOf(6 to "3", 1 to "6")) {
            page.list().row(1).requestFocus()
            assertTrue(remove(page, 1))
            page.list().row(next).requestFocus()
            answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
            idle()
            assertEquals(expected, page.focused())
        }
    }

    /** Opens a page whose saved list is already on the screen, and goes to its third card. */
    private fun <T : PagedListFragment<*>> saved(page: T, list: List<*>?): T {
        account.cache.write(checkNotNull(page.cacheKey()), ArrayList(checkNotNull(list)))
        show(page)
        waitFor("shows the saved list") { page.rows.size == list.size }
        page.list().row(2).requestFocus()
        return page
    }

    private fun PagedListFragment<*>.focusedPosition() =
        list().run { focusedChild?.let(::getChildAdapterPosition) }

    private fun ids(ids: IntRange, name: String) =
        """{"data":{"list":${ids.map { """{"$name":$it,"title":"t$it"}""" }}}}"""

    /** The new list has two more in front, so the third card is the fifth. */
    @Test
    fun theAnswerKeepsTheCardOfTheSavedList() = signedIn {
        val history = saved(HistoryFragment(), watched((5 downTo 1).map { entry(it) }).data?.list)
        answer(HISTORY, watched((7 downTo 1).map { entry(it) }))
        idle()
        assertEquals("3", history.focused())
        history.refresh()
        answer(HISTORY, watched((8 downTo 1).map { entry(it) }))
        idle()
        assertEquals("a wanted refresh starts at the top", "8", history.focused())

        fun folders(ids: IntRange) = json<BaseResponse<FavoriteFoldersWrapper>>(ids(ids, "id"))
        val folders = saved(FavoriteFoldersFragment(), folders(3..7).data?.list)
        answer("getFavoriteFolders", folders(1..7))
        idle()
        assertEquals(4, folders.focusedPosition())

        fun followed(ids: IntRange) =
            json<BaseResponse<MyFollowingResponseWrapper>>(ids(ids, "season_id"))
        val series = saved(FollowedSeriesFragment(), followed(3..7).data?.list)
        answer("getMyFollowingSeries", followed(1..7))
        idle()
        assertEquals(4, series.focusedPosition())

        fun films(ids: IntRange) = json<BaseResponse<GetAllSeriesWrapper>>(ids(ids, "season_id"))
        val ranking = SeriesRankingFragment()
        ranking.arguments = bundleOf("model" to CategoryModel(2, "name"))
        saved(ranking, films(3..7).data?.list)
        answer("getSeriesRanking", films(1..7))
        idle()
        assertEquals(4, ranking.focusedPosition())
    }

    @Test
    fun theAnswerWithoutTheCardStartsAtTheTop() = signedIn {
        val page = saved(HistoryFragment(), watched((5 downTo 1).map { entry(it) }).data?.list)
        answer(HISTORY, watched((9 downTo 6).map { entry(it) }))
        idle()
        assertEquals("9", page.focused())
    }

    @Test
    fun aSpacePageMovesFocusOffTheParkingSpotOnceVideosArrive() {
        val page = show(
            UserSpaceFragment().apply {
                arguments = bundleOf("mid" to "5", "name" to "Ann", "avatar" to "//a")
            }
        )
        assertTrue(page.requireView().findViewById<View>(R.id.view_park).isFocused)
        val answer = """{"data":{"archives":[${plain(1)},${plain(2)}]}}"""
        answer("getUserDynamic", json<BaseResponse<UserDynamicResponse>>(answer))
        idle()
        val target = focused()
        assertTrue(
            "the focus lands in the user's page, not on the parking spot",
            target != null && page.list().all().any { it === target }
        )
    }
}
