package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.platform.ContinueWatching
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.home.HomeFragment
import com.xx.blbl.ui.home.PopularVideosFragment
import com.xx.blbl.ui.view.AmbientBackground
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Home (top bar, video grid and the continue-watching offer) against STANDARD U1, U3, U5, U6, U9. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeUiStandardTest : UiStandardTestBase() {
    @After
    fun resetHomeState() {
        app.getSharedPreferences("continue_watching", 0).edit().clear().commit()
        preferences.edit().remove("theme").remove("defaultStartPage").commit()
        Look.background = 0
        Look.focus = Look.SHADOW
    }

    private fun openHome(theme: Int, withResume: Boolean): PopularVideosFragment {
        val saved = app.getSharedPreferences("continue_watching", 0)
        saved.edit().clear().commit()
        if (withResume) {
            val watched = json<VideoModel>(
                """{"aid":9001,"cid":77,"bvid":"BV1GJ411x7h1","duration":600,""" +
                    """"title":"上次看到一半的视频标题","owner":{"name":"测试UP主"}}"""
            )
            ContinueWatching.save(watched, 65_000, 600_000)
        }
        account.cache.clear()
        preferences.edit().putInt("defaultStartPage", 1).commit()
        useTheme(theme)
        val home = activity.supportFragmentManager.fragments
            .filterIsInstance<HomeFragment>().firstOrNull()
        assertTrue("home tab is not open", home != null)
        val popular = checkNotNull(home).childFragmentManager.fragments
            .filterIsInstance<PopularVideosFragment>().firstOrNull()
        assertTrue("popular page is not in home", popular != null)
        val page = checkNotNull(popular)
        val videos = (1..16).joinToString(",") { id ->
            """{"aid":${100 + id},"cid":${200 + id},"bvid":"BV$id","duration":125,""" +
                """"title":"热门视频标题文字 $id","pubdate":1700000000,""" +
                """"owner":{"mid":"${1000 + id}","name":"测试UP主$id"},""" +
                """"stat":{"view":12345,"danmaku":678}}"""
        }
        idle()
        assertTrue("popular page did not ask for videos", asked("getHotVideos").isNotEmpty())
        answer(
            "getHotVideos",
            json<BaseResponse<ListDataModel<VideoModel>>>("""{"data":{"list":[$videos]}}""")
        )
        idle(500)
        layoutScreen()
        val offer = home.requireView().findViewById<View>(R.id.tv_resume)
        assertTrue("tv_resume visibility mismatch", offer.isShown == withResume)
        return page
    }

    private fun brightCoverAndAmbient(list: RecyclerView, ambient: Float?) {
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

    private fun resumeTexts(home: View): List<Pair<String, TextView>> {
        val offer = home.findViewById<ViewGroup>(R.id.tv_resume)
        return listOf(
            "resume mark" to (offer.getChildAt(0) as TextView),
            "resume label" to offer.findViewById(R.id.tv_resume_label),
            "resume title" to offer.findViewById(R.id.tv_resume_title)
        )
    }

    private fun topBarTexts(): List<Pair<String, TextView>> {
        val items = activity.tabBar.findViewById<ViewGroup>(R.id.bar_items)
        val tabs = items.children.filterIsInstance<TextView>().filter { it.isShown }.toList()
        val named = tabs.mapIndexed { i, text -> "top tab$i" to text }
        val clock = activity.tabBar.findViewById<TextView>(R.id.bar_clock)
        return named + listOf("clock" to clock)
    }

    private fun cardTexts(row: View, prefix: String) = listOf(
        "$prefix title" to row.findViewById<TextView>(R.id.textView),
        "$prefix owner" to row.findViewById<TextView>(R.id.textView_owner),
        "$prefix views" to row.findViewById<TextView>(R.id.text_play_count),
        "$prefix danmaku" to row.findViewById<TextView>(R.id.text_danmaku_count),
        "$prefix duration" to row.findViewById<TextView>(R.id.text_duration)
    )

    @Test
    fun homeTextContrastAndFocusMeetStandardAcrossThemes() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "light" to 2, "classics" to 3)) {
            val page = openHome(theme, withResume = true)
            val home = checkNotNull(page.parentFragment).requireView()
            val list = page.list()
            val decor = activity.window.decorView
            assertTrue("$name cards are shown", list.childCount >= 4)
            checkBody("$name card title", list.row(0).findViewById(R.id.textView), errors)

            val levels = if (theme == 1) {
                listOf("std" to 0.34f, "high" to 0.5f)
            } else {
                listOf("picture" to null)
            }
            for ((levelName, ambient) in levels) {
                val tag = "$name/$levelName"
                page.parkFocus()
                idle(100)
                layoutScreen()
                brightCoverAndAmbient(list, ambient)

                val sample = mutableListOf<Pair<String, TextView>>()
                for (i in 0 until minOf(4, list.childCount)) {
                    sample += cardTexts(list.getChildAt(i), "row$i")
                }
                sample += resumeTexts(home)
                sample += topBarTexts()
                checkContrast("$tag unfocused", decor, sample, errors)

                val row0 = list.row(0)
                assertTrue("$tag card0 takes focus", row0.requestFocus())
                idle(500)
                brightCoverAndAmbient(list, ambient)
                layoutScreen()
                val cover = row0.findViewById<View>(R.id.cover)
                if (cover.scaleX <= 1.02f) {
                    errors.add("$tag card0 focused cover did not grow: ${cover.scaleX}")
                }
                clipProblem(decor, cover)?.let { errors.add("$tag card0 clipped: $it") }
                val focusedAndNeighbour = cardTexts(row0, "focus") + cardTexts(
                    checkNotNull(list.getChildAt(1)),
                    "neighbour"
                ) + topBarTexts()
                checkContrast("$tag card focused", decor, focusedAndNeighbour, errors)

                val offer = home.findViewById<View>(R.id.tv_resume)
                assertTrue("$tag offer takes focus", offer.requestFocus())
                idle(400)
                brightCoverAndAmbient(list, ambient)
                layoutScreen()
                checkContrast("$tag offer focused", decor, resumeTexts(home), errors)
                focusIndicator("$tag offer", offer, decor, null, errors)
            }
            activity.back()
            idle(1000)
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    private fun pressDirection(
        from: View,
        key: Int,
        label: String,
        errors: MutableList<String>
    ): View? {
        val direction = when (key) {
            KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
            else -> View.FOCUS_RIGHT
        }
        val next = from.focusSearch(direction)
        val handled = activity.onKeyDown(key, KeyEvent(KeyEvent.ACTION_DOWN, key))
        if (!handled && next != null && next !== from) next.requestFocus()
        idle(200)
        layoutScreen()
        val actual = activity.window.decorView.findFocus()
        if (actual == null || actual.id == R.id.view_park) {
            errors.add("$label stranded focus at ${desc(actual)}")
        }
        return actual
    }

    @Test
    fun homeDpadAndBackNavigationMeetStandard() {
        for (withResume in listOf(true, false)) {
            val tag = "resume=$withResume"
            val errors = mutableListOf<String>()
            val page = openHome(1, withResume = withResume)
            val home = checkNotNull(page.parentFragment).requireView()
            val list = page.list()
            val offer = home.findViewById<View>(R.id.tv_resume)
            val bar = activity.tabBar

            val card0 = list.row(0)
            card0.requestFocus()
            idle(200)
            val right =
                pressDirection(card0, KeyEvent.KEYCODE_DPAD_RIGHT, "$tag card0 RIGHT", errors)
            if (right == null || !inside(list, right) || right === card0) {
                errors.add("$tag card0 RIGHT did not stay in grid on another card: ${desc(right)}")
            }
            card0.requestFocus()
            idle(200)
            val down = pressDirection(card0, KeyEvent.KEYCODE_DPAD_DOWN, "$tag card0 DOWN", errors)
            if (down == null || !inside(list, down) || down === card0) {
                errors.add("$tag card0 DOWN did not move to next row: ${desc(down)}")
            }
            card0.requestFocus()
            idle(200)
            val left = pressDirection(card0, KeyEvent.KEYCODE_DPAD_LEFT, "$tag card0 LEFT", errors)
            if (left != null && !inside(list, left)) {
                errors.add("$tag card0 LEFT left the grid horizontally: ${desc(left)}")
            }

            card0.requestFocus()
            idle(200)
            val up = pressDirection(card0, KeyEvent.KEYCODE_DPAD_UP, "$tag card0 UP", errors)
            if (withResume) {
                if (up !== offer) {
                    errors.add("$tag card0 UP did not reach offer: ${desc(up)}")
                } else {
                    val upBar = pressDirection(
                        offer,
                        KeyEvent.KEYCODE_DPAD_UP,
                        "$tag offer UP",
                        errors
                    )
                    if (upBar == null || !inside(bar, upBar)) {
                        errors.add("$tag offer UP did not reach tab bar: ${desc(upBar)}")
                    }
                }
                offer.requestFocus()
                idle(200)
                val downOffer = pressDirection(
                    offer,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    "$tag offer DOWN",
                    errors
                )
                if (downOffer == null || !inside(list, downOffer)) {
                    errors.add("$tag offer DOWN did not return to grid: ${desc(downOffer)}")
                }
            } else if (up == null || !inside(bar, up)) {
                errors.add("$tag card0 UP (no offer) did not reach tab bar: ${desc(up)}")
            }

            bar.focusSelected()
            idle(200)
            val fromBar = pressDirection(
                activity.window.decorView.findFocus() ?: bar,
                KeyEvent.KEYCODE_DPAD_DOWN,
                "$tag tab bar DOWN",
                errors
            )
            val okDown = if (withResume) {
                fromBar === offer || (fromBar != null && inside(list, fromBar))
            } else {
                fromBar != null && inside(list, fromBar)
            }
            if (!okDown) {
                errors.add("$tag tab bar DOWN did not return to content: ${desc(fromBar)}")
            }

            card0.requestFocus()
            idle(200)
            activity.back()
            idle(300)
            if (!bar.hasFocus()) {
                val focused = activity.window.decorView.findFocus()
                errors.add("$tag BACK from list did not go to tab bar: ${desc(focused)}")
            }
            assertTrue("$tag navigation errors:\n" + errors.joinToString("\n"), errors.isEmpty())
        }
    }

    private fun pillPixels(pill: View): Pair<Int, Int> {
        val background = pill.background
        background.state = pill.drawableState
        val oldBounds = Rect(background.bounds)
        val w = pill.width.coerceAtLeast(200)
        val h = pill.height.coerceAtLeast(68)
        background.setBounds(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.MAGENTA)
        background.draw(canvas)
        background.bounds = oldBounds
        val fill = bitmap.getPixel(w / 2, h / 2)
        val stroke = bitmap.getPixel(w / 2, 0)
        bitmap.recycle()
        return fill to stroke
    }

    private fun themeColor(attr: Int): Int {
        val values = activity.obtainStyledAttributes(intArrayOf(attr))
        return values.getColor(0, 0).also { values.recycle() }
    }

    @Test
    fun classicPillHasClassicTintAndKeepsContrastWhileOtherThemesStayUnchanged() {
        val errors = mutableListOf<String>()
        val themes = listOf(
            "dark" to 1,
            "light" to 2,
            "classics" to 3,
            "pink" to 4,
            "blue" to 5,
            "purple" to 6,
            "red" to 7,
            "black" to 8
        )
        for ((name, theme) in themes) {
            val page = openHome(theme, withResume = false)
            val decor = activity.window.decorView
            val pill = activity.tabBar.findViewById<View>(R.id.bar_items)
            layoutScreen()
            val (fill, stroke) = pillPixels(pill)
            val base = ContextCompat.getColor(activity, R.color.tv_base)
            val expectedFill =
                ColorUtils.compositeColors(themeColor(R.attr.subBackgroundColor), base)
            if (theme != 3) {
                if (fill != expectedFill || stroke == fill) {
                    errors.add(
                        "$name pill changed: fill=#%08X stroke=#%08X expected fill #%08X".format(
                            fill,
                            stroke,
                            expectedFill
                        )
                    )
                }
            } else {
                val hsv = FloatArray(3)
                Color.RGBToHSV(Color.red(fill), Color.green(fill), Color.blue(fill), hsv)
                val accent = themeColor(R.attr.colorAccent)
                val accentHsv = FloatArray(3)
                Color.RGBToHSV(
                    Color.red(accent),
                    Color.green(accent),
                    Color.blue(accent),
                    accentHsv
                )
                val hueDelta = abs(hsv[0] - accentHsv[0]).let { minOf(it, 360f - it) }
                if (hueDelta > 15f || hsv[1] < 0.35f || Color.alpha(fill) != 255) {
                    errors.add(
                        (
                            "classics pill fill #%08X has no Classic pink tint: hue=%.1f " +
                                "(accent %.1f, delta=%.1f) saturation=%.2f"
                            ).format(fill, hsv[0], accentHsv[0], hueDelta, hsv[1])
                    )
                }
                for (selected in listOf(1, 3)) {
                    activity.tabBar.select(selected)
                    page.parkFocus()
                    idle(200)
                    layoutScreen()
                    checkContrast("classics/$selected unfocused", decor, topBarTexts(), errors)
                    assertTrue("$name bar takes focus", activity.tabBar.focusSelected())
                    idle(200)
                    layoutScreen()
                    checkContrast("classics/$selected bar focused", decor, topBarTexts(), errors)
                }
                page.parkFocus()
                activity.findViewById<ImageView>(R.id.mainBackgroundImage)
                    .setBackgroundColor(Color.WHITE)
                idle(200)
                layoutScreen()
                checkContrast("classics/white wallpaper", decor, topBarTexts(), errors)
            }
            activity.back()
            idle(1000)
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }
}
