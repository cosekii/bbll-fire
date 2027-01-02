package com.xx.blbl.ui

import android.graphics.Color
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionModel
import com.xx.blbl.network.response.CollectionVideosResponse
import com.xx.blbl.network.response.SeasonFavModel
import com.xx.blbl.ui.user.CollectionFragment
import com.xx.blbl.ui.view.AmbientBackground
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Collection page against STANDARD U1 (body >= 29px), U6 (dpad), U9 (contrast >= 4.5) and focus. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CollectionUiStandardTest : UiStandardTestBase() {
    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun openCollection(theme: Int): Pair<CollectionFragment, View> {
        useTheme(theme)
        account.signedIn = true
        val model = CollectionModel().apply {
            mid = 5
            season_id = 7L
            name = "合集标题文字"
            total = 40
        }
        val page = show(
            CollectionFragment().apply { arguments = bundleOf("model" to model) }
        )
        val archives = (1..30).joinToString(",") { id ->
            """{"aid":${100 + id},"bvid":"BV${100 + id}","title":"第 $id 集视频标题",
                "duration":125,"pubdate":1700000000,"owner":{"name":"UP主名字$id"},
                "stat":{"view":12345,"danmaku":678}}"""
        }
        answer(
            "getCollectionVideos",
            json<BaseResponse<CollectionVideosResponse>>(
                """{"code":0,"data":{"archives":[$archives],"page":{"total":40}}}"""
            )
        )
        idle()
        answer(
            "getSeasonFav",
            json<BaseResponse<SeasonFavModel>>(
                """{"code":0,"data":{"season_fav":false},"message":"0"}"""
            )
        )
        idle(500)
        layoutScreen()
        return page to page.requireView()
    }

    private fun brightCover(list: androidx.recyclerview.widget.RecyclerView, ambient: Float?) {
        if (ambient != null) {
            val white = IntArray(160 * 90) { Color.WHITE }
            activity.findViewById<ImageView>(R.id.mainBackgroundImage)
                .setImageBitmap(AmbientBackground.enlarge(white, 160, 90, ambient))
        }
        for (i in 0 until list.childCount) {
            list.getChildAt(i)?.findViewById<ImageView>(R.id.imageView)?.setImageDrawable(
                Color.WHITE.toDrawable()
            )
        }
    }

    @Test
    fun collectionPageMeetsStandardAcrossThemes() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "light" to 2, "classics" to 3)) {
            val (page, root) = openCollection(theme)
            val list = page.list()
            val button = root.findViewById<TextView>(R.id.button_group)
            val title = root.findViewById<TextView>(R.id.text_main_title)
            assertTrue("$name fav button visible", button.isShown)
            checkBody("$name collection title", title, errors)
            checkBody("$name collection button", button, errors)
            val decor = activity.window.decorView
            val levels = if (theme != 2) {
                listOf("std" to 0.34f, "high" to 0.5f)
            } else {
                listOf("light" to null)
            }

            for ((levelName, ambient) in levels) {
                val tag = "$name/$levelName"
                brightCover(list, ambient)

                val sample = mutableListOf<Pair<String, TextView>>()
                for (pos in 0 until minOf(8, list.childCount)) {
                    val row = checkNotNull(list.findViewHolderForAdapterPosition(pos)).itemView
                    sample.add("title$pos" to row.findViewById(R.id.textView))
                    sample.add("owner$pos" to row.findViewById(R.id.textView_owner))
                }
                list.row(0).requestFocus()
                idle(300)
                brightCover(list, ambient)
                if (button.isFocused) errors.add("$tag card0 focus left focus on button")
                checkContrast("$tag header", decor, listOf("title" to title), errors)
                checkContrast("$tag cards unfocused", decor, sample, errors)
                checkContrast("$tag button unfocused", decor, listOf("fav" to button), errors)

                button.requestFocus()
                idle(300)
                brightCover(list, ambient)
                if (!button.isFocused) errors.add("$tag fav button not focused")
                checkContrast("$tag button focused", decor, listOf("fav" to button), errors)
                focusIndicator("$tag fav button", button, decor, null, errors)

                for (pos in listOf(0, 3, 5)) {
                    val row = list.row(pos)
                    assertTrue("$tag card $pos takes focus", row.requestFocus())
                    idle(500)
                    brightCover(list, ambient)
                    layoutScreen()
                    val cover = row.findViewById<View>(R.id.cover)
                    if (cover.scaleX <= 1.02f) {
                        errors.add("$tag card $pos focused cover did not grow: ${cover.scaleX}")
                    }
                    clipProblem(decor, cover)?.let { problem ->
                        errors.add("$tag card $pos focused cover clipped: $problem")
                    }
                    val texts = listOf(
                        "title" to row.findViewById<TextView>(R.id.textView),
                        "owner" to row.findViewById<TextView>(R.id.textView_owner),
                        "views" to row.findViewById<TextView>(R.id.text_play_count),
                        "dm" to row.findViewById<TextView>(R.id.text_danmaku_count),
                        "dur" to row.findViewById<TextView>(R.id.text_duration)
                    )
                    checkContrast("$tag card $pos focused", decor, texts, errors)
                }
            }

            // D-pad navigation without traps.
            val card0 = list.row(0)
            card0.requestFocus()
            idle(300)
            val toRight = go(card0, View.FOCUS_RIGHT, errors, "$name card0 RIGHT")
            if (toRight == null || !inside(list, toRight) || toRight === card0) {
                errors.add("$name card0 RIGHT did not move inside list -> ${desc(toRight)}")
            }
            card0.requestFocus()
            idle(200)
            val toDown = go(card0, View.FOCUS_DOWN, errors, "$name card0 DOWN")
            if (toDown == null || !inside(list, toDown) || toDown === card0) {
                errors.add("$name card0 DOWN did not move to next row -> ${desc(toDown)}")
            }
            card0.requestFocus()
            idle(200)
            val upFromCard0 = go(card0, View.FOCUS_UP, errors, "$name card0 UP")
            var cursor = decor.findFocus()
            var reachedButton = cursor === button
            for (dir in listOf(View.FOCUS_UP, View.FOCUS_LEFT, View.FOCUS_RIGHT, View.FOCUS_UP)) {
                if (reachedButton) break
                val from = cursor ?: upFromCard0 ?: card0
                cursor = go(from, dir, errors, "$name reach button")
                reachedButton = cursor === button
            }
            if (!reachedButton) {
                errors.add(
                    "$name subscribe button not reachable by D-pad from card0 " +
                        "(UP landed on ${desc(upFromCard0)})"
                )
            }
            button.requestFocus()
            idle(200)
            val downFromButton = go(button, View.FOCUS_DOWN, errors, "$name button DOWN")
            if (downFromButton == null || !inside(list, downFromButton)) {
                errors.add("$name button DOWN did not return to list -> ${desc(downFromButton)}")
            }
            card0.requestFocus()
            idle(200)
            val leftEdge = go(card0, View.FOCUS_LEFT, errors, "$name card0 LEFT")
            if (leftEdge != null && (!leftEdge.isShown || leftEdge.id == R.id.view_park)) {
                errors.add("$name card0 LEFT stranded at ${desc(leftEdge)}")
            }
            activity.back()
            idle()
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }
}
