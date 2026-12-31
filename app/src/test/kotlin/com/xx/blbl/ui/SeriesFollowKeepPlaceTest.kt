package com.xx.blbl.ui

import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.viewpager.widget.ViewPager
import com.xx.blbl.R
import com.xx.blbl.model.series.CheckUserSeriesResult
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.series.FollowSeriesResult
import com.xx.blbl.model.series.SeriesModel
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.MyFollowingResponseWrapper
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.user.FollowedSeriesFragment
import com.xx.blbl.ui.user.MyLibraryFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SERIES_LIST = "getMyFollowingSeries"
private const val DETAIL = "getVideoEpisodes"
private const val STATE = "checkSeriesUserState"

/** Unfollowing a series keeps the followed list's position and focus, and refollowing keeps the row. */
class SeriesFollowKeepPlaceTest : ListTest() {
    private val served = mutableMapOf<Int, Int>()

    private fun openList(type: Int = 1): FollowedSeriesFragment = show(
        FollowedSeriesFragment().apply { arguments = bundleOf("type" to type) }
    )

    private fun requests(type: Int = 1) = asked(SERIES_LIST).filter { it[0] == type }

    private fun pageOnes() = requests().count { it[1] == 1 }

    @Suppress("UNCHECKED_CAST")
    private fun serveSeries(ids: List<Long>, type: Int = 1) {
        val calls = requests(type)
        val start = served[type] ?: 0
        for (i in start until calls.size) {
            val call = calls[i]
            val page = call[1] as Int
            val slice = ids.drop((page - 1) * 20).take(20)
            val rows = slice.joinToString(",") { """{"season_id":$it,"title":"s$it"}""" }
            val body =
                json<BaseResponse<MyFollowingResponseWrapper>>("""{"data":{"list":[$rows]}}""")
            (call.last() as NetResultCallback<Any?>).onResponse(body)
        }
        served[type] = calls.size
        idle()
    }

    private fun loadPages(page: FollowedSeriesFragment, ids: List<Long>, count: Int) {
        serveSeries(ids)
        for (expected in 2..count) {
            page.list().scrollToPosition(page.rows.lastIndex)
            idle()
            serveSeries(ids)
            assertEquals(expected, page.pageNumber)
        }
        assertEquals(count, requests().size)
    }

    private fun FollowedSeriesFragment.names() = rows.map { (it as SeriesModel).title.orEmpty() }

    private fun FollowedSeriesFragment.focusedPos() =
        list().run { focusedChild?.let(::getChildAdapterPosition) ?: -1 }

    private fun FollowedSeriesFragment.openDetail(
        position: Int,
        follow: Int = 1,
        seasonId: Long? = null
    ): Button {
        if (seasonId != null) {
            ScreenNavigator.openSeries(requireHostActivity(), seasonId, null, "s$seasonId")
            idle()
        } else {
            val row = list().row(position)
            row.requestFocus()
            idle()
            assertEquals(position, focusedPos())
            row.performClick()
            idle()
        }
        assertTrue(isHidden)
        val manager = requireActivity().supportFragmentManager
        val detail = manager.fragments.last() as SeriesDetailFragment
        val id = seasonId ?: (rows[position] as SeriesModel).season_id
        answer(
            DETAIL,
            json<Base2Response<EpisodesDetailModel>>(
                """{"result":{"season_id":$id,"season_title":"s$id","title":"s$id"}}"""
            )
        )
        idle()
        answer(
            STATE,
            json<Base2Response<CheckUserSeriesResult>>("""{"result":{"follow":$follow}}""")
        )
        idle()
        return detail.requireView().findViewById(R.id.button_follow_series)
    }

    private fun clickFollow(button: Button, method: String, status: Int) {
        button.performClick()
        idle()
        answer(
            method,
            json<Base2Response<FollowSeriesResult>>(
                """{"result":{"status":$status,"toast":"tip"}}"""
            )
        )
        idle()
    }

    @Test
    fun unfollowOnPageThreeDropsOnlyThatRowAndKeepsFocusAndPages() = signedIn {
        account.userId = 77
        val list = openList()
        val ids = (1L..80L).toList()
        loadPages(list, ids, 3)
        assertEquals(60, list.rows.size)
        val before = list.names()
        val target = 45
        assertEquals("s46", before[target])

        val button = list.openDetail(target)
        clickFollow(button, "cancelFollowSeries", 0)
        assertEquals("hidden list is not reloaded after cancel", 1, pageOnes())
        assertEquals("row waits until returning", before, list.names())

        activity.back()
        idle()
        assertFalse(list.isHidden)
        assertEquals(before.filterIndexed { i, _ -> i != target }, list.names())
        assertEquals("focus is on the row that moved up", target, list.focusedPos())
        assertEquals("s47", list.names()[list.focusedPos()])
        assertEquals(1, pageOnes())
        assertFalse(list.showsStatus())
    }

    @Test
    fun cancelThenRefollowKeepsRowInPlaceAndFocus() = signedIn {
        account.userId = 77
        val list = openList()
        val ids = (1L..80L).toList()
        loadPages(list, ids, 3)
        val before = list.names()
        val target = 47

        val button = list.openDetail(target)
        clickFollow(button, "cancelFollowSeries", 0)
        clickFollow(button, "followSeries", 2)
        assertEquals(1, asked("cancelFollowSeries").size)
        assertEquals(1, asked("followSeries").size)

        activity.back()
        idle()
        assertFalse(list.isHidden)
        assertEquals("cancel then refollow leaves every row in place", before, list.names())
        assertEquals(target, list.focusedPos())
        assertEquals(1, pageOnes())
    }

    @Test
    fun cancelFailureKeepsListAndFocusUnchanged() = signedIn {
        account.userId = 77
        val list = openList()
        val ids = (1L..80L).toList()
        loadPages(list, ids, 3)
        val before = list.names()
        val target = 42

        val button = list.openDetail(target)
        button.performClick()
        fail("cancelFollowSeries", IOException())
        idle()
        button.performClick()
        answer("cancelFollowSeries", json<Base2Response<FollowSeriesResult>>("""{"code":-111}"""))
        idle()

        activity.back()
        idle()
        assertEquals(before, list.names())
        assertEquals(target, list.focusedPos())
        assertEquals(1, pageOnes())
        assertFalse(list.showsStatus())
    }

    @Test
    fun removingLastRowOfPageThreeFocusesNewLastRow() = signedIn {
        account.userId = 77
        val list = openList()
        val ids = (1L..45L).toList()
        loadPages(list, ids, 3)
        assertEquals(45, list.rows.size)
        assertFalse(list.hasMore())

        val button = list.openDetail(44)
        clickFollow(button, "cancelFollowSeries", 0)
        activity.back()
        idle()

        assertEquals(44, list.rows.size)
        assertEquals(43, list.focusedPos())
        assertEquals("s44", list.names()[list.focusedPos()])
        assertEquals(1, pageOnes())
        assertFalse(list.showsStatus())
    }

    @Test
    fun removingTheOnlySeriesShowsEmptyStateWithoutReload() = signedIn {
        account.userId = 77
        val list = openList()
        serveSeries(listOf(7L))
        assertEquals(listOf("s7"), list.names())

        val button = list.openDetail(0)
        clickFollow(button, "cancelFollowSeries", 0)
        activity.back()
        idle()

        assertTrue(list.rows.isEmpty())
        assertTrue(list.showsStatus())
        val label = list.requireView().findViewById<TextView>(R.id.text_error).text.toString()
        assertEquals(text(R.string.empty), label)
        assertEquals(1, requests().size)
    }

    @Test
    fun followingANewSeriesNotInListReloadsWhenBackOnTheList() = signedIn {
        account.userId = 77
        val list = openList()
        serveSeries(listOf(10L, 11L))

        val button = list.openDetail(0, follow = 0, seasonId = 99L)
        clickFollow(button, "followSeries", 2)
        assertEquals("new follow waits until returning", 1, requests().size)

        activity.back()
        idle()
        assertFalse(list.isHidden)
        assertEquals("list reloads on return for a series that was not shown", 2, requests().size)
        assertEquals(1, requests().last()[1])
        serveSeries(listOf(99L, 10L, 11L))
        assertEquals(listOf("s99", "s10", "s11"), list.names())
        assertFalse(list.showsStatus())
    }

    @Test
    fun unfollowInLibraryTabKeepsPlaceWithoutReload() = signedIn {
        account.userId = 77
        val library = show(MyLibraryFragment())
        val pager = library.requireView().findViewById<ViewPager>(R.id.viewPager)
        pager.currentItem = 2
        idle()
        val list = library.childFragmentManager.fragments
            .filterIsInstance<FollowedSeriesFragment>()
            .first { it.arguments?.getInt("type") == 1 }
        assertTrue(list.isResumed)
        serveSeries(listOf(1L, 2L, 3L))
        assertEquals(listOf("s1", "s2", "s3"), list.names())

        val button = list.openDetail(1)
        clickFollow(button, "cancelFollowSeries", 0)
        activity.back()
        idle()

        assertFalse(list.isHidden)
        assertEquals(listOf("s1", "s3"), list.names())
        assertEquals(1, list.focusedPos())
        assertEquals(1, requests(1).size)
    }
}
