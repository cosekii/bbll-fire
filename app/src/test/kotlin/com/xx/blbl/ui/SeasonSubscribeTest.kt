package com.xx.blbl.ui

import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.network.response.SeasonFavModel
import com.xx.blbl.network.response.SubscriptionModel
import com.xx.blbl.network.response.SubscriptionsResponse
import com.xx.blbl.ui.user.CollectionFragment
import com.xx.blbl.ui.user.CollectionsFragment
import com.xx.blbl.ui.user.SubscriptionsFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VIDEOS = "getCollectionVideos"
private const val RELATION = "getSeasonFav"
private const val SUBSCRIPTIONS = "getSubscriptions"

/** Season subscription button on the collection page and long press menus on collection cards. */
class SeasonSubscribeTest : ListTest() {
    private fun openCollection(
        seasonId: Long = 7L,
        seriesId: Long = 0L,
        aid: Long = 101L,
        relationAnswer: (() -> Unit)? = null
    ): CollectionFragment {
        val collection = CollectionModel().apply {
            mid = 5
            season_id = seasonId
            this.series_id = seriesId
            name = "season $seasonId"
        }
        val beforeRelation = asked(RELATION).size
        val page = show(
            CollectionFragment().apply { arguments = bundleOf("model" to collection) }
        )
        val archives = if (aid == 0L) "[]" else """[{"aid":$aid,"bvid":"BV$aid","title":"v"}]"""
        answer(
            VIDEOS,
            json<BaseResponse<CollectionVideosResponse>>(
                """{"code":0,"data":{"archives":$archives,"page":{"total":1}}}"""
            )
        )
        idle()
        if (relationAnswer != null) {
            assertEquals("asked relation once", beforeRelation + 1, asked(RELATION).size)
            relationAnswer()
            idle()
        }
        return page
    }

    private fun CollectionFragment.button() =
        requireView().findViewById<TextView>(R.id.button_group)

    private fun answerRelation(jsonBody: String) {
        answer(RELATION, json<BaseResponse<SeasonFavModel>>(jsonBody))
    }

    private fun form() = (asked("postForm").last()[0] as Array<*>).map { it.toString() }

    @Test
    fun showsSeasonStateOnButtonAndTogglesIt() = signedIn {
        val page = openCollection(seasonId = 7, aid = 101) {
            answerRelation("""{"code":0,"data":{"season_fav":true},"message":"0"}""")
        }
        val button = page.button()
        assertEquals(listOf<Any?>(101L, "BV101"), asked(RELATION).last().dropLast(1))
        assertTrue("subscribed state known shows button", button.isVisible)
        assertEquals("已订阅", button.text.toString())

        button.performClick()
        button.performClick()
        assertEquals("unsubscribe sent once", 1, asked("postForm").size)
        assertEquals(
            listOf("x/v3/fav/season/unfav", "platform", "web", "season_id", "7"),
            form()
        )
        assertEquals("still subscribed until answer", "已订阅", button.text.toString())
        answer("postForm", json<BaseBaseResponse>("""{"code":0,"message":"0"}"""))
        idle()
        assertEquals("订阅合集", button.text.toString())

        button.performClick()
        assertEquals(2, asked("postForm").size)
        assertEquals(
            listOf("x/v3/fav/season/fav", "platform", "web", "season_id", "7"),
            form()
        )
        answer("postForm", json<BaseBaseResponse>("""{"code":0,"data":"SUCCESS"}"""))
        idle()
        assertEquals("已订阅", button.text.toString())
    }

    @Test
    fun showsUnsubscribedButtonWhenSeasonFavIsFalse() = signedIn {
        val page = openCollection(seasonId = 7) {
            answerRelation("""{"code":0,"data":{"season_fav":false}}""")
        }
        val button = page.button()
        assertTrue(button.isVisible)
        assertEquals(text(R.string.subscriptions), button.text.toString())
    }

    @Test
    fun hidesButtonWhenSignedInStateUnknown() = signedIn {
        // Old series is not a season, even when it has videos.
        val seriesPage = openCollection(seasonId = 0, seriesId = 8, aid = 555)
        assertFalse(seriesPage.button().isVisible)
        assertTrue(asked(RELATION).isEmpty())

        val unknownBodies = listOf(
            """{"code":0,"data":{}}""",
            """{"code":0,"data":{"season_fav":null}}""",
            """{"code":-400,"message":"bad"}""",
            """{"code":0,"data":null}"""
        )
        for (body in unknownBodies) {
            val page = openCollection(seasonId = 9, aid = 202) {
                answerRelation(body)
            }
            assertFalse("no state shown for $body", page.button().isVisible)
            page.button().performClick()
            assertTrue("unknown state never writes blindly", asked("postForm").isEmpty())
        }

        val offline = openCollection(seasonId = 10, aid = 303) {
            fail(RELATION, IOException("offline"))
        }
        assertFalse(offline.button().isVisible)

        val beforeEmpty = asked(RELATION).size
        val empty = openCollection(seasonId = 11, aid = 0)
        assertEquals(beforeEmpty, asked(RELATION).size)
        assertFalse(empty.button().isVisible)
    }

    @Test
    fun signedOutPromptsSignInAndSendsNothing() {
        account.signedIn = false
        val page = openCollection(seasonId = 7)
        val button = page.button()
        assertTrue(asked(RELATION).isEmpty())
        assertTrue(button.isVisible)
        assertEquals(text(R.string.subscriptions), button.text.toString())
        button.performClick()
        idle()
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertTrue(asked("postForm").isEmpty())
    }

    @Test
    fun buttonSendsOnceWhileBusyAndKeepsStateOnFailure() = signedIn {
        val page = openCollection(seasonId = 7) {
            answerRelation("""{"code":0,"data":{"season_fav":false}}""")
        }
        val button = page.button()
        assertEquals(text(R.string.subscriptions), button.text.toString())

        button.performClick()
        button.performClick()
        assertEquals("one subscribe on its way", 1, asked("postForm").size)
        assertEquals(text(R.string.subscriptions), button.text.toString())

        fail("postForm", IOException())
        idle()
        assertEquals(text(R.string.subscriptions), button.text.toString())
        assertNotNull(lastToast())

        button.performClick()
        assertEquals(2, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":-111,"message":"csrf"}"""))
        idle()
        assertEquals(text(R.string.subscriptions), button.text.toString())

        button.performClick()
        assertEquals(3, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals("已订阅", button.text.toString())

        button.performClick()
        button.performClick()
        assertEquals("one unsubscribe on its way", 4, asked("postForm").size)
        assertEquals("unfav", form()[0].substringAfterLast('/'))
        answer("postForm", json<BaseBaseResponse>("""{"code":-400,"message":"refused"}"""))
        idle()
        assertEquals("已订阅", button.text.toString())

        button.performClick()
        assertEquals(5, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals(text(R.string.subscriptions), button.text.toString())
    }

    private fun menuNames(): List<String> {
        val menu = dialog() as? AlertDialog ?: return emptyList()
        return List(menu.listView.count) { "${menu.listView.adapter.getItem(it)}" }
    }

    private fun chooseMenu(position: Int) {
        val menu = dialog() as? AlertDialog ?: return
        menu.listView.performItemClick(null, position, position.toLong())
        idle()
    }

    private fun openUserCollections() = show(
        CollectionsFragment().apply { arguments = bundleOf("userId" to "5") }
    ).also { page ->
        val body = """{"data":{"items_lists":{"page":{"total":2},"seasons_list":[
            {"meta":{"mid":5,"season_id":7,"name":"season","total":3}}],
            "series_list":[{"meta":{"mid":5,"series_id":8,"name":"list","total":4}}]}}}"""
        answer("getCollections", json<BaseResponse<CollectionsResponse>>(body))
        idle()
        assertEquals(2, page.rows.size)
    }

    @Test
    fun collectionsMenuOffersSubscribeWithoutGuessingState() = signedIn {
        val page = openUserCollections()
        page.list().row(1).performLongClick()
        idle()
        assertNull("old series has no season menu", dialog())

        assertTrue(page.list().row(0).performLongClick())
        idle()
        assertEquals(listOf("订阅合集"), menuNames())
        chooseMenu(0)
        assertEquals(1, asked("postForm").size)
        assertEquals(
            listOf("x/v3/fav/season/fav", "platform", "web", "season_id", "7"),
            form()
        )

        page.list().row(0).performLongClick()
        idle()
        chooseMenu(0)
        assertEquals("second choose while busy sends nothing", 1, asked("postForm").size)
        assertNull("no second menu while busy", dialog())
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals("订阅成功", lastToast())
        assertTrue(asked(VIDEOS).isEmpty())
    }

    @Test
    fun collectionsMenuSubscribeFailureToastsAndAllowsRetry() = signedIn {
        val page = openUserCollections()
        page.list().row(0).performLongClick()
        idle()
        chooseMenu(0)
        assertEquals(1, asked("postForm").size)
        fail("postForm", IOException())
        idle()
        assertTrue(lastToast() != null)
        assertTrue(asked(SUBSCRIPTIONS).isEmpty())

        page.list().row(0).performLongClick()
        idle()
        chooseMenu(0)
        assertEquals(2, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":-111,"message":"csrf"}"""))
        idle()
        assertTrue(lastToast() != "订阅成功")

        page.list().row(0).performLongClick()
        idle()
        chooseMenu(0)
        assertEquals(3, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals("订阅成功", lastToast())
    }

    @Test
    fun subscriptionsMenuPromptsSignInWhenSignedOut() = signedIn {
        val page = openSubscriptions(sub(7))
        account.signedIn = false
        page.list().row(0).performLongClick()
        idle()
        assertEquals(listOf("取消订阅合集"), menuNames())
        chooseMenu(0)
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertTrue(asked("postForm").isEmpty())
        assertEquals(1, page.rows.size)
    }

    @Test
    fun collectionsMenuPromptsSignInWhenSignedOut() {
        account.signedIn = false
        val page = openUserCollections()
        page.list().row(0).performLongClick()
        idle()
        assertEquals(listOf("订阅合集"), menuNames())
        chooseMenu(0)
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertTrue(asked("postForm").isEmpty())
    }

    private fun openSubscriptions(vararg rows: String) =
        show(SubscriptionsFragment()).also { page ->
            val body = """{"data":{"has_more":false,"list":[${rows.joinToString(",")}]}}"""
            answer(SUBSCRIPTIONS, json<BaseResponse<SubscriptionsResponse>>(body))
            idle()
        }

    private fun sub(id: Int, type: Int = 21) =
        """{"id":$id,"mid":5,"type":$type,"state":0,"title":"row $type-$id","media_count":3}"""

    private fun focusedPos(page: SubscriptionsFragment) =
        page.list().run { focusedChild?.let(::getChildAdapterPosition) ?: -1 }

    @Test
    fun subscriptionsMenuCancelsOnlySeasonAndLeavesFolderWithSameId() = signedIn {
        val page = openSubscriptions(sub(7, 21), sub(7, 11), sub(9, 21))
        page.list().row(1).performLongClick()
        idle()
        assertNull("folder subscription card has no season cancel menu", dialog())

        val row = page.list().row(0)
        row.requestFocus()
        idle()
        assertTrue(row.performLongClick())
        idle()
        assertEquals(listOf("取消订阅合集"), menuNames())
        chooseMenu(0)
        assertEquals(
            listOf("x/v3/fav/season/unfav", "platform", "web", "season_id", "7"),
            form()
        )
        assertEquals("row stays until success", 3, page.rows.size)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()

        val left = page.rows.map {
            val item = it as SubscriptionModel
            item.type to item.id
        }
        assertEquals(listOf(11 to 7L, 21 to 9L), left)
        assertEquals("removed row is replaced by adjacent row in focus", 0, focusedPos(page))
        assertEquals("no page-one reload", 1, asked(SUBSCRIPTIONS).size)
    }

    @Test
    fun subscriptionsMenuFailureKeepsRowAndFocus() = signedIn {
        val page = openSubscriptions(sub(7), sub(8), sub(9))
        val before = page.rows.toList()

        fun attempt() {
            val row = page.list().row(1)
            row.requestFocus()
            idle()
            assertEquals(1, focusedPos(page))
            assertTrue(row.performLongClick())
            idle()
            assertEquals(listOf("取消订阅合集"), menuNames())
            chooseMenu(0)
        }

        attempt()
        assertEquals(1, asked("postForm").size)
        fail("postForm", IOException())
        idle()
        assertEquals(before, page.rows.toList())
        assertEquals(1, focusedPos(page))
        assertEquals(1, asked(SUBSCRIPTIONS).size)

        attempt()
        assertEquals(2, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":-111,"message":"refused"}"""))
        idle()
        assertEquals(before, page.rows.toList())
        assertEquals(1, focusedPos(page))

        attempt()
        assertEquals(3, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals(2, page.rows.size)
        assertEquals(1, focusedPos(page))
        assertEquals(1, asked(SUBSCRIPTIONS).size)
        assertTrue(page.list().isShown)
    }
}
