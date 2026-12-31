package com.xx.blbl.playback

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.SuperChatModel
import com.xx.blbl.network.response.SuperChatUser
import com.xx.blbl.network.response.SuperChatWrapper
import com.xx.blbl.ui.playback.SuperChatOverlay
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.`when`
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Position, focus, typography, contrast and non-overlap rules of SuperChat cards. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1920dp-h1080dp-land-mdpi")
class SuperChatViewTest : PageTest() {
    private val resources get() = app.resources

    private fun sc(
        id: Long,
        price: Long = 30,
        name: String? = "虚构观众$id",
        text: String? = "虚构留言内容 $id",
        end: Long = 0
    ) = SuperChatModel().apply {
        this.id = id
        this.price = price
        user_info = name?.let { SuperChatUser().apply { uname = it } }
        message = text
        end_time = end
        time = 60
    }

    private fun history(items: List<SuperChatModel?>?) = BaseResponse<SuperChatWrapper>().apply {
        code = 0
        data = SuperChatWrapper().apply { list = items }
    }

    private fun box() = find<LinearLayout>(R.id.super_chat)

    private fun px(id: Int) = resources.getDimensionPixelSize(id)

    private fun cardTextIn(card: View, id: Int): String =
        card.findViewById<TextView>(id).text.toString()

    private fun cardMargins(card: View) = card.layoutParams as ViewGroup.MarginLayoutParams

    private fun rect(view: View): Rect {
        val pos = IntArray(2)
        view.getLocationInWindow(pos)
        return Rect(pos[0], pos[1], pos[0] + view.width, pos[1] + view.height)
    }

    private fun layoutAt1080(root: View) {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1920, 1080)
    }

    private fun backgroundOver(card: View, pictureColor: Int): Int {
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(pictureColor)
        val bg = checkNotNull(card.background) { "card needs its translucent rounded backing" }
        bg.setBounds(0, 0, 32, 32)
        bg.draw(Canvas(bmp))
        return bmp.getPixel(16, 16)
    }

    private fun assertNoFocusableInside(view: View) {
        assertFalse("view must not be focusable", view.isFocusable)
        assertFalse("view must not be clickable", view.isClickable)
        if (view is ViewGroup) {
            (0 until view.childCount).forEach {
                assertNoFocusableInside(view.getChildAt(it))
            }
        }
    }

    private fun inside(parent: View, child: View?): Boolean {
        var at = child
        while (at != null) {
            if (at == parent) return true
            at = at.parent as? View
        }
        return false
    }

    private fun enterLive() {
        startLive()
        `when`(settings.dmEnable).thenReturn(true)
    }

    @Test
    fun overlayReusesViewsClearsCallbacksAndHandlesNullFields() {
        val container = LinearLayout(activity)
        container.orientation = LinearLayout.VERTICAL
        var enabled = true
        val overlay = SuperChatOverlay(container) { enabled }
        overlay.refresh()
        assertFalse(container.isVisible)
        overlay.add(null)
        assertFalse(container.isVisible)

        val nowSec = System.currentTimeMillis() / 1000
        overlay.add(sc(1, name = null, text = null, end = nowSec + 60))
        overlay.addHistory(listOf(sc(2, name = "二号", text = "第二条", end = nowSec + 60)))
        assertTrue(container.isVisible)
        assertEquals(2, container.childCount)
        val first = container.getChildAt(0)
        assertEquals("", cardTextIn(first, R.id.super_chat_name))
        assertEquals("", cardTextIn(first, R.id.super_chat_message))

        overlay.refresh()
        assertSame(first, container.getChildAt(0))
        overlay.remove(listOf(1L))
        assertEquals(1, container.childCount)
        assertSame(first, container.getChildAt(0))
        assertEquals("二号", cardTextIn(first, R.id.super_chat_name))

        enabled = false
        overlay.refresh()
        assertFalse(container.isVisible)
        overlay.addHistory(null)
        overlay.clear()
        idle(10_000)
        assertFalse(container.isVisible)
        assertEquals(0, container.childCount)
    }

    @Test
    fun movesBelowDebugOverlayOnlyWhenDebugIsShown() {
        enterLive()
        val nowSec = System.currentTimeMillis() / 1000
        page.chat.close()
        page.views?.debug?.isVisible = true
        page.chat.request()
        assertTrue(px(R.dimen.px56) < cardMargins(box()).topMargin)
        answer("getSuperChatList", history(listOf(sc(950, end = nowSec + 60))))
        idle()
        val root = page.requireView()
        layoutAt1080(root)
        val debug = root.findViewById<View>(R.id.view_debug)
        assertTrue(debug.isVisible)
        assertTrue("cards sit below debug box", rect(box()).top >= rect(debug).bottom)
        assertFalse(Rect.intersects(rect(box()), rect(debug)))

        page.chat.close()
        page.views?.debug?.isVisible = false
        page.chat.request()
        assertEquals(px(R.dimen.px56), cardMargins(box()).topMargin)
    }

    @Test
    fun neverStealsFocusAndFollowsTvRulesWithoutBlockingBarsSubtitlesOrBottomDanmaku() {
        enterLive()
        val root = page.requireView()
        val playerInTree = root.findViewById<MyPlayerView>(R.id.playerView)
        playerInTree.requestFocus()
        val nowSec = System.currentTimeMillis() / 1000
        answer(
            "getSuperChatList",
            history(
                listOf(
                    sc(901, name = "观众甲", end = nowSec + 60),
                    sc(902, name = "观众乙", end = nowSec + 60)
                )
            )
        )
        idle()
        assertEquals(2, box().childCount)
        assertNoFocusableInside(box())
        assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS, box().descendantFocusability)

        layoutAt1080(root)
        assertFalse(inside(box(), root.findFocus()))
        for (key in listOf(
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT
        )) {
            root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            assertFalse("focus never enters cards", inside(box(), root.findFocus()))
        }

        val lp = cardMargins(box())
        assertTrue("left margin ${lp.marginStart} in 80..96", lp.marginStart in 80..96)
        assertTrue("top margin ${lp.topMargin} in 48..60", lp.topMargin in 48..60)
        val card0 = box().getChildAt(0)
        val card1 = box().getChildAt(1)
        assertEquals(px(R.dimen.px16), cardMargins(card1).topMargin)
        for (side in listOf(
            card0.paddingTop,
            card0.paddingBottom,
            card0.paddingStart,
            card0.paddingEnd
        )) {
            assertEquals("padding is a multiple of 8", 0, side % 8)
        }
        val bg = card0.background as GradientDrawable
        assertEquals(px(R.dimen.px24).toFloat(), bg.cornerRadius, 0.01f)

        for (id in listOf(R.id.super_chat_name, R.id.super_chat_price, R.id.super_chat_message)) {
            val text = card0.findViewById<TextView>(id)
            assertEquals(px(R.dimen.px30).toFloat(), text.textSize, 0.01f)
            assertTrue("U1 body size >= 29px", text.textSize >= 29f)
            for (picture in listOf(Color.WHITE, Color.BLACK)) {
                val contrast =
                    ColorUtils.calculateContrast(
                        text.currentTextColor,
                        backgroundOver(card0, picture)
                    )
                assertTrue("U9 contrast $contrast >= 4.5", contrast >= 4.5)
            }
        }

        val subtitle = root.findViewById<TextView>(R.id.text_subtitle)
        subtitle.text = "虚构歌词字幕"
        subtitle.isVisible = true
        playerInTree.appController.visibility = View.VISIBLE
        val bottomBar = playerInTree.appController.findViewById<View>(R.id.exo_bottom_bar)
        bottomBar.isVisible = true

        onControls.onVisibilityChanged(View.GONE)
        layoutAt1080(root)
        assertFalse(
            "not over hidden-controls subtitles",
            Rect.intersects(rect(box()), rect(subtitle))
        )
        assertTrue("bottom danmaku strip (y>800) stays clear", rect(box()).bottom < 800)

        onControls.onVisibilityChanged(View.VISIBLE)
        bottomBar.visibility = View.VISIBLE
        layoutAt1080(root)
        assertTrue("above bottom control bar", rect(box()).bottom <= rect(bottomBar).top)
        assertFalse(
            "not over subtitles above control bar",
            Rect.intersects(rect(box()), rect(subtitle))
        )
    }

    @Test
    fun rendersBeforeAndAfterSample() {
        val dir = File(System.getProperty("superchat.sample.dir") ?: "build/superchat-samples")
        assertTrue(dir.mkdirs() || dir.isDirectory)
        val picture = Color.rgb(46, 64, 82)

        val before = sampleScreen(picture)
        val goldLines = listOf("¥30 小林：今晚的歌太好听了", "¥50 阿澈：生日快乐！", "¥30 路人甲：主播加油")
        for ((index, text) in goldLines.withIndex()) {
            val line = TextView(activity)
            line.text = text
            line.setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.px35))
            line.setTextColor(Color.rgb(255, 216, 77))
            line.setShadowLayer(4f, 2f, 2f, Color.BLACK)
            line.typeface = nameFont()
            line.isFocusable = false
            before.addView(
                line,
                LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    leftMargin = 120 + index * 150
                    topMargin = 110 + index * 92
                }
            )
        }
        val beforeBmp = drawAt1080(before)

        val after = sampleScreen(picture)
        val container = after.findViewById<LinearLayout>(R.id.super_chat)
        val overlay = SuperChatOverlay(container) { true }
        val nowSec = System.currentTimeMillis() / 1000
        overlay.addHistory(
            listOf(
                sc(9001, price = 30, name = "小林（虚构）", text = "今晚的歌太好听了，辛苦了！", end = nowSec + 60),
                sc(9002, price = 50, name = "阿澈（虚构）", text = "生日快乐！祝你天天开心，万事顺遂", end = nowSec + 60),
                sc(9003, price = 100, name = "排队的第三条", text = "这条在队列里，暂不显示", end = nowSec + 60)
            )
        )
        assertTrue(container.isVisible)
        assertEquals(2, container.childCount)
        val afterBmp = drawAt1080(after)
        assertNotEquals(beforeBmp.getPixel(150, 140), afterBmp.getPixel(150, 140))

        FileOutputStream(File(dir, "before.png")).use {
            beforeBmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        FileOutputStream(File(dir, "after.png")).use {
            afterBmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val combined = combine(beforeBmp, afterBmp)
        FileOutputStream(File(dir, "compare.png")).use {
            combined.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        assertEquals(1920, combined.width)
        assertTrue(File(dir, "compare.png").length() > 50_000L)
        overlay.clear()
    }

    private fun nameFont() = ResourcesCompat.getFont(activity, R.font.tv_text)

    private fun sampleScreen(picture: Int): FrameLayout {
        val root = LayoutInflater.from(activity).inflate(
            R.layout.fragment_video_player,
            null,
            false
        ) as FrameLayout
        root.setBackgroundColor(picture)
        val playerView = root.findViewById<MyPlayerView>(R.id.playerView)
        // Hide the empty video surface so the solid picture colour shows; keep player chrome.
        playerView.getChildAt(0).isVisible = false
        playerView.appController.visibility = View.VISIBLE
        playerView.appController.findViewById<View>(R.id.exo_bottom_bar).isVisible = true
        root.findViewById<View>(R.id.view_debug).isVisible = false
        root.findViewById<View>(R.id.text_clock).isVisible = true
        root.findViewById<TextView>(R.id.text_title).text = "虚构直播间 · 周末歌回"
        root.findViewById<TextView>(R.id.text_sub_title).text = "虚构主播  ·  直播中"
        val subtitle = root.findViewById<TextView>(R.id.text_subtitle)
        subtitle.text = "字幕：今夜的月色真美"
        subtitle.isVisible = true
        subtitle.translationY = -px(R.dimen.px300).toFloat()
        (subtitle.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin = px(R.dimen.px300)
        for ((index, text) in listOf("普通弹幕：主播晚上好", "普通弹幕：这首歌叫什么").withIndex()) {
            val danmaku = TextView(activity)
            danmaku.text = text
            danmaku.setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.px30))
            danmaku.setTextColor(Color.WHITE)
            danmaku.setShadowLayer(3f, 1f, 1f, Color.BLACK)
            danmaku.typeface = nameFont()
            root.addView(
                danmaku,
                LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    leftMargin = 360 + index * 380
                    topMargin = 560 + index * 76
                }
            )
        }
        return root
    }

    private fun drawAt1080(root: View): Bitmap {
        layoutAt1080(root)
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        return bmp
    }

    private fun labelBand(text: String): Bitmap {
        val label = TextView(activity)
        label.text = text
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.px30))
        label.typeface = nameFont()
        label.setTextColor(Color.WHITE)
        label.setBackgroundColor(Color.rgb(24, 26, 32))
        label.gravity = android.view.Gravity.CENTER_VERTICAL
        label.setPadding(80, 0, 0, 0)
        label.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(80, View.MeasureSpec.EXACTLY)
        )
        label.layout(0, 0, 1920, 80)
        val bmp = Bitmap.createBitmap(1920, 80, Bitmap.Config.ARGB_8888)
        label.draw(Canvas(bmp))
        return bmp
    }

    private fun combine(before: Bitmap, after: Bitmap): Bitmap {
        val topLabel = labelBand("改前：金色滚动弹幕（进房无历史，消息一闪而过）")
        val bottomLabel = labelBand("改后：左上角卡片（名字、金额、内容；最多两张，其余排队；进房拉历史）")
        val out = Bitmap.createBitmap(1920, 80 + 1080 + 80 + 1080, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(topLabel, 0f, 0f, null)
        canvas.drawBitmap(before, 0f, 80f, null)
        canvas.drawBitmap(bottomLabel, 0f, 1160f, null)
        canvas.drawBitmap(after, 0f, 1240f, null)
        return out
    }
}
