package com.xx.blbl.ui

import android.widget.Button
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.model.series.CheckUserSeriesResult
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.series.FollowSeriesResult
import com.xx.blbl.model.series.SeriesModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.MyFollowingResponseWrapper
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.user.FollowedSeriesFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SERIES_LIST = "getMyFollowingSeries"
private const val DETAIL = "getVideoEpisodes"
private const val STATE = "checkSeriesUserState"

/** What following a series on its page does to the followed list underneath. */
class SeriesFollowSyncTest : ListTest() {
    private fun openList(): FollowedSeriesFragment {
        val page = show(
            FollowedSeriesFragment().apply { arguments = bundleOf("type" to 1) }
        )
        answerList("first")
        return page
    }

    private fun answerList(vararg titles: String) {
        val list = titles.joinToString(",") { """{"season_id":7,"title":"$it"}""" }
        answer(
            SERIES_LIST,
            json<BaseResponse<MyFollowingResponseWrapper>>("""{"data":{"list":[$list]}}""")
        )
        idle()
    }

    private fun FollowedSeriesFragment.names() = rows.map { (it as SeriesModel).title }

    private fun openDetailFrom(list: FollowedSeriesFragment, follow: Int): SeriesDetailFragment {
        list.list().row(0).performClick()
        idle()
        val detail = activity.supportFragmentManager.fragments.last() as SeriesDetailFragment
        answer(
            DETAIL,
            json<Base2Response<EpisodesDetailModel>>(
                """{"result":{"season_id":7,"season_title":"Season","title":"first"}}"""
            )
        )
        idle()
        answer(
            STATE,
            json<Base2Response<CheckUserSeriesResult>>("""{"result":{"follow":$follow}}""")
        )
        idle()
        return detail
    }

    private fun answerFollow(method: String, status: Int) {
        answer(
            method,
            json<Base2Response<FollowSeriesResult>>(
                """{"result":{"status":$status,"toast":"tip"}}"""
            )
        )
        idle()
    }

    @Test
    fun followInDetailChangesTheListOnlyWhenItTookEffect() = signedIn {
        account.userId = 77
        val list = openList()
        assertEquals(listOf("first"), list.names())
        val detail = openDetailFrom(list, 0)
        assertTrue(list.isHidden)
        val button = detail.requireView().findViewById<Button>(R.id.button_follow_series)

        button.performClick()
        answerFollow("followSeries", 0)
        assertEquals("status not changed yet", 1, asked(SERIES_LIST).size)

        button.performClick()
        fail("followSeries", IOException())
        idle()
        assertEquals("network failure does not reload", 1, asked(SERIES_LIST).size)

        button.performClick()
        answer(
            "followSeries",
            json<Base2Response<FollowSeriesResult>>("""{"code":-111,"message":"csrf"}""")
        )
        idle()
        assertEquals("business refusal does not reload", 1, asked(SERIES_LIST).size)

        button.performClick()
        answerFollow("followSeries", 2)
        assertEquals("following a listed series does not reload", 1, asked(SERIES_LIST).size)
        assertEquals(listOf("first"), list.names())

        activity.back()
        idle()
        assertFalse(list.isHidden)
        assertEquals(listOf("first"), list.names())
    }

    @Test
    fun unfollowInDetailDropsTheRowOnReturn() = signedIn {
        account.userId = 77
        val list = openList()
        val detail = openDetailFrom(list, 1)
        val button = detail.requireView().findViewById<Button>(R.id.button_follow_series)
        val before = asked(SERIES_LIST).size
        button.performClick()
        assertEquals(1, asked("cancelFollowSeries").size)
        answerFollow("cancelFollowSeries", 1)
        assertEquals("cancel not applied yet", before, asked(SERIES_LIST).size)
        button.performClick()
        answerFollow("cancelFollowSeries", 0)
        assertEquals("hidden cancel does not reload page one", before, asked(SERIES_LIST).size)
        assertEquals(listOf("first"), list.names())
        assertTrue(list.isHidden)
        activity.back()
        idle()
        assertFalse(list.isHidden)
        assertEquals(emptyList<String>(), list.names())
        assertTrue(list.showsStatus())
        assertEquals(before, asked(SERIES_LIST).size)
    }

    @Test
    fun seriesFollowEventsAndOtherReloadsDoNotReloadHiddenList() = signedIn {
        account.userId = 77
        val list = openList()
        show(QuietPage())
        assertTrue(list.isHidden)
        val before = asked(SERIES_LIST).size
        ScreenEvents.post("clickTab4")
        idle()
        assertEquals("tab event still waits until visible", before, asked(SERIES_LIST).size)
        val ignored = listOf(
            "seriesFollowChanged",
            "other|7|0",
            "seriesFollowChanged|x|0",
            "seriesFollowChanged|7|x"
        )
        for (event in ignored) {
            ScreenEvents.post(event)
            idle()
        }
        assertEquals("bare or invalid follow events do nothing", before, asked(SERIES_LIST).size)
        ScreenEvents.post("seriesFollowChanged|7|0")
        idle()
        assertEquals("unfollow event does not reload page one", before, asked(SERIES_LIST).size)
        leave()
        idle()
        assertFalse(list.isHidden)
        assertTrue(list.rows.isEmpty())
        assertTrue(list.showsStatus())
        assertEquals(before, asked(SERIES_LIST).size)
    }
}
