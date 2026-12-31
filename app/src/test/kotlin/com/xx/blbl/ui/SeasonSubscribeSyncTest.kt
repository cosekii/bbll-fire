package com.xx.blbl.ui

import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.network.response.SeasonFavModel
import com.xx.blbl.network.response.SubscriptionModel
import com.xx.blbl.network.response.SubscriptionsResponse
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.user.CollectionFragment
import com.xx.blbl.ui.user.SubscriptionsFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VIDEOS = "getCollectionVideos"
private const val RELATION = "getSeasonFav"
private const val SUBSCRIPTIONS = "getSubscriptions"
private const val EVENT = "seasonSubscribeChanged"

/** Cancelling or adding a season subscription keeps other subscription lists in step. */
class SeasonSubscribeSyncTest : ListTest() {
    private fun openList(vararg ids: Int): SubscriptionsFragment {
        val page = show(SubscriptionsFragment())
        serveSubscriptions(*ids)
        return page
    }

    private fun serveSubscriptions(vararg ids: Int) {
        val rows = ids.joinToString(",") {
            """{"id":$it,"mid":5,"type":21,"state":0,"title":"season $it","media_count":3}"""
        }
        answer(
            SUBSCRIPTIONS,
            json<BaseResponse<SubscriptionsResponse>>(
                """{"data":{"list":[$rows],"has_more":false}}"""
            )
        )
        idle()
    }

    private fun SubscriptionsFragment.ids() = rows.map { (it as SubscriptionModel).id }

    private fun focusedPos(page: SubscriptionsFragment) =
        page.list().run { focusedChild?.let(::getChildAdapterPosition) ?: -1 }

    private fun answerVideos(aid: Int) {
        val body =
            """{"code":0,"data":{"archives":[{"aid":$aid,"bvid":"BV$aid"}],"page":{"total":1}}}"""
        answer(VIDEOS, json<BaseResponse<CollectionVideosResponse>>(body))
        idle()
    }

    @Test
    fun unsubscribeOnCollectionPageRemovesRowOnReturnWithoutReloadAndFocusesNeighbor() = signedIn {
        val page = openList(7, 8, 9)
        val row = page.list().row(1)
        row.requestFocus()
        idle()
        assertEquals(1, focusedPos(page))
        row.performClick()
        idle()
        assertTrue(page.isHidden)
        val detail = activity.supportFragmentManager.fragments.last() as CollectionFragment
        answerVideos(102)
        assertEquals(1, asked(RELATION).size)
        answer(
            RELATION,
            json<BaseResponse<SeasonFavModel>>("""{"code":0,"data":{"season_fav":true}}""")
        )
        idle()
        val button = detail.requireView().findViewById<Button>(R.id.button_group)
        assertEquals("已订阅", button.text.toString())

        button.performClick()
        assertEquals(1, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals("订阅合集", button.text.toString())
        assertEquals("hidden subscription list does not reload", 1, asked(SUBSCRIPTIONS).size)
        assertEquals("row waits until returning", listOf(7L, 8L, 9L), page.ids())

        activity.back()
        idle()
        assertFalse(page.isHidden)
        assertEquals(listOf(7L, 9L), page.ids())
        assertEquals("focus lands on adjacent card", 1, focusedPos(page))
        assertEquals("no reload needed to drop a cancelled season", 1, asked(SUBSCRIPTIONS).size)
        assertFalse(detail.isVisible)
    }

    @Test
    fun subscribingNewSeasonReloadsSubscriptionsOnceOnReturn() = signedIn {
        val page = openList(7, 8)
        val collection = CollectionModel().apply {
            mid = 5
            season_id = 99
            name = "new"
        }
        show(CollectionFragment().apply { arguments = bundleOf("model" to collection) })
        answerVideos(999)
        assertEquals(1, asked(RELATION).size)
        answer(
            RELATION,
            json<BaseResponse<SeasonFavModel>>("""{"code":0,"data":{"season_fav":false}}""")
        )
        idle()
        val button = activity.supportFragmentManager.fragments
            .last().requireView().findViewById<Button>(R.id.button_group)
        assertEquals(text(R.string.subscriptions), button.text.toString())

        button.performClick()
        button.performClick()
        assertEquals(1, asked("postForm").size)
        assertEquals(
            listOf("x/v3/fav/season/fav", "platform", "web", "season_id", "99"),
            (asked("postForm").last()[0] as Array<*>).map { it.toString() }
        )
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals("已订阅", button.text.toString())
        assertEquals(1, asked(SUBSCRIPTIONS).size)

        activity.back()
        idle()
        assertEquals("new season reloads page one once on return", 2, asked(SUBSCRIPTIONS).size)
        assertEquals(1, asked(SUBSCRIPTIONS).last()[1])
        serveSubscriptions(99, 7, 8)
        assertEquals(listOf(99L, 7L, 8L), page.ids())
    }

    @Test
    fun cancellingLastRowAndOnlyRowFocusesNeighborOrShowsEmptyState() = signedIn {
        val page = openList(7, 8)

        fun cancelFocused() {
            assertNotNull(dialog())
            val menu = dialog() as? AlertDialog
            menu?.listView?.performItemClick(null, 0, 0L)
            idle()
            assertEquals(1, asked("postForm").size - cancelledCount)
            cancelledCount++
            answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
            idle()
        }

        val last = page.list().row(1)
        last.requestFocus()
        idle()
        last.performLongClick()
        idle()
        assertNotNull(dialog())
        cancelFocused()
        assertEquals(listOf(7L), page.ids())
        assertEquals("last row removed focuses previous neighbor", 0, focusedPos(page))

        val only = page.list().row(0)
        only.requestFocus()
        idle()
        only.performLongClick()
        idle()
        assertNotNull(dialog())
        cancelFocused()
        assertTrue(page.rows.isEmpty())
        assertTrue("empty state shown when last subscription removed", page.showsStatus())
        assertEquals(1, asked(SUBSCRIPTIONS).size)
    }

    private var cancelledCount = 0

    @Test
    fun lastCardRemovedFocusesNewLastCardOnPageThreeWithoutReload() = signedIn {
        val page = show(SubscriptionsFragment())

        fun body(ids: List<Int>) = ids.joinToString(",") {
            """{"id":$it,"mid":5,"type":21,"state":0,"title":"s$it","media_count":1}"""
        }

        fun pageBody(ids: List<Int>, more: Boolean) =
            """{"data":{"has_more":$more,"list":[${body(ids)}]}}"""

        answer(
            SUBSCRIPTIONS,
            json<BaseResponse<SubscriptionsResponse>>(pageBody((1..20).toList(), true))
        )
        idle()
        page.list().scrollToPosition(19)
        idle()
        answer(
            SUBSCRIPTIONS,
            json<BaseResponse<SubscriptionsResponse>>(pageBody((21..40).toList(), true))
        )
        idle()
        page.list().scrollToPosition(page.rows.lastIndex)
        idle()
        answer(
            SUBSCRIPTIONS,
            json<BaseResponse<SubscriptionsResponse>>(pageBody((41..45).toList(), false))
        )
        idle()
        assertEquals(3, page.pageNumber)
        assertEquals(45, page.rows.size)
        val beforeOnes = asked(SUBSCRIPTIONS).count { it[1] == 1 }

        val last = page.list().row(44)
        last.requestFocus()
        idle()
        assertEquals(44, focusedPos(page))
        last.performLongClick()
        idle()
        assertNotNull(dialog())
        (dialog() as? AlertDialog)?.listView?.performItemClick(null, 0, 0L)
        idle()
        assertEquals(1, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()

        assertEquals(44, page.rows.size)
        assertEquals(43, focusedPos(page))
        assertEquals(44L, (page.rows[43] as SubscriptionModel).id)
        assertEquals(beforeOnes, asked(SUBSCRIPTIONS).count { it[1] == 1 })
        assertEquals(3, page.pageNumber)
    }

    @Test
    fun seasonEventDoesNotDropFolderWithSameId() = signedIn {
        val page = show(SubscriptionsFragment())
        val rows = """{"id":7,"mid":5,"type":21,"state":0,"title":"season 7"},
            {"id":7,"mid":5,"type":11,"state":0,"title":"folder 7"}"""
        answer(
            SUBSCRIPTIONS,
            json<BaseResponse<SubscriptionsResponse>>(
                """{"data":{"list":[$rows],"has_more":false}}"""
            )
        )
        idle()
        assertEquals(2, page.rows.size)

        ScreenEvents.post("$EVENT|7|0")
        idle()
        assertEquals(1, page.rows.size)
        assertEquals(11, (page.rows[0] as SubscriptionModel).type)
        assertEquals(1, asked(SUBSCRIPTIONS).size)
        assertTrue(page.showsStatus() == false)
    }

    @Test
    fun newSeasonReloadOfflineKeepsRowsAlreadyShown() = signedIn {
        val page = openList(7, 8)
        ScreenEvents.post("$EVENT|99|1")
        idle()
        assertEquals(2, asked(SUBSCRIPTIONS).size)
        fail(SUBSCRIPTIONS, IOException("offline"))
        idle()
        assertEquals(listOf(7L, 8L), page.ids())
        assertFalse(page.showsStatus())
        assertEquals(0, page.pageNumber)
    }

    @Test
    fun malformedOrOtherSeasonEventsDoNotTouchRows() = signedIn {
        val page = openList(7, 9)
        ScreenEvents.post("$EVENT|99|1")
        idle()
        assertEquals("new unlisted season reloads once", 2, asked(SUBSCRIPTIONS).size)
        serveSubscriptions(7, 9)
        assertEquals(listOf(7L, 9L), page.ids())

        val ignored = listOf(
            EVENT,
            "$EVENT|7",
            "$EVENT||0",
            "$EVENT|abc|0",
            "$EVENT|7|x",
            "$EVENT|777|0",
            "otherEvent|7|0"
        )
        for (event in ignored) {
            ScreenEvents.post(event)
            idle()
        }
        assertEquals(listOf(7L, 9L), page.ids())
        assertEquals(2, asked(SUBSCRIPTIONS).size)

        page.list().row(1).requestFocus()
        idle()
        ScreenEvents.post("$EVENT|9|0")
        idle()
        assertEquals(listOf(7L), page.ids())
        assertEquals(0, focusedPos(page))
        assertEquals("visible event drops in place without reload", 2, asked(SUBSCRIPTIONS).size)
    }
}
