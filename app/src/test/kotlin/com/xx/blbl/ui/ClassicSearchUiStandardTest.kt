package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils.calculateContrast
import androidx.core.graphics.drawable.toDrawable
import androidx.recyclerview.widget.RecyclerView
import com.google.android.flexbox.FlexboxLayout
import com.xx.blbl.R
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.HotWordWrapper
import com.xx.blbl.network.response.SearchSuggestWrapper
import com.xx.blbl.ui.search.ClassicSearchFragment
import com.xx.blbl.ui.view.AmbientBackground
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Classic search home and suggestions against STANDARD U1, U3, U6, U9 and clipping. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClassicSearchUiStandardTest : UiStandardTestBase() {
    private val answeredCalls = mutableSetOf<Pair<String, Int>>()

    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun <T> answerNew(method: String, value: T) {
        val calls = asked(method)
        for (index in calls.indices) {
            if (!answeredCalls.add(method to index)) continue
            @Suppress("UNCHECKED_CAST")
            (calls[index].last() as NetResultCallback<T>).onResponse(value)
        }
        idle()
    }

    private fun levelsFor(theme: Int) = when (theme) {
        2 -> listOf("light" to null)
        3 -> listOf("wallpaper" to null, "std" to 0.34f, "high" to 0.5f)
        else -> listOf("std" to 0.34f, "high" to 0.5f)
    }

    private fun openHome(theme: Int): ClassicSearchFragment {
        useTheme(theme)
        account.cache.write("recentSearch", arrayListOf("旧搜索词", "猫咪日常", "新机开箱"))
        val page = show(ClassicSearchFragment())
        val words = (1..16).map {
            """{"pos":$it,"keyword":"热词$it","show_name":"热门搜索词条$it","hot_id":"9$it"}"""
        }
        answerNew("getSearchHotWord", json<HotWordWrapper>("""{"list":$words}"""))
        val chips: FlexboxLayout = page.requireView().findViewById(R.id.view_flex_layout)
        waitFor("recent chips shown") { chips.childCount == 3 }
        idle(400)
        layoutScreen()
        return page
    }

    private fun brightBackdrop(ambient: Float?, cards: RecyclerView? = null) {
        val backdrop = activity.findViewById<ImageView>(R.id.mainBackgroundImage)
        if (ambient != null) {
            val white = IntArray(160 * 90) { Color.WHITE }
            backdrop.setImageBitmap(AmbientBackground.enlarge(white, 160, 90, ambient))
        } else {
            backdrop.setImageDrawable(null)
        }
        if (cards != null) {
            for (i in 0 until cards.childCount) {
                cards.getChildAt(i)?.findViewById<ImageView>(R.id.imageView)?.setImageDrawable(
                    Color.WHITE.toDrawable()
                )
            }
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

    /** Contrast of [field]'s hint against the background inside the hint area, focus kept. */
    private fun checkHintContrast(label: String, field: EditText, errors: MutableList<String>) {
        if (!field.text.isNullOrEmpty()) errors.add("$label expected empty field for hint")
        val fg = field.hintTextColors.getColorForState(field.drawableState, 0)
        val hintColors = field.hintTextColors
        field.setHintTextColor(Color.TRANSPARENT)
        val decor = activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { drawColor(Color.BLACK) }
        decor.draw(canvas)
        field.setHintTextColor(hintColors)

        val loc = IntArray(2).also(field::getLocationInWindow)
        val dLoc = IntArray(2).also(decor::getLocationInWindow)
        val startX = loc[0] - dLoc[0] + field.compoundPaddingLeft
        val endX = (startX + field.width / 3).coerceAtMost(bitmap.width)
        val startY = (loc[1] - dLoc[1] + field.height * 0.3f).toInt()
        val endY = (loc[1] - dLoc[1] + field.height * 0.7f).toInt()
        var min = 99.0
        for (x in startX until endX) {
            for (y in startY until endY) {
                val r = calculateContrast(fg, bitmap.getPixel(x, y))
                if (r < min) min = r
            }
        }
        bitmap.recycle()
        if (min < 4.5) {
            errors.add(
                "$label hint contrast %.2f < 4.5 (fg=#%08x)".format(min, fg)
            )
        }
    }

    private fun checkHomeAtLevel(
        tag: String,
        page: ClassicSearchFragment,
        ambient: Float?,
        errors: MutableList<String>
    ) {
        val root = page.requireView()
        val decor = activity.window.decorView
        val chips: FlexboxLayout = root.findViewById(R.id.view_flex_layout)
        val hotWords: RecyclerView = root.findViewById(R.id.recyclerViewHotSearch)
        val field: EditText = root.findViewById(R.id.edit_search)
        brightBackdrop(ambient)
        layoutScreen()

        for (id in listOf(R.id.title_recent, R.id.title_hot_word)) {
            checkBody("$tag section title $id", root.findViewById(id), errors)
        }
        val unfocused = mutableListOf<Pair<String, TextView>>(
            "recentTitle" to root.findViewById(R.id.title_recent),
            "hotTitle" to root.findViewById(R.id.title_hot_word)
        )
        for (i in 0 until chips.childCount) {
            val chip = chips.getChildAt(i) as TextView
            checkBody("$tag recent chip $i", chip, errors)
            if (onScreen(chip, decor)) unfocused.add("chip$i" to chip)
        }
        for (i in 0 until hotWords.childCount) {
            val text = hotWords.getChildAt(i).findViewById<TextView>(R.id.text_title)
            checkBody("$tag hot word $i", text, errors)
            if (onScreen(text, decor)) unfocused.add("hot$i" to text)
        }
        checkBody("$tag search field", field, errors)
        checkContrast("$tag home unfocused", decor, unfocused, errors)

        if (chips.childCount > 0) {
            val chip = chips.getChildAt(0)
            chip.requestFocus()
            idle(300)
            brightBackdrop(ambient)
            checkContrast("$tag chip focused", decor, listOf("chip" to (chip as TextView)), errors)
            focusIndicator("$tag chip", chip, decor, null, errors)
            clipProblem(decor, chip)?.let { errors.add("$tag chip clipped: $it") }
        }

        val hotRow = hotWords.findViewHolderForAdapterPosition(0)?.itemView
        if (hotRow == null) {
            errors.add("$tag hot word row 0 missing")
        } else {
            hotRow.requestFocus()
            idle(300)
            brightBackdrop(ambient)
            checkContrast(
                "$tag hot row focused",
                decor,
                listOf("hot" to hotRow.findViewById(R.id.text_title)),
                errors
            )
            focusIndicator("$tag hot row", hotRow, decor, null, errors)
            clipProblem(decor, hotRow)?.let { errors.add("$tag hot row clipped: $it") }
        }

        field.setText("")
        idle()
        field.requestFocus()
        idle(300)
        brightBackdrop(ambient)
        layoutScreen()
        if (!field.isFocused) errors.add("$tag search field did not take focus")
        checkHintContrast("$tag field focused", field, errors)

        hotRow?.requestFocus()
        idle(300)
        brightBackdrop(ambient)
        layoutScreen()
        checkHintContrast("$tag field unfocused", field, errors)
    }

    @Test
    fun classicSearchHomeAndSuggestionsMeetStandardAcrossThemes() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "light" to 2, "classic" to 3)) {
            val page = openHome(theme)
            val root = page.requireView()
            val decor = activity.window.decorView
            for ((levelName, ambient) in levelsFor(theme)) {
                checkHomeAtLevel("$name/$levelName", page, ambient, errors)
            }

            val field: EditText = root.findViewById(R.id.edit_search)
            field.setText("猫")
            answerNew(
                "getSearchSuggest",
                json<Base2Response<SearchSuggestWrapper>>(
                    """{"code":0,"result":{"tag":[
                        {"value":"猫咪","name":"猫咪"},
                        {"value":"猫罐头","name":"猫罐头"},
                        {"value":"猫猫视频","name":"猫猫视频"}
                    ]}}"""
                )
            )
            val suggest: RecyclerView = root.findViewById(R.id.recyclerViewSuggest)
            waitFor("suggestions visible") { suggest.isShown && suggest.childCount >= 3 }
            layoutScreen()
            val ambient: Float? = if (theme == 1) 0.5f else null
            brightBackdrop(ambient)
            checkContrast(
                "$name typed field unfocused",
                decor,
                listOf("text" to field),
                errors
            )
            val suggestTexts = mutableListOf<Pair<String, TextView>>()
            for (i in 0 until suggest.childCount) {
                val text = suggest.getChildAt(i).findViewById<TextView>(R.id.text_title)
                checkBody("$name suggestion $i", text, errors)
                if (onScreen(text, decor)) suggestTexts.add("s$i" to text)
            }
            checkContrast("$name suggestions unfocused", decor, suggestTexts, errors)
            // Row 1, so focusIndicator samples the list backdrop and not button_search above row 0.
            val sRow = suggest.findViewHolderForAdapterPosition(1)?.itemView
            if (sRow == null) {
                errors.add("$name suggestion row 1 missing")
            } else {
                sRow.requestFocus()
                idle(300)
                brightBackdrop(ambient)
                checkContrast(
                    "$name suggestion focused",
                    decor,
                    listOf("s" to sRow.findViewById(R.id.text_title)),
                    errors
                )
                focusIndicator("$name suggestion", sRow, decor, null, errors)
            }
            field.setText("")
            idle()

            val hotWords: RecyclerView = root.findViewById(R.id.recyclerViewHotSearch)
            val hot0 = checkNotNull(hotWords.findViewHolderForAdapterPosition(0)).itemView
            hot0.requestFocus()
            idle(200)
            val right = go(hot0, View.FOCUS_RIGHT, errors, "$name home hot0 RIGHT")
            if (right == null || !inside(hotWords, right) || right === hot0) {
                errors.add("$name home hot0 RIGHT stuck -> ${desc(right)}")
            }
            hot0.requestFocus()
            idle(200)
            val down = go(hot0, View.FOCUS_DOWN, errors, "$name home hot0 DOWN")
            if (down == null || !inside(hotWords, down) || down === hot0) {
                errors.add("$name home hot0 DOWN stuck -> ${desc(down)}")
            }
            hot0.requestFocus()
            idle(200)
            val up = go(hot0, View.FOCUS_UP, errors, "$name home hot0 UP")
            if (up == null || !inside(root, up) || up.id == R.id.view_park) {
                errors.add("$name home hot0 UP stranded at ${desc(up)}")
            }

            field.requestFocus()
            idle(200)
            field.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
            idle(300)
            layoutScreen()
            val afterDown = decor.findFocus()
            if (field.isFocused || afterDown == null || !inside(root, afterDown) ||
                afterDown.id == R.id.view_park
            ) {
                errors.add("$name field D-pad DOWN left focus at ${desc(afterDown)}")
            }

            hot0.requestFocus()
            idle(200)
            var cursor: View = hot0
            repeat(4) {
                val next = go(cursor, View.FOCUS_DOWN, errors, "$name hot DOWN")
                if (next != null && inside(hotWords, next)) cursor = next
            }
            val focusedText = cursor.findViewById<TextView>(R.id.text_title)
            if (focusedText != null && !onScreen(focusedText, decor)) {
                errors.add("$name focused hot word text off screen after DOWN: $cursor")
            }
            activity.back()
            idle()
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }
}
