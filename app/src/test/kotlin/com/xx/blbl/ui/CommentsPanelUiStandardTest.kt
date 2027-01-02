package com.xx.blbl.ui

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

/** Comments panel against STANDARD U1 (body >= 29px), U6 (dpad), U9 (contrast >= 4.5) and focus. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CommentsPanelUiStandardTest : UiStandardTestBase() {
    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun column(view: View): ViewGroup =
        (view as ViewGroup).takeIf { it.childCount == 2 } ?: column(view.getChildAt(0))

    private fun commentJson(id: Int) =
        """{"rpid":$id,"like":12,"rcount":3,"ctime":1,"member":{"uname":"user $id",
            "level_info":{"current_level":4}},"content":{"message":"这是第 $id 条评论的正文内容"}}"""

    @Test
    fun commentsPanelMeetsStandardInDarkAndLightThemes() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "light" to 2)) {
            useTheme(theme)
            layoutScreen()
            val panel = CommentsPanel(activity, 1).apply { show() }
            idle()
            val replies = (1..8).joinToString(",") { commentJson(it) }
            val data = """{"data":{"page":{"num":1,"count":20},"replies":[$replies]}}"""
            answer("comments", json<BaseResponse<CommentPage>>(data))
            idle(500)
            val decor = checkNotNull(panel.window).decorView
            val panelColumn = column(panel.requireViewById(android.R.id.content))
            val top = panelColumn.getChildAt(0) as ViewGroup
            val header = top.getChildAt(0) as TextView
            val write = top.getChildAt(1) as TextView
            val list = panelColumn.getChildAt(1) as RecyclerView
            if (list.childCount <
                3
            ) {
                errors.add("$name comment list has ${list.childCount} children")
            }
            checkBody("$name header", header, errors)
            checkBody("$name write", write, errors)
            val row0 = checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
            val row2 = checkNotNull(list.findViewHolderForAdapterPosition(2)).itemView

            fun textsOf(row: View) = (row as ViewGroup).getChildAt(1).let { c ->
                List(3) { (c as ViewGroup).getChildAt(it) as TextView }
            }
            val parts0 = textsOf(row0)
            checkBody("$name message", parts0[1], errors)

            // Unfocused row while focus is on the header.
            header.requestFocus()
            idle(300)
            if (!header.isFocused) errors.add("$name header not focused by D-pad focus")
            checkContrast(
                "$name comments unfocused row",
                decor,
                listOf("name" to parts0[0], "message" to parts0[1], "num" to parts0[2]),
                errors,
                panel
            )
            val parts2 = textsOf(row2)
            checkContrast(
                "$name comments unfocused row2",
                decor,
                listOf("name" to parts2[0], "message" to parts2[1], "num" to parts2[2]),
                errors,
                panel
            )

            for ((label, button) in listOf("header" to header, "write" to write)) {
                button.requestFocus()
                idle(300)
                if (!button.isFocused) errors.add("$name $label not focused")
                checkContrast("$name $label focused", decor, listOf(label to button), errors, panel)
                focusIndicator("$name $label", button, decor, panel, errors)
            }

            row0.requestFocus()
            idle(300)
            if (!row0.isFocused) errors.add("$name row0 not focused")
            checkContrast(
                "$name row0 focused",
                decor,
                listOf("name" to parts0[0], "message" to parts0[1], "num" to parts0[2]),
                errors,
                panel
            )
            focusIndicator("$name row0", row0, decor, panel, errors)

            header.requestFocus()
            idle()
            if (goInDialog(panel, header, View.FOCUS_RIGHT) !== write) {
                errors.add("$name comments RIGHT from header did not reach write")
            }
            if (goInDialog(panel, write, View.FOCUS_LEFT) !== header) {
                errors.add("$name comments LEFT from write did not reach header")
            }
            val down = goInDialog(panel, header, View.FOCUS_DOWN)
            if (down == null || !inside(list, down)) {
                errors.add("$name comments DOWN from header -> ${desc(down)}")
            }
            row0.requestFocus()
            idle()
            val rowDown = goInDialog(panel, row0, View.FOCUS_DOWN)
            if (rowDown == null || !inside(list, rowDown) || rowDown === row0) {
                errors.add("$name comments DOWN from row0 -> ${desc(rowDown)}")
            }
            row0.requestFocus()
            idle()
            val rowUp = goInDialog(panel, row0, View.FOCUS_UP)
            if (rowUp !== header && rowUp !== write) {
                errors.add("$name comments UP from row0 -> ${desc(rowUp)}")
            }
            val topUp = goInDialog(panel, header, View.FOCUS_UP)
            if (topUp == null || !inside(panelColumn, topUp)) {
                errors.add("$name comments UP from header lost focus -> ${desc(topUp)}")
            }
            panel.dismiss()
            idle(200)
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }
}
