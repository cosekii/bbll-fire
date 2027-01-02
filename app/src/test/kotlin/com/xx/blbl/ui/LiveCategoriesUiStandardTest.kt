package com.xx.blbl.ui

import android.graphics.Color
import android.graphics.RectF
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.live.LiveAreaCategory
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.ui.live.LiveCategoriesFragment
import com.xx.blbl.ui.view.AmbientBackground
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Live area page (LiveCategoriesFragment) against STANDARD U1, U2, U3, U6, U9 and clipping. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveCategoriesUiStandardTest : UiStandardTestBase() {
    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun openAreas(theme: Int): LiveCategoriesFragment {
        useTheme(theme)
        val areas = (1..24).map { i ->
            LiveAreaCategory().apply {
                id = i.toLong()
                name = if (i % 3 == 0) "热门游戏分区$i" else "游戏分区$i"
            }
        }
        val group = LiveAreaCategoryParent().apply {
            name = "手游"
            list = areas
        }
        val page = show(
            LiveCategoriesFragment().apply { arguments = bundleOf("category" to group) }
        )
        idle(400)
        layoutScreen()
        return page
    }

    private fun levelsFor(theme: Int): List<Pair<String, Float?>> = when (theme) {
        2 -> listOf("light" to null)
        3 -> listOf("wallpaper" to null, "std" to 0.34f, "high" to 0.5f)
        else -> listOf("std" to 0.34f, "high" to 0.5f)
    }

    private fun brightBackdrop(ambient: Float?) {
        val backdrop = activity.findViewById<ImageView>(R.id.mainBackgroundImage)
        if (ambient != null) {
            val white = IntArray(160 * 90) { Color.WHITE }
            backdrop.setImageBitmap(AmbientBackground.enlarge(white, 160, 90, ambient))
        } else {
            backdrop.setImageDrawable(null)
        }
    }

    private fun onScreen(view: View, decor: View): Boolean {
        if (!view.isShown || view.width == 0 || view.height == 0) return false
        val loc = IntArray(2).also(view::getLocationInWindow)
        val dLoc = IntArray(2).also(decor::getLocationInWindow)
        return loc[0] >= dLoc[0] && loc[1] >= dLoc[1] &&
            loc[0] + view.width <= dLoc[0] + decor.width &&
            loc[1] + view.height <= dLoc[1] + decor.height
    }

    private fun rectInWindow(view: View): RectF {
        val loc = IntArray(2).also(view::getLocationInWindow)
        return RectF(
            loc[0].toFloat(),
            loc[1].toFloat(),
            (loc[0] + view.width).toFloat(),
            (loc[1] + view.height).toFloat()
        )
    }

    private fun scaledRect(view: View): RectF {
        val r = rectInWindow(view)
        val cx = r.left + view.pivotX
        val cy = r.top + view.pivotY
        val hw = view.width * view.scaleX / 2f
        val hh = view.height * view.scaleY / 2f
        return RectF(cx - hw, cy - hh, cx + hw, cy + hh)
    }

    @Test
    fun liveAreasMeetStandardAcrossThemesAndBrightCovers() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "light" to 2, "classic" to 3)) {
            val page = openAreas(theme)
            val decor = activity.window.decorView
            val list = page.requireView().findViewById<RecyclerView>(R.id.recyclerView)
            if (list.childCount < 16) errors.add("$name area grid has ${list.childCount} cards")

            for ((levelName, ambient) in levelsFor(theme)) {
                val tag = "$name/$levelName"
                list.scrollToPosition(0)
                idle(200)
                brightBackdrop(ambient)
                layoutScreen()

                val firstCover = list.findViewHolderForAdapterPosition(0)
                    ?.itemView?.findViewById<View>(R.id.cover)
                val lastCover = list.findViewHolderForAdapterPosition(7)
                    ?.itemView?.findViewById<View>(R.id.cover)
                if (firstCover != null && lastCover != null) {
                    val left = rectInWindow(firstCover).left
                    val right = decor.width - rectInWindow(lastCover).right
                    if (left !in 80f..96f || right !in 80f..96f) {
                        errors.add("$tag cover margins left=$left right=$right not in 80..96")
                    }
                }

                val unfocused = mutableListOf<Pair<String, TextView>>()
                for (i in 0 until list.childCount) {
                    val label = list.getChildAt(i).findViewById<TextView>(R.id.textView)
                    checkBody("$tag area name $i", label, errors)
                    if (onScreen(label, decor)) unfocused.add("name$i" to label)
                }
                checkContrast("$tag area names unfocused", decor, unfocused, errors)

                for (pos in listOf(0, 7, 8, 15)) {
                    val row = list.findViewHolderForAdapterPosition(pos)?.itemView ?: continue
                    if (!row.requestFocus()) errors.add("$tag area card $pos did not take focus")
                    idle(500)
                    brightBackdrop(ambient)
                    layoutScreen()
                    val cover = row.findViewById<View>(R.id.cover)
                    val label = row.findViewById<TextView>(R.id.textView)
                    if (cover.scaleX <= 1.02f) {
                        errors.add("$tag area card $pos cover did not grow: ${cover.scaleX}")
                    }
                    clipProblem(decor, cover)?.let {
                        errors.add("$tag area card $pos cover clipped: $it")
                    }
                    if (scaledRect(cover).bottom > rectInWindow(label).top) {
                        errors.add("$tag area card $pos grown cover overlaps name")
                    }
                    checkContrast(
                        "$tag card $pos name focused",
                        decor,
                        listOf("name" to label),
                        errors
                    )
                    if (!onScreen(label, decor)) {
                        errors.add("$tag area card $pos name off screen on focus")
                    }
                }
            }

            val start = checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
            start.requestFocus()
            idle(200)
            val right = go(start, View.FOCUS_RIGHT, errors, "$name area0 RIGHT")
            if (right == null || !inside(list, right) || right === start) {
                errors.add("$name area0 RIGHT stuck -> ${desc(right)}")
            }
            start.requestFocus()
            idle(200)
            val down = go(start, View.FOCUS_DOWN, errors, "$name area0 DOWN")
            if (down == null || !inside(list, down) || down === start) {
                errors.add("$name area0 DOWN stuck -> ${desc(down)}")
            }
            if (down != null && inside(list, down)) {
                val up = go(down, View.FOCUS_UP, errors, "$name row1 UP")
                if (up !== start) errors.add("$name row1 UP did not return to area0 -> ${desc(up)}")
            }
            if (right != null && inside(list, right)) {
                val left = go(right, View.FOCUS_LEFT, errors, "$name area1 LEFT")
                if (left !==
                    start
                ) {
                    errors.add("$name area1 LEFT did not reach area0 -> ${desc(left)}")
                }
            }

            // DOWN across rows keeps the focused area's name on screen.
            start.requestFocus()
            idle(200)
            var cursor: View = start
            repeat(3) {
                val next = go(cursor, View.FOCUS_DOWN, errors, "$name grid DOWN")
                if (next != null && inside(list, next)) cursor = next
            }
            val focusedLabel = cursor.findViewById<TextView>(R.id.textView)
            if (focusedLabel == null || !onScreen(focusedLabel, decor)) {
                errors.add("$name focused area name off screen after DOWN x3: ${desc(cursor)}")
            }
            activity.back()
            idle()
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }
}
