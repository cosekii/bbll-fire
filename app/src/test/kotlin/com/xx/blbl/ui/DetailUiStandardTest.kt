package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils.calculateContrast
import androidx.core.graphics.drawable.toDrawable
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.user.UserSpaceInfo
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import kotlin.math.round
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.annotation.GraphicsMode

private val HEADER_THEMES = listOf(
    "dark" to 1,
    "light" to 2,
    "classic" to 3,
    "pink" to 4,
    "blue" to 5,
    "purple" to 6,
    "red" to 7,
    "black" to 8
)

private const val MIN_CONTRAST = 4.5

/** Series detail and user space headers against STANDARD U3 and U9 (contrast >= 4.5). */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DetailUiStandardTest : ScreenTest() {
    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun useTheme(theme: Int) {
        controller.pause().stop().destroy()
        preferences.edit().putInt("theme", theme).commit()
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
    }

    private fun layoutScreen() {
        val decor = activity.window.decorView
        repeat(3) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1920, 1080)
            idle(100)
        }
    }

    private fun rounded(ratio: Double) = round(ratio * 100) / 100

    @Test
    fun focusedDescriptionCanBeReadInEveryTheme() {
        val tooPale = sortedMapOf<String, Double>()
        for ((name, theme) in HEADER_THEMES) {
            if (theme != 1) useTheme(theme)
            val page = show(
                SeriesDetailFragment().apply {
                    arguments = bundleOf("seasonId" to 7L)
                }
            )
            val episodes = (1..12).joinToString { id ->
                """{"id":$id,"aid":${id + 100},"cid":${id + 200},"bvid":"BV$id",
                    "title":"$id","cover":"//c/$id","long_title":"第${id}话"}"""
            }
            val body = """{"result":{"season_id":7,"season_title":"Season","title":"Title",
                "cover":"//cover","evaluate":"${"剧情简介文字".repeat(30)}",
                "episodes":[$episodes]}}"""
            answer("getVideoEpisodes", json<Base2Response<EpisodesDetailModel>>(body))
            idle()
            val header = page.list().let { list ->
                checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
            }
            val description = header.findViewById<TextView>(R.id.text_description)
            val play = header.findViewById<View>(R.id.button_continue_watch)
            play.requestFocus()
            idle()
            val above = play.focusSearch(View.FOCUS_UP)
            above?.requestFocus()
            idle()
            assertEquals("$name UP from play reaches description", description, above)
            assertTrue("$name description is focused", description.isFocused)
            val background = description.background.mutate()
            background.state = description.drawableState
            val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
            background.setBounds(0, 0, 100, 100)
            background.draw(Canvas(bitmap))
            val contrast = rounded(
                calculateContrast(description.currentTextColor, bitmap.getPixel(50, 50))
            )
            bitmap.recycle()
            if (contrast < MIN_CONTRAST) tooPale[name] = contrast
            activity.back()
            idle()
        }
        assertEquals(emptyMap<String, Double>(), tooPale)
    }

    @Test
    fun userHeaderTextCanBeReadOnBrightBanners() {
        val banners = mapOf(
            "white" to Color.WHITE,
            "pink" to Color.rgb(255, 221, 238),
            "yellow" to Color.rgb(255, 255, 0)
        )
        val tooPale = sortedMapOf<String, Double>()
        for ((name, theme) in HEADER_THEMES) {
            if (theme != 1) useTheme(theme)
            val page = show(
                UserSpaceFragment().apply {
                    arguments = bundleOf("mid" to "5", "name" to "Ann", "avatar" to "//a")
                }
            )
            val info = """{"data":{"name":"测试UP主",
                "sign":"这是一段UP主个人签名文字","top_photo":"//t"}}"""
            answer("getUserSpace", json<BaseResponse<UserSpaceInfo>>(info))
            idle()
            layoutScreen()
            val banner = page.requireView().findViewById<ImageView>(R.id.image_top)
            val texts = listOf(
                page.requireView().findViewById<TextView>(R.id.text_title),
                page.requireView().findViewById<TextView>(R.id.text_subtitle)
            )
            assertTrue("$name signature is visible", texts[1].visibility == View.VISIBLE)
            for ((bannerName, color) in banners) {
                banner.setImageDrawable(color.toDrawable())
                for (text in texts) {
                    val contrast = rounded(minContrastBehind(text))
                    if (contrast < MIN_CONTRAST) {
                        val label = activity.resources.getResourceEntryName(text.id)
                        tooPale["$name/$bannerName/$label"] = contrast
                    }
                }
            }
            activity.back()
            idle()
        }
        assertEquals(emptyMap<String, Double>(), tooPale)
    }

    /** Lowest contrast between the text colour and any background pixel under its lines. */
    private fun minContrastBehind(text: TextView): Double {
        val decor = activity.window.decorView
        val oldAlpha = text.alpha
        text.alpha = 0f
        val bitmap = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        decor.draw(canvas)
        text.alpha = oldAlpha

        val rect = Rect(0, 0, text.width, text.height)
        (decor as ViewGroup).offsetDescendantRectToMyCoords(text, rect)
        val layout = text.layout ?: return 99.0
        var min = 99.0
        for (line in 0 until layout.lineCount) {
            val left = (rect.left + text.paddingLeft + layout.getLineLeft(line)).toInt()
                .coerceIn(0, 1919)
            val right = (rect.left + text.paddingLeft + layout.getLineRight(line)).toInt()
                .coerceIn(left, 1920)
            val top = (rect.top + text.paddingTop + layout.getLineTop(line))
                .coerceIn(0, 1080)
            val bottom = (rect.top + text.paddingTop + layout.getLineBottom(line))
                .coerceIn(top, 1080)
            for (x in left until right) {
                for (y in top until bottom) {
                    val contrast = calculateContrast(text.currentTextColor, bitmap.getPixel(x, y))
                    if (contrast < min) min = contrast
                }
            }
        }
        bitmap.recycle()
        return min
    }
}
