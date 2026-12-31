package com.xx.blbl.playback

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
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
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItem
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.ui.DanmakuDisplayer
import com.xx.blbl.R
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.SuperChatModel
import com.xx.blbl.network.response.SuperChatUser
import com.xx.blbl.network.response.SuperChatWrapper
import com.xx.blbl.ui.playback.SuperChatOverlay
import com.xx.blbl.ui.view.exoplayer.MyPlayerView
import com.xx.blbl.ui.view.exoplayer.PlayerUiLogic
import com.xx.blbl.ui.view.exoplayer.PremiumDanmakuRenderer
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
    fun staysAtBottomLeftWithoutAvoidingDebugOverlay() {
        enterLive()
        val long1 = "两条留言都要排到两行才能测出最高卡片的真实占位高度是多少"
        val long2 = "第二条留言也写满两行检查控制栏显示时的最小间距是否足够"
        answer("getSuperChatList", history(listOf(sc(950, text = long1), sc(951, text = long2))))
        idle()
        val root = page.requireView()
        val debug = root.findViewById<View>(R.id.view_debug)
        debug.isVisible = true
        layoutAt1080(root)
        val withDebug = rect(box())
        val lp = box().layoutParams as LayoutParams
        assertEquals(px(R.dimen.px80), lp.leftMargin)
        assertEquals(80, withDebug.left)
        assertEquals(Gravity.BOTTOM, lp.gravity and Gravity.BOTTOM)

        debug.isVisible = false
        layoutAt1080(root)
        assertEquals("cards never move for the debug overlay", withDebug, rect(box()))

        page.chat.close()
        page.chat.request()
        layoutAt1080(root)
        assertEquals("recreating overlay keeps XML position", withDebug, rect(box()))
    }

    @Test
    fun neverStealsFocusAndFollowsTvRulesWithoutBlockingBarsSubtitlesOrBottomDanmaku() {
        enterLive()
        val root = page.requireView()
        val playerInTree = root.findViewById<MyPlayerView>(R.id.playerView)
        playerInTree.requestFocus()
        val text1 = "第一条留言写得长一些用来占满两行验证最高卡片也不挡弹幕"
        val text2 = "第二条留言同样占满两行用来检查两张卡片与标题的距离"
        val items = listOf(sc(901, text = text1), sc(902, text = text2))
        answer("getSuperChatList", history(items))
        idle()
        assertEquals(2, box().childCount)
        assertNoFocusableInside(box())
        assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS, box().descendantFocusability)

        layoutAt1080(root)
        assertFalse(inside(box(), root.findFocus()))
        val keys = listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)
        val moreKeys = listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)
        for (key in keys + moreKeys) {
            root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            assertFalse("focus never enters cards", inside(box(), root.findFocus()))
        }

        val lp = box().layoutParams as LayoutParams
        assertEquals(px(R.dimen.px80), lp.leftMargin)
        assertEquals(Gravity.BOTTOM, lp.gravity and Gravity.BOTTOM)
        val card0 = box().getChildAt(0)
        val card1 = box().getChildAt(1)
        assertEquals(px(R.dimen.px16), cardMargins(card1).topMargin)
        val pads = card0.run { listOf(paddingTop, paddingBottom, paddingStart, paddingEnd) }
        pads.forEach { assertEquals("padding is a multiple of 8", 0, it % 8) }
        val bg = card0.background as GradientDrawable
        assertEquals(px(R.dimen.px24).toFloat(), bg.cornerRadius, 0.01f)

        for (id in listOf(R.id.super_chat_name, R.id.super_chat_price, R.id.super_chat_message)) {
            val text = card0.findViewById<TextView>(id)
            assertEquals(px(R.dimen.px30).toFloat(), text.textSize, 0.01f)
            assertTrue("U1 body size >= 29px", text.textSize >= 29f)
            for (picture in listOf(Color.WHITE, Color.BLACK)) {
                val bgColor = backgroundOver(card0, picture)
                val contrast = ColorUtils.calculateContrast(text.currentTextColor, bgColor)
                assertTrue("U9 contrast $contrast >= 4.5", contrast >= 4.5)
            }
        }

        val subtitle = root.findViewById<TextView>(R.id.text_subtitle)
        subtitle.text = "字幕：今夜的月色真美"
        subtitle.isVisible = true
        val viewTitle = root.findViewById<View>(R.id.view_title)
        for (controlsVisible in listOf(false, true)) {
            playerInTree.appController.visibility = if (controlsVisible) View.VISIBLE else View.GONE
            viewTitle.isVisible = true
            (viewTitle.parent as View).isVisible = true
            onControls.onVisibilityChanged(if (controlsVisible) View.VISIBLE else View.GONE)
            layoutAt1080(root)

            assertEquals(80, rect(box()).left)
            assertTrue("clear of top 1/8 and 1/4 danmaku: ${rect(box())}", rect(box()).top > 270)
            assertTrue("bottom danmaku strip (y>800) stays clear", rect(box()).bottom < 800)
            assertFalse("subtitles $controlsVisible", Rect.intersects(rect(box()), rect(subtitle)))
            if (controlsVisible) {
                for (card in listOf(card0, card1)) {
                    assertTrue("above title", rect(card).bottom <= rect(viewTitle).top)
                }
                val barIds = listOf(R.id.view_title, R.id.text_title, R.id.text_sub_title)
                val moreIds = listOf(R.id.exo_progress, R.id.exo_time, R.id.view_bottom_controller)
                for (id in barIds + moreIds + R.id.heat_bar) {
                    assertFalse(
                        "bar $id",
                        Rect.intersects(rect(box()), rect(root.findViewById(id)))
                    )
                }
            }
        }
    }

    @Test
    fun rendersBeforeAndAfterSample() {
        val dir = File(System.getProperty("superchat.sample.dir") ?: "build/superchat-samples")
        assertTrue(dir.mkdirs() || dir.isDirectory)
        val picture = Color.rgb(46, 64, 82)
        val eighth = PlayerUiLogic.danmakuArea(-1)
        val quarter = PlayerUiLogic.danmakuArea(1)
        val defaultPart = PlayerUiLogic.danmakuArea(3)

        val beforeRoot = sampleScreen(false, topLeft = true)
        addSampleCards(beforeRoot)
        val (beforeBmp, beforeItems) = drawScene(beforeRoot, eighth, picture)
        val beforeRect = rectInRoot(beforeRoot, beforeRoot.findViewById(R.id.super_chat))
        assertTrue(
            "before cards overlap real 1/8 danmaku rows",
            beforeItems.any { it.top < 135 && Rect.intersects(it, beforeRect) }
        )
        val panels = mutableListOf(
            "改前：左上角卡片（顶56）压1/8弹幕｜黄线=1/8(135)、橙线=1/4(270)" to beforeBmp
        )

        data class Case(val label: String, val area: Float, val controls: Boolean)
        val cases = listOf(
            Case("改后：左下卡片｜1/8屏弹幕满排，控制栏隐藏（完全无重叠）", eighth, false),
            Case("改后：左下卡片｜1/8屏弹幕满排，控制栏显示（完全无重叠）", eighth, true),
            Case("改后：左下卡片｜1/4屏弹幕满排，控制栏显示（完全无重叠）", quarter, true),
            Case("改后：左下卡片｜默认半屏弹幕，控制栏隐藏（不挡1/8与1/4）", defaultPart, false),
            Case("改后：左下卡片｜默认半屏弹幕，控制栏显示（不挡1/8与1/4）", defaultPart, true)
        )
        for ((index, c) in cases.withIndex()) {
            val root = sampleScreen(c.controls, topLeft = false)
            addSampleCards(root)
            val (bmp, items) = drawScene(root, c.area, picture)
            val cardRect = rectInRoot(root, root.findViewById(R.id.super_chat))
            assertEquals(80, cardRect.left)
            assertTrue("clear of 1/4 and 1/8 zones: $cardRect", cardRect.top > 270)
            assertTrue(
                "no overlap with any danmaku in top 1/4 or 1/8 zone",
                items.filter { it.top < 270 }.none { Rect.intersects(it, cardRect) }
            )
            if (c.area <= quarter) {
                assertTrue(
                    "no overlap with any drawn row",
                    items.none { Rect.intersects(it, cardRect) }
                )
            }
            if (c.controls) {
                val titleTop = rectInRoot(root, root.findViewById(R.id.view_title)).top
                assertTrue("above control title", cardRect.bottom <= titleTop)
            }
            panels += c.label to bmp
            if (index == 0) writePng(dir, "after.png", bmp)
            if (index == 4) writePng(dir, "after-default-controls-on.png", bmp)
        }
        writePng(dir, "before.png", beforeBmp)
        val combined = combine(panels)
        writePng(dir, "compare.png", combined)
        assertEquals(1920, combined.width)
        assertEquals(6 * (1080 + 80), combined.height)
        assertNotEquals(beforeBmp.getPixel(120, 120), panels[1].second.getPixel(120, 120))
        assertTrue(File(dir, "compare.png").length() > 100_000L)
    }

    private fun writePng(dir: File, name: String, bmp: Bitmap) {
        FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun addSampleCards(root: View) {
        SuperChatOverlay(root.findViewById(R.id.super_chat)) { true }.addHistory(
            listOf(
                sc(9001, price = 30, name = "小林（虚构）", text = "今晚的歌太好听了，辛苦了！"),
                sc(9002, price = 50, name = "阿澈（虚构）", text = "生日快乐！祝你天天开心，万事顺遂")
            )
        )
    }

    private fun nameFont() = ResourcesCompat.getFont(activity, R.font.tv_text)

    private fun sampleScreen(controlsVisible: Boolean, topLeft: Boolean): FrameLayout {
        val inflater = LayoutInflater.from(activity)
        val root = inflater.inflate(R.layout.fragment_video_player, null, false) as FrameLayout
        val playerView = root.findViewById<MyPlayerView>(R.id.playerView)
        playerView.getChildAt(0).isVisible = false
        playerView.appController.visibility = if (controlsVisible) View.VISIBLE else View.GONE
        root.findViewById<View>(R.id.view_debug).isVisible = false
        root.findViewById<View>(R.id.text_clock).isVisible = true
        val viewTitle = root.findViewById<View>(R.id.view_title)
        viewTitle.isVisible = true
        (viewTitle.parent as View).isVisible = true
        root.findViewById<TextView>(R.id.text_title).text = "虚构直播间 · 周末歌回"
        root.findViewById<TextView>(R.id.text_sub_title).text = "虚构主播  ·  直播中"
        val subtitle = root.findViewById<TextView>(R.id.text_subtitle)
        subtitle.text = "字幕：今夜的月色真美"
        subtitle.isVisible = true
        subtitle.translationY = if (controlsVisible) -px(R.dimen.px300).toFloat() else 0f
        (subtitle.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin =
            px(if (controlsVisible) R.dimen.px300 else R.dimen.px60)
        if (topLeft) {
            val box = root.findViewById<LinearLayout>(R.id.super_chat)
            (box.layoutParams as LayoutParams).apply {
                gravity = Gravity.TOP or Gravity.START
                topMargin = px(R.dimen.px56)
                bottomMargin = 0
            }
        }
        return root
    }

    private fun rectInRoot(root: View, view: View): Rect {
        val r = Rect(0, 0, view.width, view.height)
        (root as ViewGroup).offsetDescendantRectToMyCoords(view, r)
        return r
    }

    /** AkDanmaku rows from y=0 on a 1080p TV (density 1.5, default dmTextSize 40), full width. */
    private fun drawDanmakuRows(canvas: Canvas, screenPart: Float): List<Rect> {
        val displayer = object : DanmakuDisplayer {
            override var height = 1080
            override var width = 1920
            override val margin = 4
            override val allMarginTop = 0f
            override val density = 1.5f
            override val scaleDensity = 1.5f
            override val densityDpi = 240
        }
        val config = DanmakuConfig().apply {
            textSizeScale = PlayerUiLogic.danmakuTextScale(40)
            this.screenPart = screenPart
        }
        val renderer = PremiumDanmakuRenderer()
        val texts = listOf(
            "主播晚上好呀", "这首歌叫什么", "好听好听", "前排打卡", "来了来了",
            "今晚唱什么歌", "虚构弹幕测试", "666666", "哈哈哈哈", "直播间氛围真好"
        )
        val rects = mutableListOf<Rect>()
        val probeData = DanmakuItemData(1L, 0L, texts[0], 1, 25, Color.WHITE, 0, 0, 0, null, 0)
        val probe = DanmakuItem(probeData, null)
        val rowHeight = renderer.measure(probe, displayer, config).height
        for (row in 0 until (screenPart * 1080 / rowHeight).toInt() + 1) {
            val y = row * rowHeight
            if (y + rowHeight > screenPart * 1080) break
            var x = (row * 137) % 260
            var col = 0
            while (x < 1920) {
                val text = texts[(row * 3 + col) % texts.size]
                val id = (row * 100 + col).toLong() + 1L
                val data = DanmakuItemData(id, 0L, text, 1, 25, Color.WHITE, 0, 0, 0, null, 0)
                val item = DanmakuItem(data, null)
                val size = renderer.measure(item, displayer, config)
                canvas.save()
                canvas.translate(x.toFloat(), y.toFloat())
                renderer.draw(item, canvas, displayer, config)
                canvas.restore()
                rects.add(Rect(x, y, minOf(x + size.width, 1920), y + size.height))
                x += size.width + 48
                col++
            }
        }
        return rects
    }

    private fun drawScene(root: View, screenPart: Float, picture: Int): Pair<Bitmap, List<Rect>> {
        layoutAt1080(root)
        root.background = null
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(picture)
        val canvas = Canvas(bmp)
        val rects = drawDanmakuRows(canvas, screenPart)
        drawGuides(bmp, screenPart)
        root.draw(canvas)
        return bmp to rects
    }

    private fun drawGuides(bmp: Bitmap, screenPart: Float) {
        val canvas = Canvas(bmp)
        val line = Paint().apply { strokeWidth = 1.5f }

        fun rule(y: Float, color: Int) {
            line.color = color
            canvas.drawLine(0f, y, 1920f, y, line)
        }
        rule(135f, Color.argb(170, 255, 214, 64))
        rule(270f, Color.argb(170, 255, 140, 0))
        if (screenPart == PlayerUiLogic.danmakuArea(3)) {
            rule(540f, Color.argb(150, 80, 220, 120))
        }
    }

    private fun labelBand(text: String): Bitmap {
        val label = TextView(activity)
        label.text = text
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.px30))
        label.typeface = nameFont()
        label.setTextColor(Color.WHITE)
        label.setBackgroundColor(Color.rgb(24, 26, 32))
        label.gravity = Gravity.CENTER_VERTICAL
        label.setPadding(60, 0, 0, 0)
        label.maxLines = 1
        label.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(80, View.MeasureSpec.EXACTLY)
        )
        label.layout(0, 0, 1920, 80)
        val bmp = Bitmap.createBitmap(1920, 80, Bitmap.Config.ARGB_8888)
        label.draw(Canvas(bmp))
        return bmp
    }

    private fun combine(panels: List<Pair<String, Bitmap>>): Bitmap {
        val out = Bitmap.createBitmap(1920, panels.size * (1080 + 80), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        panels.forEachIndexed { index, (label, bmp) ->
            val top = (index * (1080 + 80)).toFloat()
            canvas.drawBitmap(labelBand(label), 0f, top, null)
            canvas.drawBitmap(bmp, 0f, top + 80, null)
        }
        return out
    }
}
