package com.xx.blbl.ui

import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.user.CheckRelationModel
import com.xx.blbl.model.user.UserSpaceInfo
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.CollectionsResponse
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.user.UserSpaceFragment
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SERIES_DETAIL = "getVideoEpisodes"
private const val DYNAMIC = "getUserDynamic"
private const val RELATION = "checkUserRelation"
private const val COLLECTIONS = "getCollections"

/** Direction keys on the series detail header and the user space header. */
class HeaderFocusTest : ListTest() {

    private fun episode(id: Int) =
        """{"id":$id,"aid":${id + 100},"cid":${id + 200},"bvid":"BV$id","title":"$id",
        "cover":"//c/$id","pub_time":5,"share_url":"u$id","long_title":"part $id",
        "show_title":"第${id}话 part $id"}"""

    private fun openSeries(evaluate: String = ""): SeriesDetailFragment {
        val page = show(SeriesDetailFragment().apply { arguments = bundleOf("seasonId" to 7) })
        val episodes = (1..12).joinToString { episode(it) }
        val body = """{"result":{"season_id":7,"season_title":"Season","title":"Title",
            "cover":"//cover","evaluate":"$evaluate","episodes":[$episodes],
            "section":[{"title":"extras","episodes":[${episode(31)},${episode(32)}]}]}}"""
        answer(SERIES_DETAIL, json<Base2Response<EpisodesDetailModel>>(body))
        idle()
        return page
    }

    private fun openUser(
        followed: Boolean = false,
        collectionsTotal: Int = 0,
        videosCount: Int = 20,
        totalCount: Int = 20
    ): UserSpaceFragment {
        val page = show(
            UserSpaceFragment().apply {
                arguments = bundleOf("mid" to "5", "name" to "小潮院长", "avatar" to "//a")
            }
        )
        answerDynamic(videosCount, totalCount)
        answer(
            RELATION,
            json<BaseResponse<CheckRelationModel>>(
                """{"data":{"attribute":${if (followed) 2 else 0}}}"""
            )
        )
        answerCollections(collectionsTotal)
        idle()
        assertTrue("header shown", page.list().row(0).isShown)
        return page
    }

    private fun answerDynamic(videosCount: Int, totalCount: Int) {
        val rows = (1..videosCount).joinToString { plain(it) }
        answer(
            DYNAMIC,
            json<BaseResponse<UserDynamicResponse>>(
                """{"data":{"archives":[$rows],"page":{"count":$totalCount}}}"""
            )
        )
        idle()
    }

    private fun answerCollections(total: Int) {
        answer(
            COLLECTIONS,
            json<BaseResponse<CollectionsResponse>>(
                """{"data":{"items_lists":{"page":{"total":$total},
                "seasons_list":[],"series_list":[]}}}"""
            )
        )
        idle()
    }

    /** Moves focus the way a direction key does and returns the view that ends focused. */
    private fun View.go(key: Int): View {
        val direction = when (key) {
            KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
            else -> View.FOCUS_DOWN
        }
        val next = focusSearch(direction)
        if (next != null && next !== this) next.requestFocus()
        idle()
        return checkNotNull(activity.window.decorView.findFocus())
    }

    private fun visualRect(view: View): Rect {
        var left = 0
        var top = 0
        var current: View? = view
        while (current != null) {
            left += current.left
            top += current.top
            val parent = current.parent as? View
            if (parent != null) {
                left -= parent.scrollX
                top -= parent.scrollY
            }
            current = parent
        }
        return Rect(left, top, left + view.width, top + view.height)
    }

    private fun centerX(view: View): Int = (visualRect(view).left + visualRect(view).right) / 2

    private fun inside(root: View, child: View): Boolean {
        var at: View? = child
        while (at != null) {
            if (at === root) return true
            at = at.parent as? View
        }
        return false
    }

    private fun itemAt(page: androidx.fragment.app.Fragment, position: Int): View =
        checkNotNull(page.list().findViewHolderForAdapterPosition(position)).itemView

    private fun seriesHeader(page: SeriesDetailFragment) = itemAt(page, 0)

    private fun firstLane(page: SeriesDetailFragment): RecyclerView =
        itemAt(page, 1).findViewById(R.id.recyclerView)

    private fun laneCards(lane: RecyclerView): List<View> =
        (0 until lane.childCount).mapNotNull { lane.getChildAt(it) }.filter { it.isShown }

    private fun userButtons(page: UserSpaceFragment): List<View> {
        val bar = itemAt(page, 0).findViewById<ViewGroup>(R.id.view_buttons)
        return (0 until bar.childCount).mapNotNull { bar.getChildAt(it) }.filter { it.isShown }
    }

    /** Shortest direction-key path length between two views, or null. */
    private fun hops(from: View, target: View, maxDepth: Int): Int? {
        val keys = listOf(View.FOCUS_UP, View.FOCUS_DOWN, View.FOCUS_LEFT, View.FOCUS_RIGHT)
        var frontier = listOf(from)
        val seen = mutableSetOf(from)
        for (depth in 0..maxDepth) {
            if (target in frontier) return depth
            val next = frontier.flatMap { view ->
                keys.mapNotNull { view.focusSearch(it) }.filter { seen.add(it) }
            }
            if (next.isEmpty()) return null
            frontier = next
        }
        return null
    }

    private fun assertHeaderRowOnly(buttons: List<View>) {
        for (button in buttons) {
            button.requestFocus()
            assertTrue(
                "LEFT stays in row from $button",
                button.go(KeyEvent.KEYCODE_DPAD_LEFT) in buttons
            )
            button.requestFocus()
            assertTrue(
                "RIGHT stays in row from $button",
                button.go(KeyEvent.KEYCODE_DPAD_RIGHT) in buttons
            )
        }
        val first = buttons.first()
        val last = buttons.last()
        first.requestFocus()
        assertSame(first, first.go(KeyEvent.KEYCODE_DPAD_LEFT))
        last.requestFocus()
        assertSame(last, last.go(KeyEvent.KEYCODE_DPAD_RIGHT))
        for (i in 0 until buttons.size - 1) {
            buttons[i].requestFocus()
            assertSame(buttons[i + 1], buttons[i].go(KeyEvent.KEYCODE_DPAD_RIGHT))
            buttons[i + 1].requestFocus()
            assertSame(buttons[i], buttons[i + 1].go(KeyEvent.KEYCODE_DPAD_LEFT))
        }
    }

    @Test
    fun seriesButtonUpReachesDescriptionAndDownReturnsToButton() {
        val page = openSeries(longEvaluate())
        val header = seriesHeader(page)
        val description = header.findViewById<android.widget.TextView>(R.id.text_description)
        val play: View = header.findViewById(R.id.button_continue_watch)
        val follow: View = header.findViewById(R.id.button_follow_series)
        assertSame(description, play.go(KeyEvent.KEYCODE_DPAD_UP))
        assertSame(play, description.go(KeyEvent.KEYCODE_DPAD_DOWN))
        description.requestFocus()
        assertSame(description, description.go(KeyEvent.KEYCODE_DPAD_UP))
        assertSame(description, description.go(KeyEvent.KEYCODE_DPAD_LEFT))
        assertSame(description, description.go(KeyEvent.KEYCODE_DPAD_RIGHT))
        description.performClick()
        assertSame(play, description.go(KeyEvent.KEYCODE_DPAD_DOWN))
        play.visibility = View.GONE
        assertSame(follow, description.go(KeyEvent.KEYCODE_DPAD_DOWN))
    }

    private fun longEvaluate() = (1..8).joinToString("\\n") { "第${it}行剧情简介，检查上下往返" }

    @Test
    fun shortDescriptionIsNotFocusableAndUpStaysOnButton() {
        val page = openSeries("单行本第7、10卷限定版同捆OAD")
        val desc = seriesHeader(page).findViewById<android.widget.TextView>(R.id.text_description)
        val play: View = seriesHeader(page).findViewById(R.id.button_continue_watch)
        assertFalse(desc.isFocusable)
        play.requestFocus()
        assertSame(play, play.go(KeyEvent.KEYCODE_DPAD_UP))
        desc.performClick()
        idle()
        assertEquals(2, desc.maxLines)
    }

    @Test
    fun switchingSeriesFromLongToShortCollapsesAndClearsFocus() {
        val page = openSeries(longEvaluate())
        val desc = seriesHeader(page).findViewById<android.widget.TextView>(R.id.text_description)
        desc.performClick()
        idle()
        assertTrue(desc.isFocusable && desc.maxLines > 2)
        page.reloadContent()
        val body = """{"result":{"season_id":8,"evaluate":"短简介","episodes":[]}}"""
        answer(SERIES_DETAIL, json<Base2Response<EpisodesDetailModel>>(body))
        idle()
        val short = seriesHeader(page).findViewById<android.widget.TextView>(R.id.text_description)
        assertEquals(2, short.maxLines)
        assertFalse(short.isFocusable)
        val play: View = seriesHeader(page).findViewById(R.id.button_continue_watch)
        play.requestFocus()
        assertSame(play, play.go(KeyEvent.KEYCODE_DPAD_UP))
    }

    @Test
    fun userSpaceSignUsesBodySizeAndButtonGapsAre16() {
        val page = openUser(collectionsTotal = 21, videosCount = 3)
        answer(
            "getUserSpace",
            json<BaseResponse<UserSpaceInfo>>("""{"data":{"name":"Ann","sign":"A signature"}}""")
        )
        idle()
        val head = itemAt(page, 0)
        val sign = head.findViewById<android.widget.TextView>(R.id.text_subtitle)
        assertTrue(sign.isShown)
        assertEquals(head.resources.getDimension(R.dimen.px30), sign.textSize)
        val bar = head.findViewById<ViewGroup>(R.id.view_buttons)
        for (i in 0 until bar.childCount) {
            val lp = bar.getChildAt(i).layoutParams as ViewGroup.MarginLayoutParams
            if (i > 0) assertEquals("gap before child $i", Look.px(16), lp.marginStart)
        }
    }

    @Test
    fun seriesHeaderLeftAndRightStayOnHeaderButtons() {
        val page = openSeries()
        val header = seriesHeader(page)
        val play: View = header.findViewById(R.id.button_continue_watch)
        val follow: View = header.findViewById(R.id.button_follow_series)
        play.requestFocus()
        assertSame(play, play.go(KeyEvent.KEYCODE_DPAD_LEFT))
        assertSame(follow, play.go(KeyEvent.KEYCODE_DPAD_RIGHT))
        follow.requestFocus()
        assertSame(follow, follow.go(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertSame(play, follow.go(KeyEvent.KEYCODE_DPAD_LEFT))
    }

    @Test
    fun seriesHeaderDownLandsDirectlyBelowOnFirstLaneCards() {
        val page = openSeries()
        val header = seriesHeader(page)
        val lane = firstLane(page)
        for (id in listOf(R.id.button_continue_watch, R.id.button_follow_series)) {
            val button: View = header.findViewById(id)
            button.requestFocus()
            val card = button.go(KeyEvent.KEYCODE_DPAD_DOWN)
            assertTrue("lands in first lane", inside(lane, card))
            val rect = visualRect(card)
            assertTrue("card is below button", rect.top > visualRect(button).bottom - 40)
            assertTrue("button centre inside card", centerX(button) in rect.left..rect.right)
        }
    }

    @Test
    fun seriesCardLeftAndRightNeverLeaveTheLane() {
        val page = openSeries()
        val lane = firstLane(page)
        val cards = laneCards(lane)
        assertTrue(cards.size >= 4)
        val first = cards.first()
        first.requestFocus()
        assertSame(first, first.go(KeyEvent.KEYCODE_DPAD_LEFT))
        var focused: View = cards[1]
        focused.requestFocus()
        repeat(12) {
            focused = focused.go(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertTrue("focus stays in the lane: $focused", inside(lane, focused))
        }
    }

    @Test
    fun seriesCardUpReturnsToNearestHeaderButton() {
        val page = openSeries()
        val header = seriesHeader(page)
        val play: View = header.findViewById(R.id.button_continue_watch)
        val follow: View = header.findViewById(R.id.button_follow_series)
        val order: View = itemAt(page, 1).findViewById(R.id.button_order)
        page.list().scrollToPosition(0)
        idle()
        for (button in listOf(play, follow)) {
            button.requestFocus()
            val card = button.go(KeyEvent.KEYCODE_DPAD_DOWN)
            assertSame("round trip from button", button, card.go(KeyEvent.KEYCODE_DPAD_UP))
        }
        val cards = laneCards(firstLane(page))
        val leftmost = cards.minBy { visualRect(it).left }
        leftmost.requestFocus()
        assertSame(play, leftmost.go(KeyEvent.KEYCODE_DPAD_UP))
        for (card in cards.take(4)) {
            card.requestFocus()
            val up = card.go(KeyEvent.KEYCODE_DPAD_UP)
            assertTrue("up lands on a button above: $up", up in listOf(play, follow, order))
            assertTrue("button is above the card", visualRect(up).bottom <= visualRect(card).top)
        }
    }

    @Test
    fun seriesOrderButtonStaysOnHorizontalKeysAndRemainsReachable() {
        val page = openSeries()
        val play: View = seriesHeader(page).findViewById(R.id.button_continue_watch)
        val follow: View = seriesHeader(page).findViewById(R.id.button_follow_series)
        val order: View = itemAt(page, 1).findViewById(R.id.button_order)
        order.requestFocus()
        assertSame(order, order.go(KeyEvent.KEYCODE_DPAD_LEFT))
        assertSame(order, order.go(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertSame(follow, order.go(KeyEvent.KEYCODE_DPAD_UP))
        val down = order.go(KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue("order DOWN lands in its lane", inside(firstLane(page), down))
        assertNotNull(hops(play, order, 5))
        assertNotNull(hops(order, play, 4))
        assertTrue(hops(play, order, 5) ?: 99 <= 5)
        assertTrue(hops(order, play, 4) ?: 99 <= 4)
    }

    @Test
    fun seriesInterceptorLeavesDefaultWhenOutsideOrAboveHidden() {
        val page = openSeries()
        val lm = checkNotNull(page.list().layoutManager)
        val play: View = seriesHeader(page).findViewById(R.id.button_continue_watch)
        assertNull(lm.onInterceptFocusSearch(play, View.FOCUS_FORWARD))
        assertNull(lm.onInterceptFocusSearch(activity.tabBar, View.FOCUS_UP))
        page.list().scrollToPosition(2)
        idle()
        val lane2 = itemAt(page, 2).findViewById<RecyclerView>(R.id.recyclerView)
        val card = laneCards(lane2).first()
        assertNull(lm.onInterceptFocusSearch(card, View.FOCUS_UP))
        assertSame(card, lm.onInterceptFocusSearch(card, View.FOCUS_LEFT))
        assertNull(lm.onInterceptFocusSearch(card, View.FOCUS_DOWN))
        val order2: View = itemAt(page, 2).findViewById(R.id.button_order)
        assertNull(lm.onInterceptFocusSearch(order2, View.FOCUS_UP))
    }

    @Test
    fun userHeaderTwoButtonsLeftRightNeverJumpToCards() {
        val page = openUser(videosCount = 20, totalCount = 20)
        assertHeaderRowOnly(userButtons(page))
    }

    @Test
    fun userHeaderFiveButtonsLeftRightSkipNothingAndStayInRow() {
        val page = openUser(followed = true, collectionsTotal = 5, totalCount = 70)
        val buttons = userButtons(page)
        assertEquals(5, buttons.size)
        assertHeaderRowOnly(buttons)
        for (button in buttons) {
            button.requestFocus()
            assertSame(button, button.go(KeyEvent.KEYCODE_DPAD_UP))
        }
    }

    @Test
    fun userHeaderAdaptsWhenCollectionsAppearLater() {
        val page = openUser(videosCount = 20, totalCount = 20)
        val follow = userButtons(page).first()
        follow.requestFocus()
        answerCollections(5)
        val buttons = userButtons(page)
        assertEquals(3, buttons.size)
        assertSame(buttons[1], follow.go(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertSame(follow, buttons[1].go(KeyEvent.KEYCODE_DPAD_LEFT))
    }

    @Test
    fun userHeaderDownLandsBelowAndFirstRowUpGoesToNearestButton() {
        val page = openUser(followed = true, collectionsTotal = 5, totalCount = 70)
        val buttons = userButtons(page)
        for (button in buttons) {
            button.requestFocus()
            val card = button.go(KeyEvent.KEYCODE_DPAD_DOWN)
            val position = page.list().getChildAdapterPosition(card)
            assertTrue("DOWN lands on a first-row card, got pos $position", position in 1..4)
            assertTrue(
                "card contains button centre",
                centerX(button) in
                    visualRect(card).left..visualRect(card).right
            )
        }
        for (position in 1..4) {
            val card = itemAt(page, position)
            card.requestFocus()
            val up = card.go(KeyEvent.KEYCODE_DPAD_UP)
            val expected = buttons.minBy { abs(centerX(it) - centerX(card)) }
            assertSame("nearest visible header button from pos $position", expected, up)
            assertTrue("UP button is visible", up.isShown)
        }
    }

    @Test
    fun userGridKeepsHorizontalKeysInRowAndVerticalAboveFirstRowInColumn() {
        val page = openUser(videosCount = 20, totalCount = 70)
        val lm = checkNotNull(page.list().layoutManager)
        for (position in listOf(2, 3, 6, 7)) {
            val card = itemAt(page, position)
            card.requestFocus()
            assertSame(itemAt(page, position - 1), card.go(KeyEvent.KEYCODE_DPAD_LEFT))
            assertSame(itemAt(page, position + 1), card.go(KeyEvent.KEYCODE_DPAD_RIGHT))
        }
        val leftEdge = itemAt(page, 1)
        leftEdge.requestFocus()
        assertSame(leftEdge, leftEdge.go(KeyEvent.KEYCODE_DPAD_LEFT))
        val rightEdge = itemAt(page, 4)
        rightEdge.requestFocus()
        assertSame(rightEdge, rightEdge.go(KeyEvent.KEYCODE_DPAD_RIGHT))
        val row1 = itemAt(page, 6)
        row1.requestFocus()
        assertSame(itemAt(page, 2), row1.go(KeyEvent.KEYCODE_DPAD_UP))
        assertNull(lm.onInterceptFocusSearch(row1, View.FOCUS_DOWN))
    }

    @Test
    fun userCardUpSkipsHiddenButtons() {
        val page = openUser(followed = false, collectionsTotal = 0, totalCount = 70)
        val buttons = userButtons(page)
        assertEquals(
            listOf(R.id.button_follow, R.id.button_search, R.id.button_years),
            buttons.map { it.id }
        )
        for (position in 1..4) {
            val card = itemAt(page, position)
            card.requestFocus()
            val up = card.go(KeyEvent.KEYCODE_DPAD_UP)
            assertTrue("UP lands on a visible button: $up", up in buttons && up.isVisible)
            val expected = buttons.minBy { abs(centerX(it) - centerX(card)) }
            assertSame(expected, up)
        }
    }

    @Test
    fun userLastRowDownStillAsksForMore() {
        val page = openUser(videosCount = 20, totalCount = 70)
        val askedBefore = asked(DYNAMIC).size
        page.list().scrollToPosition(20)
        idle()
        val lastCard = itemAt(page, 20)
        lastCard.requestFocus()
        lastCard.focusSearch(View.FOCUS_DOWN)
        idle()
        assertTrue("last row DOWN loads more", asked(DYNAMIC).size > askedBefore)
    }

    @Test
    fun userHeaderDownWithNoCardsStaysOnButton() {
        val page = openUser(videosCount = 0, totalCount = 0)
        val button = userButtons(page).first()
        button.requestFocus()
        assertSame(button, button.go(KeyEvent.KEYCODE_DPAD_DOWN))
        val lm = checkNotNull(page.list().layoutManager)
        assertNull(lm.onInterceptFocusSearch(button, View.FOCUS_FORWARD))
        assertNull(lm.onInterceptFocusSearch(activity.tabBar, View.FOCUS_UP))
    }
}
