package com.xx.blbl.ui

import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.series.AllSeriesFilterModel
import com.xx.blbl.model.series.SeriesTypeEnum
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetAllSeriesWrapper
import com.xx.blbl.ui.adapter.PagedListAdapter
import com.xx.blbl.ui.catalog.SeriesBrowserFragment
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.catalog.SeriesFilters
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val INDEX = "getAllSeries"

/** The index of all series, with its filters. */
class SeriesBrowserTest : ListTest() {
    private fun open(type: Int = 1) =
        show(SeriesBrowserFragment().apply { arguments = bundleOf("seasonType" to type) })

    private fun answer(ids: Iterable<Int>) {
        val series = ids.map { """{"season_id":$it,"title":"s$it"}""" }
        answer(INDEX, json<BaseResponse<GetAllSeriesWrapper>>("""{"data":{"list":$series}}"""))
        idle()
    }

    private val SeriesBrowserFragment.adapter get() = list().adapter as PagedListAdapter

    private fun SeriesBrowserFragment.count() = adapter.items.size

    private fun SeriesBrowserFragment.hasMore() = adapter.itemCount > count()

    private fun SeriesBrowserFragment.view(id: Int): View = requireView().findViewById(id)

    private fun SeriesBrowserFragment.message() =
        requireView().label(R.id.text_info).takeIf { view(R.id.view_info).isShown }

    private fun SeriesBrowserFragment.filters() = view(R.id.recyclerViewFilter) as RecyclerView

    private fun SeriesBrowserFragment.focusedCard() = list().run {
        focusedChild?.let { getChildAdapterPosition(it) }
    }

    private fun SeriesBrowserFragment.filterTexts() = filters().run {
        (0 until checkNotNull(adapter).itemCount).map { row(it).label(R.id.text_filter) }
    }

    private fun page() = asked(INDEX).last()[0]

    @Suppress("UNCHECKED_CAST")
    private fun sentFilters() = asked(INDEX).last()[2] as List<AllSeriesFilterModel>

    private fun choose(option: Int) {
        val list = (dialog() as AlertDialog).listView
        list.performItemClick(list.adapter.getView(option, null, list), option, option.toLong())
        idle()
    }

    @Test
    fun eachKindHasItsFilters() {
        val keys = SeriesKind.entries.associateWith { kind ->
            val page = open(kind.type)
            assertEquals(kind.title, page.requireView().label(R.id.text_top_title))
            assertEquals(kind.type, asked(INDEX).last()[1])
            val texts = sentFilters().map { "${it.options?.first()?.title}" }.toMutableList()
            if (texts.isNotEmpty()) texts[0] = "按${texts[0]}"
            assertEquals(texts, page.filterTexts())
            sentFilters().joinToString(" ") {
                val grows = it.key == "year" || it.key == "release_date"
                "${it.key}:${if (grows) "any" else it.options?.size}"
            }
        }
        assertEquals(SeriesKind.entries.associateWith { it.filters }, keys)
        assertEquals("", open(9).filterTexts().joinToString())
    }

    private fun options(kind: SeriesTypeEnum, key: String, now: Int = 2026) =
        SeriesFilters(activity, kind, now).all().single { it.key == key }.options.orEmpty()
            .map { it.title.orEmpty() to it.value.orEmpty() }

    /** The values are those that Bilibili's own index offers. */
    @Test
    fun yearsReachTheCurrentOne() {
        val years = options(SeriesTypeEnum.Anime, "year")
        assertEquals("全部年份" to "-1", years[0])
        assertEquals("2026" to "[2026,2027)", years[1])
        assertEquals("2015" to "[2015,2016)", years[12])
        assertEquals("2014-2010" to "[2010,2015)", years[13])
        assertEquals("更早" to "[,1980)", years.last())
        assertEquals("2027" to "[2027,2028)", options(SeriesTypeEnum.Anime, "year", 2027)[1])
        val dates = options(SeriesTypeEnum.Movie, "release_date")
        assertEquals("2026" to "[2026-01-01 00:00:00,2027-01-01 00:00:00)", dates[1])
        assertEquals("2015-2010" to "[2010-01-01 00:00:00,2016-01-01 00:00:00)", dates[12])
        for (spans in listOf(years, dates).map { it.drop(1) }) {
            val ends = spans.map { it.second.trim('[', ')').split(',') }
            assertEquals("no gaps", ends.dropLast(1).map { it[0] }, ends.drop(1).map { it[1] })
        }
    }

    /**
     * Bilibili ignores a value that its index does not offer and answers with everything.
     * The file holds the answers of /pgc/season/index/condition from 2026-12-26, without years.
     */
    @Test
    fun offersWhatTheServerKnows() {
        val known = checkNotNull(javaClass.getResource("/series-index-values.txt")).readText()
            .trim().lines().map { it.split(' ') }
            .associate { (it[0] to it[1]) to it.drop(2) }
        val offered = SeriesTypeEnum.entries.flatMap { kind ->
            SeriesFilters(activity, kind).all().map { filter ->
                val values = filter.options.orEmpty().map { it.value.orEmpty() }
                (kind.name to filter.key.orEmpty()) to values.sorted()
            }
        }.filter { it.first.second !in setOf("year", "release_date") }.toMap()
        assertEquals(known.keys, offered.keys)
        val wrong = known.keys.filter { known[it] != offered[it] }
        assertEquals(emptyMap<Any, Any>(), wrong.associateWith { offered[it] })
    }

    @Test
    fun offersEachStyleOnce() {
        for (kind in SeriesTypeEnum.entries) {
            val styles = options(kind, "style_id")
            assertEquals("$kind", styles.distinct(), styles)
        }
    }

    private enum class SeriesKind(val type: Int, val title: String, val filters: String) {
        ANIME(
            1,
            "番剧",
            "order:5 season_version:4 spoken_language_type:3 area:4 is_finish:3 season_status:4 " +
                "season_month:5 year:any style_id:39"
        ),
        FILM(
            2,
            "电影",
            "order:4 area:13 style_id:23 release_date:any season_status:4"
        ),
        DOCUMENTARY(
            3,
            "纪录片",
            "order:5 style_id:19 producer_id:18 release_date:any season_status:3"
        ),
        CHINESE(
            4,
            "国创",
            "order:5 season_version:4 is_finish:3 season_status:4 year:any style_id:40"
        ),
        DRAMA(
            5,
            "电视剧",
            "order:5 area:6 style_id:17 release_date:any season_status:3"
        ),
        VARIETY(
            7,
            "综艺",
            "order:5 season_status:3 style_id:17"
        )
    }

    @Test
    fun loadsPageAfterPage() {
        val page = open()
        assertEquals(1, page())
        answer(1..24)
        assertEquals(24, page.count())
        assertTrue(page.hasMore())
        assertEquals("the first card gets the focus", 0, page.focusedCard())
        page.list().row(23)
        assertEquals(2, page())
        fail(INDEX, IOException())
        idle()
        assertTrue(page.adapter.loadFailed())
        assertEquals(text(R.string.no_connection), lastToast())
        assertEquals(24, page.count())
        page.list().row(23).requestFocus()
        idle()
        val sent = asked(INDEX).size
        page.list().focusSearch(page.list().findFocus(), View.FOCUS_DOWN)
        idle()
        assertEquals(2, page())
        assertTrue(asked(INDEX).size >= sent)
        answer(31..34)
        assertEquals(28, page.count())
        assertFalse(page.hasMore())
        page.list().row(27).performClick()
        idle()
        val opened = activity.supportFragmentManager.fragments.last() as SeriesDetailFragment
        assertEquals(34L, opened.arguments?.getLong("seasonId"))
    }

    @Test
    fun anEmptyPageIsTheEnd() {
        val page = open()
        answer(1..24)
        page.list().row(23)
        assertEquals(2, page())
        answer(emptyList())
        assertFalse(page.hasMore())
        assertEquals(null, page.message())
    }

    @Test
    fun saysThatNothingCame() {
        val page = open()
        answer(emptyList())
        assertEquals(text(R.string.empty_data), page.message())
        answer(1..3)
        assertEquals(null, page.message())
        fail(INDEX, IOException())
        idle()
        assertEquals(retryText(), page.message())
        answer(INDEX, json<BaseResponse<GetAllSeriesWrapper>>("""{"data":{}}"""))
        idle()
        assertEquals(text(R.string.empty_data), page.message())
        assertEquals(3, page.count())
    }

    private fun retryText() =
        app.getString(R.string.search_result_retry, text(R.string.no_connection))

    @Test
    fun okTriesAgainAfterAFailure() {
        val page = open()
        val message = page.view(R.id.text_info)
        repeat(2) {
            fail(INDEX, IOException())
            idle()
            assertEquals(retryText(), page.message())
            assertTrue(message.isFocused)
            val sent = asked(INDEX).size
            message.performClick()
            message.performClick()
            assertEquals("one at a time", sent + 1, asked(INDEX).size)
        }
        answer(1..24)
        assertEquals(null, page.message())
        assertEquals(0, page.focusedCard())
    }

    @Test
    fun aFailedFilterCanBeTriedAgain() {
        val page = open()
        answer(1..24)
        val row = page.filters().row(3)
        row.requestFocus()
        row.performClick()
        idle()
        choose(2)
        fail(INDEX, IOException())
        idle()
        assertTrue("the focus stays at the filters", page.filters().hasFocus())
        assertFalse("no hidden poster takes the focus", page.list().isShown)
        assertTrue(page.handleBack())
        val message = page.view(R.id.text_info)
        assertTrue(message.isFocused)
        message.performClick()
        answer(emptyList())
        assertEquals(text(R.string.empty_data), page.message())
        assertFalse(message.isFocusable)
        assertTrue(
            "an empty list leaves a filter to press",
            page.filters().row(0).isFocused
        )
        val again = page.filters().row(3)
        again.requestFocus()
        again.performClick()
        idle()
        choose(0)
        answer(1..3)
        assertTrue(page.list().isShown)
        assertTrue(page.filters().hasFocus())
    }

    @Test
    fun backLeavesTheFiltersAfterAFilterReloadsTheCards() {
        val page = open()
        answer(1..24)
        val row = page.filters().row(3)
        row.requestFocus()
        row.performClick()
        idle()
        choose(2)
        answer(51..53)
        assertTrue(page.filters().hasFocus())
        leave()
        idle()
        assertTrue("first back leaves filters, not the page", page.isAdded)
        assertTrue("focus moves to the posters", page.list().findFocus() != null)
        leave()
        idle()
        assertFalse(page.isAdded)
    }

    @Test
    fun backLeavesAnEmptyIndexFromItsFilters() {
        val page = open()
        answer(emptyList())
        assertEquals(text(R.string.empty_data), page.message())
        assertTrue(page.filters().row(0).isFocused)
        activity.back()
        idle()
        assertFalse(page.isAdded)
    }

    @Test
    fun waitsForTheAnswerThenShowsIt() {
        val page = open()
        assertTrue(
            "while the page loads the focus waits on the page itself",
            page.view(R.id.view_park).isFocused
        )
        answer(1..24)
        assertEquals(0, page.focusedCard())
        activity.back()
        idle()
        assertFalse(page.isAdded)
    }

    @Test
    fun filtersStayInSight() {
        val page = open()
        answer(1..24)
        val filters = page.filters()
        val margin = app.resources.getDimensionPixelSize(R.dimen.px60)
        assertTrue("whole, within the margin", filters.right <= page.requireView().width - margin)
        assertTrue("beside the posters", page.list().row(4).right <= filters.left)
        for (row in 0 until 9) {
            val text: TextView = filters.row(row).findViewById(R.id.text_filter)
            assertTrue("$row", text.isShown && text.layout.getEllipsisCount(0) == 0)
        }
        page.list().row(5).requestFocus()
        filters.row(1).requestFocus()
        idle()
        leave()
        idle()
        assertTrue("back goes to the posters first", page.isAdded)
        assertEquals(5, page.focusedCard())
        leave()
        idle()
        assertFalse(page.isAdded)
    }

    @Test
    fun aFilterLoadsTheListAgain() {
        val page = open()
        answer(1..24)
        page.list().row(23)
        val late = callback(INDEX)
        assertEquals(2, page())
        val row = page.filters().row(3)
        row.requestFocus()
        row.performClick()
        idle()
        assertEquals("全部地区", (dialog() as AlertDialog).listView.adapter.getItem(0))
        choose(2)
        assertEquals(null, dialog())
        assertEquals(1, page())
        assertEquals(listOf(0, 0, 0, 2), sentFilters().take(4).map { it.currentSelect })
        assertEquals("美国", page.filterTexts()[3])
        late.onResponse(json<BaseResponse<GetAllSeriesWrapper>>("""{"data":{"list":[]}}"""))
        late.onFailure(IOException())
        idle()
        assertEquals("a late answer changes nothing", 24, page.count())
        answer(51..53)
        assertEquals(3, page.count())
        assertFalse(page.hasMore())
        assertTrue("the focus stays at the filters", page.filters().hasFocus())
    }

    @Test
    fun theFocusComesBackToTheSeries() {
        val page = open()
        answer(1..24)
        val card = page.list().row(8)
        card.requestFocus()
        press(card, KeyEvent.KEYCODE_DPAD_CENTER)
        card.performClick()
        idle()
        leave()
        idle()
        assertEquals(8, page.focusedCard())
    }

    @Test
    fun forgetsAnswersAfterItIsClosed() {
        val page = open()
        leave()
        idle()
        assertFalse(page.isAdded)
        answer(1..3)
        fail(INDEX, IOException())
        idle()
    }
}
