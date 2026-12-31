package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.model.user.ScanQrModel
import com.xx.blbl.model.user.SignInResultModel
import com.xx.blbl.model.user.UserDetailInfoModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.network.response.SeasonFavModel
import com.xx.blbl.ui.auth.QrLoginFragment
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.user.CollectionFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VIDEOS = "getCollectionVideos"
private const val RELATION = "getSeasonFav"
private const val USER = "getUserDetailInfo"

/** Season subscribe button on old series and when the account signs in or out on the page. */
class CollectionSeasonAuthTest : ListTest() {
    private fun openCollection(
        seasonId: Long = 7L,
        seriesId: Long = 0L,
        aid: Long = 101L
    ): CollectionFragment {
        val collection = CollectionModel().apply {
            mid = 5
            season_id = seasonId
            this.series_id = seriesId
            name = "season $seasonId"
        }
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
        return page
    }

    private fun CollectionFragment.button() =
        requireView().findViewById<TextView>(R.id.button_group)

    private fun answerRelation(jsonBody: String) {
        answer(RELATION, json<BaseResponse<SeasonFavModel>>(jsonBody))
        idle()
    }

    private fun form() = (asked("postForm").last()[0] as Array<*>).map { it.toString() }

    @Test
    fun signedOutLegacySeriesHidesButtonWhileSeasonPromptsSignIn() {
        account.signedIn = false
        val legacy = openCollection(seasonId = 0, seriesId = 8, aid = 555)
        assertFalse("legacy series hides button when signed out", legacy.button().isVisible)
        val negative = openCollection(seasonId = -1, seriesId = 9, aid = 556)
        assertFalse("negative season id hides button too", negative.button().isVisible)
        assertTrue("never asks state for old series", asked(RELATION).isEmpty())

        val season = openCollection(seasonId = 7)
        val button = season.button()
        assertTrue("season still shows button when signed out", button.isVisible)
        assertEquals(text(R.string.subscriptions), button.text.toString())
        button.performClick()
        idle()
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertTrue(asked("postForm").isEmpty())
    }

    @Test
    fun signInEventRefreshesStateAndButtonWorksAgain() {
        account.signedIn = false
        val page = openCollection(seasonId = 7)
        val button = page.button()
        assertTrue(button.isVisible)
        assertEquals(text(R.string.subscriptions), button.text.toString())

        account.signedIn = true
        ScreenEvents.post("signIn")
        idle()
        assertEquals("queries state once after sign in", 1, asked(RELATION).size)
        assertEquals(listOf<Any?>(101L, "BV101"), asked(RELATION).last().dropLast(1))
        assertFalse("waits for state instead of showing stale button", button.isVisible)

        answerRelation("""{"code":0,"data":{"season_fav":false}}""")
        assertTrue(button.isVisible)
        assertEquals(text(R.string.subscriptions), button.text.toString())
        button.performClick()
        assertEquals(1, asked("postForm").size)
        assertEquals(
            listOf("x/v3/fav/season/fav", "platform", "web", "season_id", "7"),
            form()
        )
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        idle()
        assertEquals("已订阅", button.text.toString())

        account.signedIn = false
        ScreenEvents.post("signOut")
        idle()
        assertTrue(button.isVisible)
        assertEquals(text(R.string.subscriptions), button.text.toString())
        button.performClick()
        idle()
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertEquals(1, asked("postForm").size)
    }

    @Test
    fun qrSignInBehindPageUpdatesButtonOnceAccountIsKnown() {
        account.signedIn = false
        val page = openCollection(seasonId = 7)
        answer(USER, json<BaseResponse<UserDetailInfoModel>>("""{"data":{"isLogin":false}}"""))
        idle()
        assertFalse(account.signedIn)

        activity.showLogin()
        idle()
        assertTrue("login page covers collection", page.isHidden)
        val qr = activity.supportFragmentManager.fragments
            .filterIsInstance<QrLoginFragment>().last()
        answer(
            "getQRLoginInfo",
            json<BaseResponse<ScanQrModel>>(
                """{"code":0,"data":{"url":"","qrcode_key":"k1"}}"""
            )
        )
        idle()
        qr.requireView().findViewById<View>(R.id.button_check_result).performClick()
        answer(
            "checkSignInResult",
            json<BaseResponse<SignInResultModel>>("""{"code":0,"data":{"code":0}}""")
        )
        idle()
        assertFalse("back from login returns to collection", page.isHidden)
        assertFalse("still waiting for account info", account.signedIn)
        assertTrue("no query before account confirmed", asked(RELATION).isEmpty())
        assertTrue(page.button().isVisible)

        answer(
            USER,
            json<BaseResponse<UserDetailInfoModel>>(
                """{"data":{"isLogin":true,"mid":5,"uname":"user 5","face":"f5"}}"""
            )
        )
        idle()
        assertTrue(account.signedIn)
        assertEquals("re-queries state after account confirmed", 1, asked(RELATION).size)
        assertFalse("no dead subscribe button while querying", page.button().isVisible)

        answerRelation("""{"code":0,"data":{"season_fav":true}}""")
        assertTrue(page.button().isVisible)
        assertEquals("已订阅", page.button().text.toString())
        page.button().performClick()
        assertEquals(1, asked("postForm").size)
        assertEquals(
            listOf("x/v3/fav/season/unfav", "platform", "web", "season_id", "7"),
            form()
        )
    }

    @Test
    fun returningFromAnotherPageAfterSignInRefreshesState() {
        account.signedIn = false
        val page = openCollection(seasonId = 7)
        show(QuietPage())
        assertTrue(page.isHidden)

        account.signedIn = true
        ScreenEvents.post("signIn")
        ScreenEvents.post("updateUserInfo")
        idle()
        assertTrue("hidden page stays quiet", asked(RELATION).isEmpty())

        activity.back()
        idle()
        assertFalse(page.isHidden)
        assertEquals(1, asked(RELATION).size)
        answerRelation("""{"code":0,"data":{"season_fav":true}}""")
        assertEquals("已订阅", page.button().text.toString())
    }

    @Test
    fun signInWithoutVideoKeepsButtonHidden() {
        account.signedIn = false
        val page = openCollection(seasonId = 7, aid = 0)
        assertTrue(page.button().isVisible)

        account.signedIn = true
        ScreenEvents.post("signIn")
        idle()
        assertTrue(asked(RELATION).isEmpty())
        assertFalse(page.button().isVisible)
    }
}
