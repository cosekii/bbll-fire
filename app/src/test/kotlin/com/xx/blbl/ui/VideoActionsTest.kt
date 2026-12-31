package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.View
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.R
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.common.TripleActionResultModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FavoriteFoldersWrapper
import com.xx.blbl.ui.dialog.VideoActionsDialog
import com.xx.blbl.ui.dialog.VideoReactions
import com.xx.blbl.ui.dialog.promptField
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Like, coin and favourite over the player. */
class VideoActionsTest : ListTest() {
    private val sent = mutableListOf<String>()

    private fun open(video: VideoModel = video()) =
        VideoActionsDialog(activity, video, 4000) { text, _ -> sent += text }.apply {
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
        account.userId = 6
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun everyButtonLooksLikeOneBeforeItIsFocused() {
        val panel = open()
        val buttons = listOf(
            R.id.button_like,
            R.id.button_coin,
            R.id.button_collection,
            R.id.button_triple,
            R.id.button_send_danmaku
        )
        for (id in buttons) {
            val background = checkNotNull(panel.findViewById<View>(id)).background.mutate()
            background.state = intArrayOf()
            background.setBounds(0, 0, 100, 100)
            val picture = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
            background.draw(Canvas(picture))
            assertTrue(activity.resources.getResourceName(id), picture.getPixel(50, 50) != 0)
        }
    }

    /** Folders 77, 78 and so on; 1 for each that holds the video. */
    private fun folders(vararg states: Int) {
        val list = states.withIndex().joinToString { (index, state) ->
            """{"id":${77 + index},"title":"f$index","fav_state":$state}"""
        }
        answer(
            "getFavoriteFolders",
            json<BaseResponse<FavoriteFoldersWrapper>>("""{"data":{"list":[$list]}}""")
        )
        idle()
    }

    private fun confirm() {
        (dialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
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
        dialog.press(R.id.button_triple)
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertEquals(0, asked("tripleAction").size)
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
    fun detailActionsAskToSignInBeforeSending() {
        account.signedIn = false
        val reactions = VideoReactions(activity, video()) {}
        reactions.like()
        assertEquals(text(R.string.need_sign_in), lastToast())
        reactions.giveCoin()
        assertEquals(text(R.string.need_sign_in), lastToast())
        reactions.doAll()
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertEquals(
            0,
            asked("like").size + asked("giveCoin").size + asked("tripleAction").size
        )
        account.signedIn = true
        reactions.like()
        assertEquals(1, asked("like").size)
        fail("like", IOException())
        reactions.giveCoin()
        assertEquals(1, asked("giveCoin").size)
        answer("giveCoin", state(-104))
        assertEquals("refused（-104）", lastToast())
        reactions.doAll()
        assertEquals("not locked by the refused click", 1, asked("tripleAction").size)
    }

    @Test
    fun aLikeOnItsWayIsNotSentTwice() {
        val dialog = open()
        dialog.press(R.id.button_like)
        dialog.press(R.id.button_like)
        assertEquals("one like on its way", 1, asked("like").size)
        assertEquals(words(false, false, false), dialog.words())
        fail("like", IOException())
        assertEquals(text(R.string.no_connection), lastToast())
        dialog.press(R.id.button_like)
        assertEquals("can try after a failure", 2, asked("like").size)
        answer("like", state(0))
        assertEquals(words(true, false, false), dialog.words())
        dialog.press(R.id.button_like)
        dialog.press(R.id.button_like)
        assertEquals("one unlike on its way", 3, asked("like").size)
        answer("like", state(0))
        assertEquals(words(false, false, false), dialog.words())
        dialog.press(R.id.button_like)
        assertEquals(4, asked("like").size)
        answer("like", state(-101))
        assertEquals(text(R.string.expired), lastToast())
        assertEquals(words(false, false, false), dialog.words())
    }

    @Test
    fun aSecondLikeStaysALike() {
        val dialog = open()
        fail("hasLike", IOException())
        dialog.press(R.id.button_like)
        answer("like", state(65006))
        assertEquals("was liked before", words(true, false, false), dialog.words())
        assertEquals("nothing to complain about", null, lastToast())
        dialog.press(R.id.button_like)
        assertEquals("can be taken back", 2, asked("like").last()[2])
    }

    /** Coins do not come back. */
    @Test
    fun aSecondPressDoesNotPayAgain() {
        val dialog = open()
        dialog.press(R.id.button_coin)
        dialog.press(R.id.button_coin)
        dialog.press(R.id.button_triple)
        assertEquals("one is on its way", 1, asked("giveCoin").size)
        assertEquals("this gives coins too", 0, asked("tripleAction").size)
        fail("giveCoin", IOException())
        dialog.press(R.id.button_triple)
        dialog.press(R.id.button_triple)
        dialog.press(R.id.button_coin)
        assertEquals("after a failure", 1, asked("tripleAction").size)
        assertEquals(1, asked("giveCoin").size)
        answer("tripleAction", state(-403))
        dialog.press(R.id.button_coin)
        assertEquals("after a refusal", 2, asked("giveCoin").size)
        answer("giveCoin", state(0))
        assertEquals(words(true, true, false), dialog.words())
        dialog.press(R.id.button_triple)
        assertEquals("after a success", 2, asked("tripleAction").size)
    }

    @Test
    fun knowsAVideoFromACollection() {
        val dialog = open(json("""{"id":170001,"title":"t"}"""))
        dialog.press(R.id.button_like)
        dialog.press(R.id.button_coin)
        fail("giveCoin", IOException())
        dialog.press(R.id.button_triple)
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
        assertEquals(listOf<Any?>(6L, 170001L), asked("getFavoriteFolders").last().dropLast(1))
        folders(0, 0)
        assertEquals(listOf<Any?>(170001L, true, "77"), asked("collection").last().dropLast(1))
        answer("collection", state(3))
        assertTrue("refused" in lastToast().orEmpty())
        answer("collection", state(0))
        assertEquals(words(false, false, true), dialog.words())
        dialog.press(R.id.button_collection)
        folders(0, 1)
        assertEquals(listOf<Any?>(170001L, false, "78"), asked("collection").last().dropLast(1))
        answer("collection", state(0))
        assertEquals(words(false, false, false), dialog.words())
        dialog.press(R.id.button_collection)
        folders()
        assertEquals(text(R.string.net_error), lastToast())
    }

    @Test
    fun asksFoldersOnlyOnceWhileLookingThemUp() {
        val panel = open()
        panel.press(R.id.button_collection)
        panel.press(R.id.button_collection)
        assertEquals("one folder query on its way", 1, asked("getFavoriteFolders").size)
        fail("getFavoriteFolders", IOException())
        assertEquals(text(R.string.no_connection), lastToast())
        panel.press(R.id.button_collection)
        assertEquals("can retry after a failure", 2, asked("getFavoriteFolders").size)
        answer("getFavoriteFolders", state(-352))
        assertEquals(text(R.string.request_limited_message).format(-352), lastToast())
        panel.press(R.id.button_collection)
        assertEquals("business refusal also unlocks", 3, asked("getFavoriteFolders").size)
        val list = """{"data":{"list":[{"id":77,"title":"a","fav_state":0},
            {"id":78,"title":"b","fav_state":0}]}}"""
        answer("getFavoriteFolders", json<BaseResponse<FavoriteFoldersWrapper>>(list))
        assertTrue("one chooser opens", dialog() != null)
        dialog()?.dismiss()
        idle()
        panel.press(R.id.button_collection)
        assertEquals("unlocked after the answer too", 4, asked("getFavoriteFolders").size)
        folders(0)
        answer("collection", state(0))
        assertEquals(words(false, false, true), panel.words())
    }

    @Test
    fun asksWhichFoldersToLeave() {
        val dialog = open()
        dialog.press(R.id.button_collection)
        folders(0)
        answer("collection", state(0))
        dialog.press(R.id.button_collection)
        folders(1, 0, 1)
        (dialog() as AlertDialog).listView.performItemClick(null, 0, 0)
        confirm()
        assertEquals(listOf(false, "79"), asked("collection").last().slice(1..2))
        answer("collection", state(0))
        assertEquals("one still holds it", words(false, false, true), dialog.words())
        dialog.press(R.id.button_collection)
        folders(1, 0, 1)
        confirm()
        assertEquals("all of them at first", "77,79", asked("collection").last()[2])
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

    /** Sends [text] and returns what the prompt held before. */
    private fun write(dialog: VideoActionsDialog, text: String): String {
        dialog.press(R.id.button_send_danmaku)
        val field = checkNotNull(promptField)
        return field.text.toString().also {
            field.setText(text)
            confirm()
        }
    }

    @Test
    fun sendsDanmaku() {
        val dialog = open(video().apply { cid = 11 })
        write(dialog, " ")
        assertEquals("nothing to send", 0, asked("postForm").size)
        write(dialog, " hello ")
        val form = (asked("postForm").single()[0] as Array<*>).toList()
        assertEquals("x/v2/dm/post", form[0])
        val fields = form.drop(1).chunked(2).associate { it[0] to it[1] }
        assertEquals("hello", fields["msg"])
        assertEquals("11", fields["oid"])
        assertEquals("4000", fields["progress"])
        answer("postForm", json<BaseBaseResponse>("""{"code":36703,"message":"too fast"}"""))
        assertEquals("弹幕没有发出去：too fast（36703）", lastToast())
        assertTrue(dialog.isShowing && sent.isEmpty())
        assertEquals("the text is kept", "hello", write(dialog, "again"))
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        assertEquals(listOf("again"), sent)
        assertFalse(dialog.isShowing)
    }

    private fun pick(index: Int) {
        val list = (dialog() as AlertDialog).listView
        list.performItemClick(list.getChildAt(index), index, index.toLong())
        idle()
    }

    private fun style() = (dialog() as AlertDialog).getButton(AlertDialog.BUTTON_NEUTRAL)

    @Test
    fun sendsDanmakuInAnotherStyle() {
        val dialog = open(video().apply { cid = 11 })
        dialog.press(R.id.button_send_danmaku)
        assertEquals("样式：滚动、白色", style().text)
        checkNotNull(promptField).setText("hello")
        style().performClick()
        idle()
        pick(1)
        pick(1)
        assertEquals("样式：顶部、红色", style().text)
        assertEquals("the text is kept", "hello", promptField?.text.toString())
        style().performClick()
        idle()
        dialog()?.cancel()
        idle()
        assertEquals("BACK changes nothing", "样式：顶部、红色", style().text)
        confirm()
        val form = (asked("postForm").single()[0] as Array<*>).toList()
        val fields = form.drop(1).chunked(2).associate { it[0] to it[1] }
        assertEquals("5", fields["mode"])
        assertEquals("${0xFE0302}", fields["color"])
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        assertEquals(listOf("hello"), sent)
        open(video()).press(R.id.button_send_danmaku)
        assertEquals("the style stays", "样式：顶部、红色", style().text)
        style().performClick()
        idle()
        pick(0)
        pick(0)
    }

    @Test
    fun aDanmakuOnItsWayIsNotSentAgain() {
        val dialog = open(video().apply { cid = 11 })
        write(dialog, "hello")
        assertEquals(1, asked("postForm").size)
        dialog.press(R.id.button_send_danmaku)
        assertEquals("draft is offered", "hello", promptField?.text.toString())
        checkNotNull(promptField).setText("again while sending")
        confirm()
        assertEquals("still one on its way", 1, asked("postForm").size)
        assertTrue(dialog.isShowing && sent.isEmpty())
        answer("postForm", json<BaseBaseResponse>("""{"code":36703,"message":"too fast"}"""))
        assertEquals("弹幕没有发出去：too fast（36703）", lastToast())
        assertEquals("failed draft is the one sent", "hello", write(dialog, "again"))
        assertEquals(2, asked("postForm").size)
        answer("postForm", json<BaseBaseResponse>("""{"code":0}"""))
        assertEquals(listOf("again"), sent)
        assertFalse(dialog.isShowing)
    }

    @Test
    fun sendsNothingSignedOut() {
        account.signedIn = false
        open().press(R.id.button_send_danmaku)
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertFalse(dialog() is AlertDialog)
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
