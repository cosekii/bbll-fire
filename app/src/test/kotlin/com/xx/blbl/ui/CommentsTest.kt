package com.xx.blbl.ui

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.interaction.CommentPage
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.dialog.CommentsPanel
import com.xx.blbl.ui.dialog.promptField
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val COMMENTS = "comments"

/** The comments beside the video. */
class CommentsTest : ListTest() {
    private fun open() = CommentsPanel(activity, 1).apply {
        show()
        idle()
    }

    private val CommentsPanel.panel
        get() = requireViewById<ViewGroup>(android.R.id.content).getChildAt(0).let(::column)

    @Suppress("DEPRECATION")
    private fun CommentsPanel.back() = onBackPressed()

    /** AppCompat may wrap the view in one of its own. */
    private fun column(view: View): ViewGroup =
        (view as ViewGroup).takeIf { it.childCount == 2 } ?: column(view.getChildAt(0))

    private val CommentsPanel.top get() = panel.getChildAt(0) as ViewGroup
    private val CommentsPanel.header get() = top.getChildAt(0) as TextView
    private val CommentsPanel.write get() = top.getChildAt(1) as TextView
    private val CommentsPanel.list get() = panel.getChildAt(1) as RecyclerView

    private fun CommentsPanel.size() = checkNotNull(list.adapter).itemCount

    /** Name, text and numbers of a comment. */
    private fun CommentsPanel.words(position: Int): List<String> {
        val column = (list.row(position) as ViewGroup).getChildAt(1) as ViewGroup
        return List(3) { (column.getChildAt(it) as TextView).text.toString() }
    }

    private fun comment(id: Int, more: String = "", content: String = "") =
        """{"rpid":$id,"like":12,"ctime":1,"member":{"uname":"user $id",
        "level_info":{"current_level":4}},"content":{"message":" text $id "$content}$more}"""

    private fun page(comments: List<String>, more: String = "", count: Int = 30) {
        val data = """{"data":{"page":{"num":1,"count":$count},"replies":$comments$more}}"""
        answer(COMMENTS, json<BaseResponse<CommentPage>>(data))
        idle()
    }

    private fun sent() = asked(COMMENTS).last().dropLast(1)

    private fun CommentsPanel.press() {
        header.performClick()
        idle()
    }

    @Test
    fun showsTheComments() {
        val panel = open()
        assertEquals(listOf<Any?>(1, 1L, 0L, 1, 1), sent())
        assertTrue(panel.header.isFocused)
        val pinned = comment(9, ""","action":1,"rcount":3""", ""","pictures":[{"img_src":"//p"}]""")
        page(listOf(comment(1), comment(2)), ""","upper":{"top":$pinned}""")
        assertEquals("评论 30　最热 ⇄", panel.header.text.toString())
        val (name, words, numbers) = panel.words(0)
        assertEquals("置顶 · user 9  LV4", name)
        assertEquals("text 9", words)
        assertTrue(numbers, numbers.endsWith("　已赞 12　回复 3　图片 1"))
        assertEquals("user 1  LV4", panel.words(1)[0])
        assertTrue(panel.words(1)[2].endsWith("　赞 12"))
    }

    @Test
    fun keepsPanelMarginsAndGaps() {
        val panel = open()
        page(listOf(comment(1), comment(2)))
        val decor = checkNotNull(panel.window).decorView
        assertEquals(0, decor.paddingRight)
        assertEquals(Look.px(48), decor.paddingTop)
        assertEquals(Look.px(48), decor.paddingBottom)
        assertEquals(Look.px(16), panel.panel.paddingLeft)
        assertEquals(Look.px(8), panel.panel.paddingTop)
        assertEquals(Look.px(80), panel.panel.paddingRight)
        val writeParams = panel.write.layoutParams as ViewGroup.MarginLayoutParams
        assertEquals(Look.px(16), writeParams.leftMargin)
        assertEquals(Look.px(16), panel.list.paddingBottom)
        val row = panel.list.row(0)
        val rowParams = row.layoutParams as ViewGroup.MarginLayoutParams
        assertEquals(Look.px(16), rowParams.topMargin)
        assertEquals(Look.px(24), row.paddingLeft)
        assertEquals(Look.px(16), row.paddingTop)
        assertEquals(Look.px(24), row.paddingRight)
        assertEquals(Look.px(16), row.paddingBottom)
        val column = (row as ViewGroup).getChildAt(1) as ViewGroup
        assertEquals(Look.px(16), column.paddingLeft)
    }

    @Test
    fun leavesRoomForHeaderText() {
        val panel = open()
        assertEquals(Look.px(16), panel.header.paddingLeft)
        assertEquals(Look.px(16), panel.header.paddingRight)
        assertEquals(Look.px(16), panel.write.paddingLeft)
        assertEquals(1, panel.header.lineCount)
    }

    @Test
    fun loadsPagesInEitherOrder() {
        val panel = open()
        page(List(20) { comment(it) })
        assertEquals("not yet", 1, asked(COMMENTS).size)
        panel.list.row(19)
        assertEquals(listOf<Any?>(1, 1L, 0L, 1, 2), sent())
        fail(COMMENTS, IOException())
        idle()
        assertTrue(lastToast().orEmpty().startsWith("评论加载失败："))
        panel.list.row(0)
        panel.list.row(19)
        page(listOf(comment(50)))
        assertEquals(21, panel.size())
        panel.press()
        assertEquals("by time", listOf<Any?>(1, 1L, 0L, 0, 1), sent())
        assertEquals(0, panel.size())
        page(listOf(comment(1)))
        assertEquals("评论 30　最新 ⇄", panel.header.text.toString())
        page(emptyList())
        val count = asked(COMMENTS).size
        panel.list.row(0)
        assertEquals("that was the end", count, asked(COMMENTS).size)
    }

    @Test
    fun saysWhyThereAreNone() {
        val panel = open()
        fail(COMMENTS, IOException())
        idle()
        assertTrue(panel.header.text.endsWith("\n按确定键重新加载"))
        panel.press()
        assertEquals("the same order", listOf<Any?>(1, 1L, 0L, 1, 1), sent())
        answer(COMMENTS, json<BaseResponse<CommentPage>>("""{"code":-1,"message":"closed"}"""))
        idle()
        assertTrue("closed" in panel.header.text)
        panel.press()
        page(emptyList())
        assertEquals("还没有评论，或 UP 主关闭了评论区", panel.header.text.toString())
        panel.press()
        page(emptyList())
        assertEquals("登录后才能看最新评论，按确定键看最热", panel.header.text.toString())
    }

    @Test
    fun saysThatMoreNeedAnAccount() {
        val panel = open()
        page(List(3) { comment(it) })
        page(emptyList(), count = 0)
        assertEquals("评论 30　最热 ⇄　登录后看全部", panel.header.text.toString())
        panel.press()
        page(List(3) { comment(it) }, count = 3)
        page(emptyList(), count = 0)
        assertEquals("these are all", "评论 3　最新 ⇄", panel.header.text.toString())
    }

    @Test
    fun saysNothingAboutAccountsWhenSignedIn() = signedIn {
        val panel = open()
        page(List(3) { comment(it) })
        page(emptyList(), count = 0)
        assertEquals("评论 30　最热 ⇄", panel.header.text.toString())
    }

    @Test
    fun opensTheReplies() {
        val panel = open()
        page(List(3) { comment(it, ""","rcount":2""") }, count = 3)
        page(emptyList())
        panel.list.row(1).performClick()
        idle()
        assertEquals(listOf<Any?>(1, 1L, 1L, 1, 1), sent())
        page(listOf(comment(7)), count = 2)
        assertEquals("‹ 回复 2", panel.header.text.toString())
        assertEquals(listOf("text 1", "text 7"), List(2) { panel.words(it)[1] })
        assertTrue(panel.header.isFocused)
        panel.list.row(1).performClick()
        idle()
        assertEquals("replies have none", 2, panel.size())
        val late = callback(COMMENTS)
        panel.back()
        idle()
        assertEquals("评论 3　最热 ⇄", panel.header.text.toString())
        assertEquals(3, panel.size())
        assertTrue(panel.list.row(1).isFocused)
        late.onFailure(IOException())
        idle()
        assertEquals("评论 3　最热 ⇄", panel.header.text.toString())
        panel.list.row(0).performClick()
        idle()
        panel.press()
        assertEquals(3, panel.size())
        panel.back()
        assertFalse(panel.isShowing)
    }

    @Test
    fun likesAComment() {
        val panel = open()
        page(listOf(comment(1), comment(2)))
        panel.list.row(1).performLongClick()
        val form = "x/v2/reply/action type 1 oid 1 rpid 2 action"

        fun form() = (asked("postForm").last()[0] as Array<*>).joinToString(" ")
        assertEquals("$form 1", form())
        fail("postForm", IOException())
        idle()
        assertTrue(lastToast().orEmpty().startsWith("点赞失败："))
        answer("postForm", BaseBaseResponse())
        idle()
        assertTrue(panel.words(1)[2].endsWith("　已赞 13"))
        panel.list.row(1).performLongClick()
        assertEquals("$form 0", form())
        answer("postForm", BaseBaseResponse())
        idle()
        assertTrue(panel.words(1)[2].endsWith("　赞 12"))
    }

    @Test
    fun likingLocksOnlyThatCommentUntilItAnswers() {
        val panel = open()
        page(listOf(comment(1), comment(2)))
        panel.list.row(0).performLongClick()
        panel.list.row(0).performLongClick()
        assertEquals("same comment is sent once", 1, asked("postForm").size)
        panel.list.row(1).performLongClick()
        assertEquals("another comment is not blocked", 2, asked("postForm").size)
        panel.list.row(0).performLongClick()
        assertEquals("row 0 is still on its way", 2, asked("postForm").size)
        answer("postForm", BaseBaseResponse())
        idle()
        assertTrue(panel.words(1)[2].endsWith("　已赞 13"))
        panel.list.row(1).performLongClick()
        assertEquals("can unlike after the answer", 3, asked("postForm").size)
        fail("postForm", IOException())
        idle()
        assertTrue(lastToast().orEmpty().startsWith("点赞失败："))
        assertTrue("failed unlike keeps like", panel.words(1)[2].endsWith("　已赞 13"))
        panel.list.row(1).performLongClick()
        assertEquals("can retry after failure", 4, asked("postForm").size)
        panel.list.row(0).performLongClick()
        assertEquals("row 0 never unlocked", 4, asked("postForm").size)
        assertTrue(panel.words(0)[2].endsWith("　赞 12"))
    }

    private fun CommentsPanel.write(text: String): String {
        write.performClick()
        idle()
        val field = checkNotNull(promptField)
        return field.text.toString().also {
            field.setText(text)
            (dialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            idle()
        }
    }

    private fun form() = (asked("postForm").last()[0] as Array<*>).joinToString(" ")

    @Test
    fun writesAComment() = signedIn {
        val panel = open()
        page(listOf(comment(1)))
        panel.write("")
        assertEquals(0, asked("postForm").size)
        panel.write("nice")
        assertEquals("x/v2/reply/add type 1 oid 1 message nice plat 1", form())
        fail("postForm", IOException())
        idle()
        assertTrue(lastToast().orEmpty().startsWith("评论没有发出去："))
        assertEquals("the text is kept", "nice", panel.write("nice"))
        answer("postForm", BaseBaseResponse())
        idle()
        assertEquals("评论已发送", lastToast())
        assertEquals("the latest first", listOf<Any?>(1, 1L, 0L, 0, 1), sent())
        assertEquals("", panel.write(""))
    }

    @Test
    fun aCommentOnItsWayIsNotSentTwice() = signedIn {
        val panel = open()
        page(listOf(comment(1)))
        panel.write("first")
        assertEquals(1, asked("postForm").size)
        panel.write.performClick()
        idle()
        val field = checkNotNull(promptField)
        assertEquals("first", field.text.toString())
        field.setText("second while sending")
        (dialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals("only one reply/add on its way", 1, asked("postForm").size)
        answer("postForm", BaseBaseResponse())
        idle()
        assertEquals("评论已发送", lastToast())
        assertEquals("draft cleared after success", "", panel.write(""))
        assertEquals(1, asked("postForm").size)
        panel.write("kept on failure")
        assertEquals(2, asked("postForm").size)
        fail("postForm", IOException())
        idle()
        assertTrue(lastToast().orEmpty().startsWith("评论没有发出去："))
        assertEquals("draft kept after failure", "kept on failure", panel.write("try again"))
        assertEquals(3, asked("postForm").size)
        answer("postForm", BaseBaseResponse())
        idle()
        assertEquals("评论已发送", lastToast())
    }

    @Test
    fun keepsTheOrderWhenRepliesOpenWhileSending() = signedIn {
        val panel = open()
        page(listOf(comment(7)))
        panel.write("nice")
        panel.list.row(0).performClick()
        idle()
        answer("postForm", BaseBaseResponse())
        idle()
        assertEquals("still the replies", 7L, sent()[2])
        panel.back()
        assertEquals("评论 30　最热 ⇄", panel.header.text.toString())
        panel.press()
        assertEquals("turns to the latest", listOf<Any?>(1, 1L, 0L, 0, 1), sent())
    }

    @Test
    fun repliesToAComment() = signedIn {
        val panel = open()
        page(listOf(comment(7)))
        assertEquals("写评论", panel.write.text.toString())
        panel.list.row(0).performClick()
        idle()
        assertEquals("写回复", panel.write.text.toString())
        page(emptyList())
        panel.write("yes")
        assertEquals("x/v2/reply/add type 1 oid 1 message yes plat 1 root 7 parent 7", form())
        val before = asked(COMMENTS).size
        answer("postForm", BaseBaseResponse())
        idle()
        assertEquals(before + 1, asked(COMMENTS).size)
        assertEquals(7L, sent()[2])
        panel.back()
        assertEquals("写评论", panel.write.text.toString())
    }

    @Test
    fun writesNothingSignedOut() {
        open().write.performClick()
        assertEquals(text(R.string.need_sign_in), lastToast())
        assertFalse(dialog() is AlertDialog)
    }

    private val pictures = ""","pictures":[{"img_src":"//a"},{"img_src":"//b"}]"""

    private fun showsPictures() = dialog()?.javaClass?.simpleName == "PictureViewer"

    @Test
    fun opensThePictures() {
        val panel = open()
        page(listOf(comment(1, content = pictures), comment(2, ""","rcount":1""", pictures)))
        panel.list.row(0).performClick()
        idle()
        assertTrue(showsPictures())
        checkNotNull(dialog()).dismiss()
        panel.list.row(1).performClick()
        idle()
        assertEquals("the replies first", 2L, sent()[2])
        page(emptyList())
        panel.list.row(0).performClick()
        idle()
        assertTrue(showsPictures())
    }

    private fun words(view: View): List<String> = when (view) {
        is TextView -> listOf("${view.text}").filter { view.visibility == View.VISIBLE }
        is ViewGroup -> (0 until view.childCount).flatMap { words(view.getChildAt(it)) }
        else -> emptyList()
    }

    @Test
    fun turnsThePictures() {
        val panel = open()
        page(listOf(comment(1, content = pictures)))
        panel.list.row(0).performClick()
        idle()
        val viewer = checkNotNull(dialog())

        fun words() = words(checkNotNull(viewer.window).decorView).single()

        fun press(key: Int) = viewer.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        assertTrue(words(), words().startsWith("1 / 2"))
        assertTrue(press(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertTrue(words(), words().startsWith("2 / 2"))
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue("the last one", words().startsWith("2 / 2"))
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(words(), words().startsWith("1 / 2"))
    }
}
