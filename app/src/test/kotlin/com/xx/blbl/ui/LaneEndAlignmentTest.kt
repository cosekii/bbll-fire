package com.xx.blbl.ui

import android.view.View
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import org.junit.Assert.assertEquals
import org.junit.Test

/** Episode rows keep their first and last cards aligned with the title and order button. */
class LaneEndAlignmentTest : ScreenTest() {
    @Test
    fun firstAndLastCardsAlignWithTitleAndOrderButtonAtBothEnds() {
        val page = openPage()
        val item = laneRow(page)
        val rv = item.findViewById<RecyclerView>(R.id.recyclerView)
        val lm = rv.layoutManager as LinearLayoutManager
        val title = item.findViewById<View>(R.id.top_title)
        val order = item.findViewById<View>(R.id.button_order)
        val outer = page.requireView().findViewById<RecyclerView>(R.id.recyclerView)
        val play = checkNotNull(outer.findViewHolderForAdapterPosition(0))
            .itemView.findViewById<View>(R.id.button_continue_watch)
        play.requestFocus()
        idle()

        lm.scrollToPositionWithOffset(0, 0)
        idle()
        val firstCover = coverOf(lm, 0)
        val titleTextLeft = screenLeft(title) + title.paddingStart
        assertEquals(
            "first cover left matches title text left",
            titleTextLeft,
            screenLeft(firstCover)
        )

        lm.scrollToPositionWithOffset(LAST, -100000)
        idle()
        assertEquals(LAST, lm.findLastCompletelyVisibleItemPosition())
        val lastCover = coverOf(lm, LAST)
        assertEquals(1f, lastCover.scaleX, 0f)
        assertEquals(1f, order.scaleX, 0f)
        assertEquals(
            "last cover right matches order button right",
            screenRight(order),
            screenRight(lastCover)
        )
    }

    private fun coverOf(lm: LinearLayoutManager, pos: Int): View =
        checkNotNull(lm.findViewByPosition(pos)).findViewById(R.id.cover)

    private fun screenLeft(view: View): Int = IntArray(2).also { view.getLocationOnScreen(it) }[0]

    private fun screenRight(view: View): Int = screenLeft(view) + view.width

    private fun laneRow(page: SeriesDetailFragment): View {
        val outer = page.requireView().findViewById<RecyclerView>(R.id.recyclerView)
        outer.scrollToPosition(1)
        idle()
        return checkNotNull(outer.findViewHolderForAdapterPosition(1)).itemView
    }

    private fun openPage(): SeriesDetailFragment {
        val page = show(SeriesDetailFragment().apply { arguments = bundleOf("seasonId" to 7L) })
        val eps = (1..12).joinToString { """{"id":$it,"aid":$it,"cid":$it,"title":"$it"}""" }
        answer(
            "getVideoEpisodes",
            json<Base2Response<EpisodesDetailModel>>(
                """{"result":{"season_id":7,"episodes":[$eps]}}"""
            )
        )
        idle()
        return page
    }

    companion object {
        private const val LAST = 11
    }
}
