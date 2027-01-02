package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.lane.LaneInfoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetLaneWrapper
import com.xx.blbl.ui.home.SeriesLanesFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rebinding a line of series keeps its cards and the focus inside them. */
class SeriesRowRebindTest : ListTest() {
    private fun open(): SeriesLanesFragment {
        val page = show(SeriesLanesFragment().apply { arguments = bundleOf("type" to 1) })
        val lanes = listOf(lane("a", series(1..6)), lane("b", series(11..16))).joinToString()
        answer(
            LANES,
            json<BaseResponse<GetLaneWrapper>>(
                """{"data":{"next_cursor":5,"has_next":0,"modules":[$lanes]}}"""
            )
        )
        idle()
        return page
    }

    private fun series(ids: IntRange) = ids.map {
        """{"season_id":$it,"title":"s$it","cover":"//c/$it"}"""
    }

    private fun lane(title: String, items: List<String>) = """{"title":"$title","items":$items}"""

    private fun SeriesLanesFragment.cards(position: Int): RecyclerView {
        list().scrollToPosition(position)
        idle()
        val row = checkNotNull(list().findViewHolderForAdapterPosition(position)).itemView
        return row.findViewById(R.id.recyclerView)
    }

    private fun cardView(cards: RecyclerView, position: Int): View =
        checkNotNull(cards.findViewHolderForAdapterPosition(position)).itemView.let {
            it.findViewById(R.id.click_view) ?: it
        }

    private fun focusedTitle(): String? {
        val focus = activity.window.decorView.findFocus()
        return focus?.findViewById<TextView>(R.id.textView)?.text?.toString()
    }

    @Test
    fun rebindingTheRowKeepsTheFocusedCard() {
        val page = open()
        val cards = page.cards(1)
        val card = cardView(cards, 3)
        assertTrue(card.requestFocus())
        idle()
        assertEquals("s14", focusedTitle())

        checkNotNull(page.listAdapter).notifyItemChanged(1)
        idle()

        assertEquals("s14", focusedTitle())
        assertTrue(card.isFocused)
        assertSame(card, cardView(cards, 3))
    }

    @Test
    fun rebindingTheRowDoesNotRebuildUnchangedCards() {
        val page = open()
        val cards = page.cards(1)
        val before = (0..5).map { cardView(cards, it) }

        checkNotNull(page.listAdapter).notifyItemChanged(1)
        idle()

        val after = (0..5).map { cardView(cards, it) }
        for (i in 0..5) assertSame(before[i], after[i])
    }

    @Test
    fun rebindingTheRowShowsChangedFieldsWithoutLosingFocus() {
        val page = open()
        val cards = page.cards(1)
        val card = cardView(cards, 3)
        assertTrue(card.requestFocus())
        idle()
        val item = checkNotNull(page.listAdapter?.itemAt(1) as? LaneInfoModel)
        item.items?.get(3)?.title = "renamed"

        checkNotNull(page.listAdapter).notifyItemChanged(1)
        idle()

        assertSame(card, cardView(cards, 3))
        assertEquals("renamed", cardView(cards, 3).label(R.id.textView))
        assertTrue(card.isFocused)
    }

    private companion object {
        const val LANES = "getLane"
    }
}
