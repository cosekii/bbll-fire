package com.xx.blbl.ui

import android.view.KeyEvent
import android.view.View
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.R
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.common.TripleActionResultModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.dialog.VideoActionsDialog
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Like, coin and favourite over the player. */
class VideoActionsTest : ListTest() {
    private fun open(video: VideoModel = video()) = VideoActionsDialog(activity, video).apply {
        show()
        idle()
    }

    private fun android.app.Dialog.press(id: Int) {
        findViewById<View>(id).performClick()
        idle()
    }

    private fun android.app.Dialog.words() =
        listOf(R.id.text_like, R.id.text_coin, R.id.text_collection)
            .map { findViewById<View>(R.id.text_like).rootView.label(it) }

    private fun words(liked: Boolean, coined: Boolean, kept: Boolean) = listOf(
        text(if (liked) R.string.liked_ else R.string.like),
        text(if (coined) R.string.give_coin_ else R.string.give_coin),
        text(if (kept) R.string.collection_ else R.string.collection)
    )

    private fun state(code: Int): BaseResponse<Any> = json("""{"code":$code,"message":"refused"}""")

    @Before
    fun signIn() {
        account.signedIn = true
        account.defaultFavoriteId = 77
    }

    @Test
    fun showsWhatWasDone() {
        val dialog = open()
        assertEquals(words(false, false, false), dialog.words())
        answer("hasLike", json<BaseResponse<Int>>("""{"data":1}"""))
        answer("hasGiveCoin", json<BaseResponse<CheckGiveCoinModel>>("""{"data":{"multiply":1}}"""))
        answer(
            "hasCollection",
            json<BaseResponse<CheckFavoriteModel>>("""{"data":{"favoured":true}}""")
        )
        assertEquals(words(true, true, true), dialog.words())
        dialog.press(R.id.button_coin)
        dialog.press(R.id.button_triple)
        assertEquals("nothing left to do", 0, asked("giveCoin").size + asked("tripleAction").size)
        for (check in listOf("hasLike", "hasGiveCoin", "hasCollection")) {
            fail(check, IOException())
            assertEquals(words(true, true, true), dialog.words())
        }
        assertEquals(null, lastToast())
    }

    @Test
    fun needsAnAccount() {
        account.signedIn = false
        val dialog = open()
        dialog.press(R.id.button_like)
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertEquals(0, asked("like").size)
    }

    @Test
    fun likes() {
        val dialog = open()
        dialog.press(R.id.button_like)
        assertEquals(listOf<Any?>(1L, "BV1", 1), asked("like").last().dropLast(1))
        answer("like", state(0))
        assertEquals(words(true, false, false), dialog.words())
        dialog.press(R.id.button_like)
        assertEquals(2, asked("like").last()[2])
        answer("like", state(0))
        assertEquals(words(false, false, false), dialog.words())
    }

    @Test
    fun knowsAVideoFromACollection() {
        val dialog = open(json("""{"id":170001,"title":"t"}"""))
        for (button in listOf(R.id.button_like, R.id.button_coin, R.id.button_triple)) {
            dialog.press(button)
        }
        val requests = listOf("hasLike", "hasGiveCoin", "like", "giveCoin", "tripleAction")
        for (request in requests) {
            assertEquals(request, listOf(170001L, "BV17x411w7KC"), asked(request).last().take(2))
        }
    }

    @Test
    fun saysWhenTripleDidNothing() {
        open().press(R.id.button_triple)
        val nothing = """{"data":{"like":false,"coin":false,"fav":false}}"""
        answer("tripleAction", json<BaseResponse<TripleActionResultModel>>(nothing))
        assertEquals(text(R.string.triple_incomplete), lastToast())
    }

    @Test
    fun saysWhyALikeFailed() {
        open().press(R.id.button_like)
        fail("like", IOException())
        assertEquals(text(R.string.no_connection), lastToast())
        answer("like", state(-403))
        assertEquals("refused（-403）", lastToast())
        answer("like", state(-352))
        assertEquals(text(R.string.request_limited_message).format(-352), lastToast())
    }

    @Test
    fun givesTheUsualNumberOfCoins() {
        preferences.edit().putInt("giveCoinNumber", 1).commit()
        val dialog = open()
        dialog.press(R.id.button_coin)
        assertEquals(1, asked("giveCoin").last()[2])
        fail("giveCoin", IOException())
        assertEquals(text(R.string.no_connection), lastToast())
        answer("giveCoin", state(0))
        assertEquals("a like too", words(true, true, false), dialog.words())
    }

    @Test
    fun keeps() {
        val dialog = open(json("""{"bvid":"BV17x411w7KC","title":"t"}"""))
        dialog.press(R.id.button_collection)
        assertEquals(listOf<Any?>(170001L, true, "77"), asked("collection").last().dropLast(1))
        answer("collection", state(3))
        assertTrue("refused" in lastToast().orEmpty())
        answer("collection", state(0))
        assertEquals(words(false, false, true), dialog.words())
        dialog.press(R.id.button_collection)
        assertEquals(false, asked("collection").last()[1])
        answer("collection", state(0))
        assertEquals(words(false, false, false), dialog.words())
    }

    @Test
    fun doesAllThree() {
        val dialog = open()
        dialog.press(R.id.button_triple)
        assertEquals(listOf<Any?>(1L, "BV1"), asked("tripleAction").last().dropLast(1))
        fail("tripleAction", IOException())
        assertEquals(text(R.string.no_connection), lastToast())
        val done = """{"data":{"like":true,"coin":false,"fav":true}}"""
        answer("tripleAction", json<BaseResponse<TripleActionResultModel>>(done))
        assertEquals(words(true, false, true), dialog.words())
    }

    @Test
    fun asksForMoreOnALongPress() {
        val dialog = open()
        val coin = dialog.requireViewById<View>(R.id.button_coin)
        val keep = dialog.requireViewById<View>(R.id.button_collection)
        coin.performLongClick()
        idle()
        (dialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals("two when nothing is chosen", 2, asked("giveCoin").last()[2])
        keep.requestFocus()
        dialog.onKeyLongPress(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent(0, 23))
        assertEquals(1, asked("getFavoriteFolders").size)
        answer("getFavoriteFolders", state(-403))
        assertEquals("refused（-403）", lastToast())
        dialog.onKeyLongPress(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent(0, 21))
        assertEquals(1, asked("getFavoriteFolders").size)
    }
}
