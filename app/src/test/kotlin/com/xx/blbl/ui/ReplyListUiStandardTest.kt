package com.xx.blbl.ui

import android.app.Dialog
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.model.interaction.CommentPage
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.dialog.CommentsPanel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Reply list inside the comments panel against STANDARD U1, U6, U9 and focus return. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReplyListUiStandardTest : UiStandardTestBase() {
    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun column(view: View): ViewGroup =
        (view as ViewGroup).takeIf { it.childCount == 2 } ?: column(view.getChildAt(0))

    private fun commentJson(id: Int, rcount: Int = 0, text: String = "回复正文 $id") =
        """{"rpid":$id,"like":12,"rcount":$rcount,"ctime":1,"member":{"uname":"user $id",
            "level_info":{"current_level":4}},"content":{"message":"$text"}}"""

    private fun answerPage(comments: String, count: Int = 20) {
        answer(
            "comments",
            json<BaseResponse<CommentPage>>(
                """{"data":{"page":{"num":1,"count":$count},"replies":[$comments]}}"""
            )
        )
        idle(500)
    }

    private fun pressKey(dialog: Dialog, code: Int) {
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        idle(300)
        layoutScreen()
    }

    private fun focusOf(dialog: Dialog): View? = checkNotNull(dialog.window).decorView.findFocus()

    @Test
    fun replyListMeetsStandardInDarkAndLightThemes() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "light" to 2)) {
            useTheme(theme)
            layoutScreen()
            val panel = CommentsPanel(activity, 1).apply { show() }
            idle()
            val roots = (1..6).joinToString(",") { commentJson(it, rcount = 3, text = "主评论 $it") }
            answerPage(roots, count = 6)
            val decor = checkNotNull(panel.window).decorView
            val panelColumn = column(panel.requireViewById(android.R.id.content))
            val top = panelColumn.getChildAt(0) as ViewGroup
            val header = top.getChildAt(0) as TextView
            val write = top.getChildAt(1) as TextView
            val list = panelColumn.getChildAt(1) as RecyclerView

            list.row(2).requestFocus()
            idle(200)
            pressKey(panel, KeyEvent.KEYCODE_DPAD_CENTER)
            answerPage(
                (101..106).joinToString(",") { commentJson(it, text = "这是第 $it 条回复的正文内容") },
                count = 6
            )
            if (!header.text.toString().startsWith("‹ 回复")) {
                errors.add(
                    "$name CENTER on a comment with replies did not open replies: ${header.text}"
                )
            }
            checkBody("$name reply header", header, errors)
            checkBody("$name write reply", write, errors)
            if (!header.isFocused) errors.add("$name header not focused after opening replies")

            fun parts(row: View) = (row as ViewGroup).getChildAt(1).let { c ->
                List(3) { (c as ViewGroup).getChildAt(it) as TextView }
            }
            val row0 = checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
            val row1 = checkNotNull(list.findViewHolderForAdapterPosition(1)).itemView
            val p0 = parts(row0)
            val p1 = parts(row1)
            checkBody("$name root message in replies", p0[1], errors)
            checkBody("$name reply message", p1[1], errors)
            for ((label, t) in listOf(
                "name0" to p0[0],
                "num0" to p0[2],
                "name1" to p1[0],
                "num1" to p1[2]
            )) {
                if (t.textSize < 23f) errors.add("$name $label size ${t.textSize} < 23px")
            }

            checkContrast(
                "$name replies unfocused",
                decor,
                listOf("name0" to p0[0], "msg0" to p0[1], "num0" to p0[2], "msg1" to p1[1]),
                errors,
                panel
            )
            checkContrast(
                "$name reply header unfocused",
                decor,
                listOf("header" to header, "write" to write),
                errors,
                panel
            )

            for ((label, button) in listOf("header" to header, "write" to write)) {
                button.requestFocus()
                idle(300)
                checkContrast("$name $label focused", decor, listOf(label to button), errors, panel)
                focusIndicator("$name $label", button, decor, panel, errors)
            }
            row1.requestFocus()
            idle(300)
            checkContrast(
                "$name reply row focused",
                decor,
                listOf("name" to p1[0], "msg" to p1[1], "num" to p1[2]),
                errors,
                panel
            )
            focusIndicator("$name reply row", row1, decor, panel, errors)

            header.requestFocus()
            idle(200)
            if (goInDialog(panel, header, View.FOCUS_RIGHT) !== write) {
                errors.add("$name RIGHT from reply header -> ${desc(focusOf(panel))}")
            }
            if (goInDialog(panel, write, View.FOCUS_LEFT) !== header) {
                errors.add("$name LEFT from write reply -> ${desc(focusOf(panel))}")
            }
            val downFromHeader = goInDialog(panel, header, View.FOCUS_DOWN)
            if (downFromHeader == null || !inside(list, downFromHeader)) {
                errors.add("$name DOWN from reply header -> ${desc(downFromHeader)}")
            }
            row0.requestFocus()
            idle(200)
            val afterDown = goInDialog(panel, row0, View.FOCUS_DOWN)
            if (afterDown == null || afterDown === row0 || !inside(list, afterDown)) {
                errors.add("$name DOWN from root row did not reach replies -> ${desc(afterDown)}")
            }
            val holderRow = afterDown?.let { list.findContainingItemView(it) }
            if (holderRow != null && (holderRow.top < 0 || holderRow.bottom > list.height)) {
                errors.add(
                    "$name focused reply row clipped: top=${holderRow.top} " +
                        "bottom=${holderRow.bottom} listH=${list.height}"
                )
            }
            var cursor: View? = afterDown
            repeat(4) {
                cursor = cursor?.let { goInDialog(panel, it, View.FOCUS_UP) }
            }
            if (focusOf(panel)?.let { inside(panelColumn, it) } != true) {
                errors.add(
                    "$name repeated UP from reply list lost focus -> ${desc(focusOf(panel))}"
                )
            }

            pressKey(panel, KeyEvent.KEYCODE_BACK)
            idle(500)
            layoutScreen()
            idle(300)
            if (!panel.isShowing) {
                errors.add("$name BACK in replies closed the whole panel")
            } else {
                if (header.text.toString().startsWith("‹ 回复")) {
                    errors.add("$name BACK did not close replies")
                }
                val backRow = list.findViewHolderForAdapterPosition(2)?.itemView
                if (backRow?.isFocused != true) {
                    errors.add(
                        "$name after closing replies focus not on comment 2 -> ${desc(
                            focusOf(panel)
                        )}"
                    )
                }
            }
            panel.dismiss()
            idle(200)
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    @Test
    fun longRootCommentDoesNotTrapDownKey() {
        useTheme(1)
        layoutScreen()
        val panel = CommentsPanel(activity, 1).apply { show() }
        idle()
        val longText = "很长的主评论内容，用户写了很多字，超过一屏的高度。".repeat(25)
        answerPage(commentJson(99, rcount = 5, text = longText), count = 1)
        val panelColumn = column(panel.requireViewById(android.R.id.content))
        val list = panelColumn.getChildAt(1) as RecyclerView
        list.row(0).performClick()
        idle()
        answerPage(
            (201..205).joinToString(",") { commentJson(it, text = "长主评论下的回复 $it") },
            count = 5
        )
        val header = (panelColumn.getChildAt(0) as ViewGroup).getChildAt(0) as TextView
        header.requestFocus()
        idle(200)
        val first = goInDialog(panel, header, View.FOCUS_DOWN)
        val firstRow = first?.let { list.findContainingItemView(it) }
        val firstPos = firstRow?.let { list.getChildAdapterPosition(it) } ?: -1
        val second = first?.let { goInDialog(panel, it, View.FOCUS_DOWN) }
        val secondRow = second?.let { list.findContainingItemView(it) }
        val secondPos = secondRow?.let { list.getChildAdapterPosition(it) } ?: -1
        val stuck =
            second == null || !inside(list, second) || first === second || secondPos <= firstPos
        val clipped = secondRow != null &&
            (secondRow.top < 0 || secondRow.bottom > list.height)
        assertTrue(
            "long root comment traps or clips DOWN: pos $firstPos (${first?.height}px, " +
                "list ${list.height}px) -> pos $secondPos (${desc(second)}, " +
                "rowTop=${secondRow?.top}, rowBottom=${secondRow?.bottom}) clipped=$clipped",
            !stuck && !clipped
        )
        panel.dismiss()
        idle(200)
    }
}
