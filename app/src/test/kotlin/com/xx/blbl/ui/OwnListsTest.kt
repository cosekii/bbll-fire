package com.xx.blbl.ui

import androidx.core.os.bundleOf
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.LaterWatchWrapper
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.user.HistoryFragment
import com.xx.blbl.ui.user.HistorySearchFragment
import com.xx.blbl.ui.user.WatchLaterFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HISTORY = "getHistory"
private const val SEARCH = "searchHistory"
private const val LATER = "getLaterWatch"

/** The watched and the saved videos of the account. */
class OwnListsTest : ListTest() {
    @Test
    fun historySkipsArticles() = signedIn {
        val page = show(HistoryFragment())
        assertEquals(listOf<Any>(0L, 20), asked(HISTORY).last().take(2))
        val article = ""","covers":["c"]"""
        answer(HISTORY, watched((60 downTo 41).map { entry(it, article) }))
        idle()
        assertEquals("asks for older ones", 41L, asked(HISTORY).last()[0])
        answer(HISTORY, watched((40 downTo 21).map { entry(it, if (it % 2 == 0) article else "") }))
        idle()
        assertEquals((39 downTo 21 step 2).map { "$it" }, page.titles())
        page.list().scrollToPosition(9)
        idle()
        assertEquals(21L, asked(HISTORY).last()[0])
        answer(HISTORY, watched(listOf(entry(20, article))))
        idle()
        assertFalse(page.hasMore())
        page.refresh()
        assertEquals(0L, asked(HISTORY).last()[0])
        answer(HISTORY, watched(listOf(entry(20, article))))
        idle()
        assertTrue("nothing but an article", page.showsStatus())
        page.refresh()
        answer(HISTORY, watched(emptyList()))
        idle()
        assertTrue(page.showsStatus())
        page.refresh()
        answer(HISTORY, watched((60 downTo 41).map { entry(it, article) }))
        answer(HISTORY, watched(listOf(entry(40))))
        idle()
        assertFalse("older videos replace the message", page.showsStatus())
        page.refresh()
        answer(HISTORY, watched(listOf(entry(1))))
        idle()
        assertFalse(page.hasMore())
        page.refresh()
        fail(HISTORY, IOException())
        idle()
        assertTrue("DOWN at the end tries again", page.hasMore())
    }

    @Test
    fun whatJustPlayedComesFirst() = signedIn {
        val page = show(HistoryFragment())
        answer(HISTORY, watched((5 downTo 1).map { entry(it, ""","duration":100""") }))
        idle()
        show(QuietPage())
        ScreenEvents.post("playUgc|3|77|42000")
        for (other in listOf("playUgc|9|1|1", "playUgc|1", "playUgc|x|1|1")) {
            ScreenEvents.post(
                other
            )
        }
        leave()
        idle()
        assertEquals(listOf("3", "5", "4", "2", "1"), page.titles())
        val first = page.rows[0] as HistoryVideoModel
        assertEquals(77L, first.history?.cid)
        assertEquals("00:42/01:40", page.list().row(0).label(R.id.text_duration))
    }

    @Test
    fun removesFromTheHistory() = signedIn {
        val page = show(HistoryFragment())
        val rows = listOf(entry(3), entry(2, business = "pgc"), """{"title":"video 1"}""")
        answer(HISTORY, watched(rows))
        idle()
        assertFalse("nothing names this one", remove(page, 2))
        for ((position, form) in listOf(1 to "pgc_502", 0 to "archive_3")) {
            assertTrue(remove(page, position))
            val sent = (asked("postForm").last()[0] as Array<*>).toList()
            assertEquals(listOf("x/v2/history/delete", "kid", form), sent)
            answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
            idle()
        }
        assertEquals(listOf("1"), page.titles())
    }

    @Test
    fun historyGoesOnAfterARemoval() = signedIn {
        val page = show(HistoryFragment())
        answer(HISTORY, watched((60 downTo 41).map { entry(it, ""","covers":["c"]""") }))
        answer(HISTORY, watched((40 downTo 21).map { entry(it) }))
        idle()
        assertTrue(remove(page, 0))
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        page.list().scrollToPosition(18)
        idle()
        answer(HISTORY, watched((20 downTo 1).map { entry(it) }))
        idle()
        page.list().scrollToPosition(38)
        idle()
        assertEquals(1L, asked(HISTORY).last()[0])
        answer(HISTORY, watched(emptyList()))
        idle()
        assertEquals((39 downTo 1).map { "$it" }, page.titles())
    }

    @Test
    fun ownListsFollowTheAccount() = signedIn {
        val history = show(HistoryFragment())
        answer(HISTORY, watched((30 downTo 11).map { entry(it) }))
        idle()
        history.followsEvents(
            HISTORY,
            "signIn",
            "updateUserInfo",
            "signOut",
            "clickTab4",
            "clickTopTab0",
            "keyMenuPress"
        )
        val later = show(WatchLaterFragment())
        val saved = json<BaseResponse<LaterWatchWrapper>>(
            """{"code":0,"data":{"list":${(1..20).map(::plain)}}}"""
        )
        answer(LATER, saved)
        idle()
        later.followsEvents(
            LATER,
            "signIn",
            "updateUserInfo",
            "signOut",
            "clickTab4",
            "clickTopTab4"
        )
        answer(LATER, json<BaseResponse<LaterWatchWrapper>>("""{"code":0}"""))
        idle()
        assertTrue(later.showsStatus())
        account.signedIn = false
        val sent = asked(HISTORY).size
        val stranger = show(HistoryFragment())
        assertTrue(stranger.showsStatus())
        assertEquals(sent, asked(HISTORY).size)
        assertEquals(account, AppController.state())
    }

    @Test
    fun aHistoryOfArticlesIsNotBlank() = signedIn {
        val page = show(HistoryFragment())
        answer(HISTORY, watched((60 downTo 41).map { entry(it, ""","covers":["c"]""") }))
        idle()
        answer(HISTORY, watched(emptyList()))
        idle()
        assertTrue(page.showsStatus())
    }

    @Test
    fun searchesTheHistory() = signedIn {
        val page = show(
            HistorySearchFragment().apply { arguments = bundleOf("keyword" to "cat") }
        )
        assertEquals("历史：cat", page.requireView().label(R.id.text_main_title))
        assertEquals(listOf<Any>("cat", 1), asked(SEARCH).last().take(2))
        val found = watched(listOf(entry(9), entry(8, ""","covers":["c"]"""), entry(7)))
        checkNotNull(found.data).has_more = true
        answer(SEARCH, found)
        idle()
        assertEquals(listOf("9", "7"), page.titles())
        assertEquals("cat" to 2, asked(SEARCH).last().let { it[0] to it[1] })
        answer(SEARCH, watched(listOf(entry(6))))
        idle()
        assertEquals(listOf("9", "7", "6"), page.titles())
        assertFalse(page.hasMore())
        page.refresh()
        answer(SEARCH, watched(emptyList()))
        idle()
        assertTrue(page.showsStatus())
    }
}
