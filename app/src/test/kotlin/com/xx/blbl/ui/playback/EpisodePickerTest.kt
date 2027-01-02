package com.xx.blbl.ui.playback

import android.app.Dialog
import android.text.TextUtils.TruncateAt
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.children
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.xx.blbl.R
import com.xx.blbl.model.series.UgcEpisodeModel
import com.xx.blbl.model.series.UgcSeriesModel
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.playback.MediaKind
import com.xx.blbl.playback.PageTest
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Centering, whole rows, scrollbar and the fixed number column of the episode picker. */
class EpisodePickerTest : PageTest() {
    private var playingPosition = -1
    private val dialog: Dialog get() = checkNotNull(ShadowDialog.getLatestDialog())

    private fun rows(): RecyclerView = dialog.findViewById(R.id.recyclerView)

    private fun layoutDialog(target: Dialog) {
        val root = checkNotNull(target.window).decorView
        val w = View.MeasureSpec.makeMeasureSpec(Look.px(1920), View.MeasureSpec.EXACTLY)
        val h = View.MeasureSpec.makeMeasureSpec(Look.px(1080), View.MeasureSpec.EXACTLY)
        repeat(3) {
            root.measure(w, h)
            root.layout(0, 0, Look.px(1920), Look.px(1080))
            idle(50)
        }
        root.measure(w, h)
        root.layout(0, 0, Look.px(1920), Look.px(1080))
    }

    private fun visibleRows(list: RecyclerView): List<View> = list.children
        .filter { list.getChildAdapterPosition(it) != RecyclerView.NO_POSITION }
        .filter { it.top < list.height && it.bottom > 0 }
        .sortedBy { list.getChildAdapterPosition(it) }
        .toList()

    private fun assertAlignedTitlesAndIcons(list: RecyclerView) {
        val visible = visibleRows(list)
        assertTrue("some rows are shown", visible.isNotEmpty())
        for (row in list.children) {
            val playing = list.getChildAdapterPosition(row) == playingPosition
            val icon = row.findViewById<View>(R.id.icon_playing).visibility
            assertEquals(if (playing) View.VISIBLE else View.INVISIBLE, icon)
        }
        assertEquals(
            1,
            visible.map { it.findViewById<TextView>(R.id.text_title).left }.distinct().size
        )
        for (holder in list.children) {
            val number = holder.findViewById<TextView>(R.id.text_number)
            val spare = number.width - number.paddingStart -
                number.paint.measureText("${list.adapter?.itemCount}、")
            assertTrue("no empty column before the title: $spare", spare <= Look.px(24))
            assertTrue(number.paint.measureText(number.text.toString()) <= number.width)
        }
        val focus = list.focusedChild
        if (focus != null) {
            assertTrue(
                "focused row fully shown: ${focus.top}..${focus.bottom} of ${list.height}",
                focus.top >= 0 && focus.bottom <= list.height
            )
        }
    }

    private fun openUntitledParts() {
        start()
        state.video?.title = ""
        state.collection = null
        playingPosition = 0
        state.video?.cid = 101L
        state.parts = json("""[{"cid":101,"part":"one"},{"cid":102,"part":"two"}]""")
        buttons.onButtonClick(0)
        layoutDialog(dialog)
    }

    @Test
    fun untitledPickerHidesTopTitleAndLeavesNoBlankStrip() {
        openUntitledParts()
        val title = dialog.findViewById<TextView>(R.id.top_title)
        val list = dialog.findViewById<RecyclerView>(R.id.recyclerView)
        assertEquals(View.GONE, title.visibility)
        assertTrue("list top ${list.top} leaves no 99px blank bar", list.top <= Look.px(48))
        dialog.dismiss()
    }

    @Test
    fun lateTitleRefreshesOpenPickerUntilItIsDismissed() {
        openUntitledParts()
        val title = dialog.findViewById<TextView>(R.id.top_title)
        assertEquals(View.GONE, title.visibility)
        state.video?.title = "Late video title"
        page.updateEpisodeHeader()
        idle()
        assertEquals(View.VISIBLE, title.visibility)
        assertEquals("Late video title", title.text.toString())
        state.collection = json<UgcSeriesModel>("""{"title":"  "}""")
        page.updateEpisodeHeader()
        assertEquals(
            "blank collection title falls back to video",
            "Late video title",
            title.text.toString()
        )
        dialog.dismiss()
        idle()
    }

    private fun openParts(count: Int, playing: Int) {
        start()
        playingPosition = playing
        state.video?.cid = 100L + playing
        state.parts = json(
            (0 until count).joinToString(",", "[", "]") {
                """{"cid":${100 + it},"part":"part $it"}"""
            }
        )
        buttons.onButtonClick(0)
        layoutDialog(dialog)
    }

    @Test
    fun centersPlayingPartInTwoColumnsWithWholeRowsAroundIt() {
        openParts(30, 14)
        val list = rows()
        assertEquals(2, (list.layoutManager as GridLayoutManager).spanCount)
        assertEquals(Look.px(488), list.height)
        assertEquals(Look.px(18), list.paddingBottom)
        assertEquals(Look.px(470), list.height - list.paddingBottom)
        assertTrue(list.isVerticalScrollBarEnabled)
        assertFalse(list.isScrollbarFadingEnabled)
        assertEquals(0x02000000, list.scrollBarStyle) // scrollbarStyle=outsideOverlay
        val focused = checkNotNull(list.focusedChild)
        assertEquals(14, list.getChildAdapterPosition(focused))
        assertAlignedTitlesAndIcons(list)
        assertEquals(
            View.VISIBLE,
            list.findViewHolderForAdapterPosition(14)?.itemView
                ?.findViewById<View>(R.id.icon_playing)?.visibility
        )
        val playing = checkNotNull(list.findViewHolderForAdapterPosition(14)).itemView
        assertTrue(
            "playing row fully shown: ${playing.top}..${playing.bottom}",
            playing.top >= 0 && playing.bottom <= list.height
        )
        val visible = visibleRows(list)
        assertTrue("a row above is fully shown", visible.count { it.bottom <= playing.top } >= 2)
        assertTrue("a row below is fully shown", visible.count { it.top >= playing.bottom } >= 2)
    }

    @Test
    fun opensTheFirstPartAtTheTopWithWholeRows() {
        openParts(30, 0)
        val list = rows()
        assertAlignedTitlesAndIcons(list)
        assertEquals(0, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))
        val first = checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
        assertEquals(0, first.top)
    }

    @Test
    fun opensTheLastPartAtTheBottomWithWholeRows() {
        openParts(30, 29)
        val list = rows()
        assertAlignedTitlesAndIcons(list)
        assertEquals(29, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))
        val last = checkNotNull(list.findViewHolderForAdapterPosition(29)).itemView
        assertTrue(
            "last row is near the bottom: ${last.top}..${last.bottom} of ${list.height}",
            last.top >= 0 && abs(list.height - last.bottom) < Look.px(94)
        )
    }

    @Test
    fun twoColumnCardsLeaveAnEightPixelGapBetweenColumns() {
        openParts(30, 1)
        val list = rows()
        assertEquals(2, (list.layoutManager as GridLayoutManager).spanCount)
        layoutDialog(dialog)
        val left = checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView
        val right = checkNotNull(list.findViewHolderForAdapterPosition(1)).itemView
        assertEquals(left.top, right.top)
        assertEquals(Look.px(8), right.left - left.right)
    }

    @Test
    fun measureWithTemporaryHeightsKeepsRowPositions() {
        openParts(30, 15)
        val list = rows()
        val w = View.MeasureSpec.makeMeasureSpec(list.width, View.MeasureSpec.EXACTLY)
        list.scrollBy(0, 37)
        val before = list.children
            .map { list.getChildAdapterPosition(it) to it.top }
            .sortedBy { it.first }
            .toList()
        // ConstraintLayout measures wrap_content with temporary heights mid-scroll.
        for (height in listOf(Look.px(1080), Look.px(587), list.height)) {
            val mode =
                if (height == list.height) View.MeasureSpec.EXACTLY else View.MeasureSpec.AT_MOST
            list.measure(w, View.MeasureSpec.makeMeasureSpec(height, mode))
        }
        val after = list.children
            .map { list.getChildAdapterPosition(it) to it.top }
            .sortedBy { it.first }
            .toList()
        assertEquals(before, after)
    }

    private fun assertWholeRowsInStep(list: RecyclerView, step: Int) {
        val span = (list.layoutManager as GridLayoutManager).spanCount
        val bottom = list.height - list.paddingBottom
        for (row in list.children) {
            val pos = list.getChildAdapterPosition(row)
            val below = list.findViewHolderForAdapterPosition(pos + span)?.itemView
            if (below != null) {
                assertEquals("row pitch for $pos -> ${pos + span}", step, below.top - row.top)
            }
        }
        val focus = checkNotNull(list.focusedChild)
        assertTrue(
            "focused row ${list.getChildAdapterPosition(focus)} fully in 0..$bottom: " +
                "${focus.top}..${focus.bottom}",
            focus.top >= 0 && focus.bottom <= bottom
        )
    }

    @Test
    @Config(qualifiers = "w1920dp-h1080dp")
    fun directionStepsKeepWholeRowsInView() {
        openParts(30, 15)
        dialog.window?.setLayout(Look.px(1920), Look.px(1080))
        idle(200)
        layoutDialog(dialog)
        val list = rows()
        val step = list.children.first().height
        val moves = List(20) { View.FOCUS_DOWN } +
            List(20) { View.FOCUS_UP } +
            List(10) { View.FOCUS_DOWN }
        val w = View.MeasureSpec.makeMeasureSpec(list.width, View.MeasureSpec.EXACTLY)
        for (direction in moves) {
            // Same catch-up the dialog's OnKeyListener runs before a direction key moves focus.
            RecyclerFocus.catchUp(dialog.currentFocus)
            val from = checkNotNull(list.focusedChild)
            val to = from.focusSearch(direction)
            if (to != null && to !== from) to.requestFocus()
            idle(16)
            // ConstraintLayout measures wrap_content with temporary heights mid-scroll.
            list.measure(
                w,
                View.MeasureSpec.makeMeasureSpec(Look.px(1080), View.MeasureSpec.AT_MOST)
            )
            list.measure(
                w,
                View.MeasureSpec.makeMeasureSpec(Look.px(587), View.MeasureSpec.AT_MOST)
            )
            list.measure(
                w,
                View.MeasureSpec.makeMeasureSpec(Look.px(488), View.MeasureSpec.EXACTLY)
            )
            idle(600)
            assertEquals(Look.px(488), list.height)
            assertWholeRowsInStep(list, step)
        }
    }

    @Test
    fun wrapsAShortListWithoutCuttingItsRows() {
        openParts(3, 1)
        val list = rows()
        assertEquals(1, (list.layoutManager as GridLayoutManager).spanCount)
        assertTrue("short list wraps its content: ${list.height}", list.height < Look.px(488))
        assertAlignedTitlesAndIcons(list)
        assertEquals(3, visibleRows(list).size)
    }

    @Test
    fun keepsSeriesNumberFixedOutsideTheMarqueeTitle() {
        start()
        playingPosition = 3
        state.kind = MediaKind.SERIES
        state.seriesEpisodes = json(
            (0 until 6).joinToString(",", "[", "]") {
                val cid = if (it == 3) 11 else 200 + it
                """{"cid":$cid,"title":"${it + 1}","badge":"",
                "long_title":"很长的副标题用来测试跑马灯滚动时集号还在不在${it + 1}",
                "show_title":"第${it + 1}话 很长的副标题${it + 1}"}"""
            }
        )
        buttons.onMenuDown()
        layoutDialog(dialog)
        val list = rows()
        val numbers = (0 until 6).map {
            checkNotNull(list.findViewHolderForAdapterPosition(it)).itemView
                .findViewById<TextView>(R.id.text_number).text.toString()
        }
        assertEquals(listOf("1、", "2、", "3、", "4、", "5、", "6、"), numbers)
        assertAlignedTitlesAndIcons(list)

        val holder = checkNotNull(list.findViewHolderForAdapterPosition(3))
        val number = holder.itemView.findViewById<TextView>(R.id.text_number)
        val title = holder.itemView.findViewById<TextView>(R.id.text_title)
        holder.itemView.requestFocus()
        idle(100)
        assertTrue(title.isSelected)
        assertEquals(TruncateAt.MARQUEE, title.ellipsize)
        val left = number.left
        idle(5000)
        layoutDialog(dialog)
        assertEquals("4、", number.text.toString())
        assertEquals(left, number.left)
    }

    @Test
    fun fallsBackToFullTitleForExtrasWithoutANumberOrLongTitle() {
        start()
        playingPosition = 0
        state.kind = MediaKind.SERIES
        state.seriesEpisodes = json(
            """[{"cid":11,"title":"18","long_title":"燕家堡之战2重制版",
            "show_title":"第18话 燕家堡之战2重制版","badge":"限免"},
            {"cid":12,"title":"clip","long_title":"rest","show_title":"clip rest"},
            {"cid":13,"title":"2","long_title":"","show_title":"2","badge":"会员","id":5},
            {"cid":14,"title":null,"long_title":null,"show_title":"正片","badge":"会员"}]"""
        )
        buttons.onMenuDown()
        layoutDialog(dialog)
        val list = rows()
        assertAlignedTitlesAndIcons(list)
        assertEquals(
            View.VISIBLE,
            list.findViewHolderForAdapterPosition(0)?.itemView
                ?.findViewById<View>(R.id.icon_playing)?.visibility
        )

        fun texts(id: Int) = (0 until 4).map {
            checkNotNull(list.findViewHolderForAdapterPosition(it)).itemView
                .findViewById<TextView>(id).text.toString()
        }
        assertEquals(listOf("18、", "", "", ""), texts(R.id.text_number))
        assertEquals(
            listOf("(限免)燕家堡之战2重制版", "clip rest", "(会员)2", "(会员)正片"),
            texts(R.id.text_title)
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun groupLabelsMeetTheU1BodyTextSize() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        start()
        val entries: List<UgcEpisodeModel> = json(
            (0 until 8).joinToString(",", "[", "]") {
                """{"aid":${100 + it},"cid":${200 + it},"title":"第${it + 1}集 标题"}"""
            }
        )
        val picker = EpisodePicker(
            page,
            linkedMapOf("正片（国语配音版）" to entries, "番外花絮与制作特辑" to entries)
        )
        page.pauseFor(picker)
        picker.fill()
        layoutDialog(picker)
        val column = checkNotNull(picker.findViewById<ViewGroup>(R.id.episode_groups))
        assertTrue(column.isShown)
        assertTrue(column.childCount >= 2)
        for (i in 0 until column.childCount) {
            val label = column.getChildAt(i) as TextView
            assertTrue("U1 group $i body ${label.textSize}px < 29px", label.textSize >= 29f)
        }
        picker.dismiss()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun twoColumnLongTitlesWrapTwoLinesAtRestWithoutMovingOrClippingRows() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        start()
        playingPosition = 0
        state.video?.cid = 100L
        val longTitle = "高官大有人在「规矩还是狗」会议中的心路历程".repeat(3)
        state.parts = json(
            (0 until 12).joinToString(",", "[", "]") {
                """{"cid":${100 + it},"part":"【人民的名义】 第${it + 1}集 $longTitle"}"""
            }
        )
        buttons.onButtonClick(0)
        layoutDialog(dialog)
        val list = rows()
        assertEquals(2, (list.layoutManager as GridLayoutManager).spanCount)
        assertTrue(checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView.requestFocus())
        idle(100)
        layoutDialog(dialog)

        fun checkRows() {
            val visible = visibleRows(list)
            assertTrue(visible.isNotEmpty())
            val focus = checkNotNull(list.focusedChild)
            for (row in visible) {
                assertEquals("fixed row pitch", Look.px(94), row.height)
                val title = row.findViewById<TextView>(R.id.text_title)
                if (row === focus) {
                    assertEquals(TruncateAt.MARQUEE, title.ellipsize)
                    assertTrue(title.isSelected)
                    assertEquals("marquee needs a single-line layout", 1, title.lineCount)
                } else {
                    assertEquals("unfocused title wraps two lines", 2, title.lineCount)
                    assertEquals(0, title.layout.getEllipsisCount(0))
                    assertTrue(title.layout.getEllipsisCount(1) > 0)
                    assertTrue(
                        "two lines fit: layout=${title.layout.height} row=${row.height}",
                        title.layout.height <= row.height - row.paddingTop - row.paddingBottom
                    )
                }
            }
            assertEquals(
                1,
                visible.map { it.findViewById<TextView>(R.id.text_title).left }.distinct().size
            )
        }

        checkRows()
        val topsBefore = visibleRows(list).associate { list.getChildAdapterPosition(it) to it.top }
        val from = checkNotNull(list.focusedChild)
        val to = checkNotNull(from.focusSearch(View.FOCUS_DOWN))
        to.requestFocus()
        idle(100)
        layoutDialog(dialog)
        checkRows()
        for (row in visibleRows(list)) {
            val pos = list.getChildAdapterPosition(row)
            if (pos in topsBefore) assertEquals("row $pos moved", topsBefore[pos], row.top)
        }
        dialog.dismiss()
    }

    @Test
    fun switchesGroupsWithoutLosingLeftFocusUntilEnter() {
        start()
        playingPosition = 8
        val g1: List<UgcEpisodeModel> = json(
            (0 until 20).joinToString(",", "[", "]") {
                """{"aid":${if (it == 8) 1 else 3000 + it},"cid":${5000 + it},"title":"g1-$it"}"""
            }
        )
        val g2: List<UgcEpisodeModel> = json(
            (0 until 40).joinToString(",", "[", "]") {
                """{"aid":${4000 + it},"cid":${6000 + it},"title":"g2-$it"}"""
            }
        )
        val picker = EpisodePicker(page, linkedMapOf("第一组" to g1, "第二组" to g2))
        page.pauseFor(picker)
        picker.fill()
        layoutDialog(picker)
        val list = checkNotNull(picker.findViewById<RecyclerView>(R.id.recyclerView))
        val column = checkNotNull(picker.findViewById<ViewGroup>(R.id.episode_groups))
        assertEquals(1, (list.layoutManager as GridLayoutManager).spanCount)
        assertEquals(Look.px(488), list.height)
        assertEquals(Look.px(470), list.height - list.paddingBottom)
        assertEquals(8, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))
        assertAlignedTitlesAndIcons(list)

        val second = checkNotNull(column.getChildAt(1))
        assertTrue(second.requestFocus())
        idle(50)
        layoutDialog(picker)
        assertTrue(second.isSelected)
        assertFalse(column.getChildAt(0).isSelected)
        assertTrue("left group keeps focus", second.isFocused)
        assertEquals(40, list.adapter?.itemCount)
        playingPosition = -1
        assertEquals(0, checkNotNull(list.findViewHolderForAdapterPosition(0)).itemView.top)
        assertAlignedTitlesAndIcons(list)

        second.performClick()
        idle(50)
        layoutDialog(picker)
        assertEquals(0, list.getChildAdapterPosition(checkNotNull(list.focusedChild)))
        picker.dismiss()
    }
}
