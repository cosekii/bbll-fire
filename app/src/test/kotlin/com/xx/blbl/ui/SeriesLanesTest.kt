package com.xx.blbl.ui

import android.view.View
import android.widget.RadioGroup
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.lane.LaneInfoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetLaneWrapper
import com.xx.blbl.network.response.GetTimeLineWrapper
import com.xx.blbl.network.response.MyFollowingResponseWrapper
import com.xx.blbl.ui.catalog.SeriesBrowserFragment
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.home.SeriesLanesFragment
import com.xx.blbl.ui.screen.ScreenEvents
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LANES = "getLane"
private const val FOLLOWED = "getMyFollowingSeries"
private const val TIMELINE = "getSeriesTimeLine"

/** The pages of series and films beside the popular videos. */
class SeriesLanesTest : ListTest() {
    private fun open(type: Int = 1) =
        show(SeriesLanesFragment().apply { arguments = bundleOf("type" to type) })

    private fun series(ids: Iterable<Int>) = ids.map {
        """{"season_id":$it,"title":"s$it","cover":"//c/$it"}"""
    }

    private fun lane(title: String, items: List<String>, more: String = "") =
        """{"title":"$title","items":$items$more}"""

    private fun page(vararg lanes: String, more: Int = 0): BaseResponse<GetLaneWrapper> =
        json("""{"data":{"next_cursor":5,"has_next":$more,"modules":${lanes.toList()}}}""")

    private fun feed(ids: IntRange) = lane("feed", series(ids), ""","style":"double_feed"""")

    private fun lanes(vararg lanes: String) {
        answer(LANES, page(*lanes))
        idle()
    }

    private val SeriesLanesFragment.lanes get() = rows.map { it as LaneInfoModel }

    private fun SeriesLanesFragment.names() = lanes.map { it.title }

    private fun SeriesLanesFragment.line(position: Int): View {
        list().scrollToPosition(position)
        idle()
        return checkNotNull(list().findViewHolderForAdapterPosition(position)).itemView
    }

    private fun View.cards(): RecyclerView = findViewById(R.id.recyclerView)

    private fun View.titles() = cards().run {
        (0 until checkNotNull(adapter).itemCount).map { row(it).label(R.id.textView) }
    }

    private fun asks(method: String) = asked(method).last().dropLast(1).joinToString()

    @Test
    fun splitsLanesIntoRowsOfCards() {
        val page = open()
        assertEquals("1, 0, 0", asks(LANES))
        lanes(
            lane("long", series(1..14)),
            lane("empty", emptyList()),
            lane("wide", series(21..25), ""","style":"double_feed""""),
            lane("short", series(31..32))
        )
        assertEquals(listOf("long", "", "", "wide", "", "short"), page.names())
        assertEquals(listOf(6, 6, 2, 4, 1, 2), page.lanes.map { it.items?.size })
        assertFalse(page.hasMore())
        val first = page.line(0)
        assertEquals("long", first.label(R.id.top_title))
        assertEquals((1..6).map { "s$it" }, first.titles())
        assertNull(page.line(1).label(R.id.top_title))
        assertEquals(listOf("s13", "s14"), page.line(2).titles())

        fun columns(row: Int) =
            (page.line(row).cards().layoutManager as GridLayoutManager).spanCount
        assertEquals(listOf(6, 4), listOf(columns(0), columns(3)))

        fun shape(row: Int) = page.line(row).cards().row(0).findViewById<View>(R.id.cover)
            .run { width > height }
        assertEquals(listOf(false, true), listOf(shape(0), shape(3)))
    }

    @Test
    fun describesSeries() {
        val page = open(2)
        assertEquals("2, 0, 0", asks(LANES))

        fun card(more: String) = """{"season_id":1,"title":"s"$more}"""
        val badge = ""","badge_info":{"text":"会员","bg_color_night":"""
        lanes(
            lane(
                "",
                listOf(
                    card(""","desc":"d","subTitle":"t"$badge"#FF0000"}"""),
                    card(""","subTitle":"t"$badge"damaged"}"""),
                    card(""","badge_info":{"text":""}""")
                )
            )
        )
        assertTrue(asked(TIMELINE).isEmpty())
        val cards = page.line(0).cards()
        val texts = (0..2).map { index ->
            listOf(R.id.textView, R.id.text_sub, R.id.text_badge).map { cards.row(index).label(it) }
        }
        assertEquals(
            listOf(listOf("s", "d", "会员"), listOf("s", "t", "会员"), listOf("s", null, null)),
            texts
        )
        val opened = cards.row(1).run {
            performClick()
            idle()
            activity.supportFragmentManager.fragments.last() as SeriesDetailFragment
        }
        assertEquals(1L, opened.arguments?.getLong("seasonId"))
        assertEquals("s", opened.arguments?.getString("title"))
    }

    /** The heading of a lane leads to the index of its kind, when the server names one. */
    @Test
    fun headingsOpenTheIndex() {
        val page = open(2)

        fun headed(url: String) = lane("l", series(1..1), ""","headers":[{"url":"$url"}]""")
        lanes(
            headed("bilibili://index?index_type=2&area=1"),
            headed("bilibili://index?index_type=1&area=1,6,7"),
            headed("bilibili://index?index_type=1&area=2"),
            headed("bilibili://other"),
            headed("bilibili://index?index_type=x"),
            lane("l", series(1..1), ""","headers":[]""")
        )
        val kinds = (0..5).map { position ->
            val row = page.line(position)
            val title: View = row.findViewById(R.id.top_title)
            val more: View = row.findViewById(R.id.button_more)
            assertEquals(more.visibility == View.VISIBLE, title.isFocusable)
            if (more.visibility != View.VISIBLE) return@map null
            val target = if (position == 0) more else title
            target.performClick()
            idle()
            val index = activity.supportFragmentManager.fragments.last() as SeriesBrowserFragment
            leave()
            idle()
            index.arguments?.getInt("seasonType")
        }
        assertEquals(listOf(2, 4, 1, null, null, null), kinds)
    }

    @Test
    fun loadsPageAfterPage() {
        val page = open(2)
        val lanes = Array(20) { lane("lane $it", series(100 + it..100 + it)) }
        answer(LANES, page(*lanes, more = 1))
        idle()
        assertTrue(page.hasMore())
        page.line(19).cards().row(0).requestFocus()
        idle()
        assertEquals("2, 1, 5", asks(LANES))
        fail(LANES, IOException())
        idle()
        assertTrue(checkNotNull(page.listAdapter).loadFailed())
        val sent = asked(LANES).size
        // Nothing scrolls below the last row, so DOWN has to ask again.
        page.list().focusSearch(page.list().findFocus(), View.FOCUS_DOWN)
        idle()
        assertEquals(sent + 1, asked(LANES).size)
        lanes(lane("last", series(1..1)))
        assertEquals(21, page.rows.size)
        assertFalse(page.hasMore())
        page.refresh()
        assertEquals("2, 0, 0", asks(LANES))
        lanes()
        assertEquals("the page keeps what it shows", 21, page.rows.size)
    }

    /** Bilibili sends few lanes, and after them more and more of the last one. */
    @Test
    fun goesOnWithTheLastLane() {
        val page = open(2)
        answer(LANES, page(lane("a", series(1..2)), feed(11..16), more = 1))
        idle()
        assertTrue(page.hasMore())
        page.line(1).cards().row(0).requestFocus()
        idle()
        assertEquals("2, 1, 5", asks(LANES))
        val short = page.line(2).cards()
        short.row(1).requestFocus()
        lanes(feed(17..19))
        assertTrue("the focus stays", short.row(1).isFocused)
        assertEquals(listOf("s15", "s16", "s17", "s18"), page.line(2).titles())
        assertEquals("one heading", listOf("a", "feed", "", ""), page.names())
        val ids = page.lanes.drop(1).map { row -> row.items?.map { it.season_id.toInt() } }
        assertEquals("no gap", listOf((11..14).toList(), (15..18).toList(), listOf(19)), ids)
        assertFalse(page.hasMore())
    }

    /** Bilibili mixes the feed anew for each page, and starts over after some of them. */
    @Test
    fun showsEachSeriesOfTheFeedOnce() {
        val page = open()
        answer(LANES, page(lane("a", series(11..12)), feed(11..16), more = 1))
        idle()

        fun feedTitles() = page.lanes.drop(1).flatMap { it.items.orEmpty() }.map { it.title }
        page.line(page.lanes.lastIndex)
        answer(LANES, page(feed(15..18), more = 1))
        idle()
        assertEquals((11..18).map { "s$it" }, feedTitles())
        page.line(page.lanes.lastIndex)
        val sent = asked(LANES).size
        answer(LANES, page(feed(11..14), more = 1))
        idle()
        assertEquals((11..18).map { "s$it" }, feedTitles())
        page.line(0)
        page.line(page.lanes.lastIndex)
        assertEquals("it started over, so that was all", sent, asked(LANES).size)
    }

    @Test
    fun startsAnotherLaneBelowTheLast() {
        val page = open(2)
        answer(LANES, page(lane("a", series(1..2)), feed(11..16), more = 1))
        idle()
        page.line(1).cards().row(0).requestFocus()
        idle()
        lanes(lane("b", series(3..4)))
        assertEquals(listOf("a", "feed", "", "b"), page.names())
        assertEquals(listOf(2, 4, 2, 2), page.lanes.map { it.items?.size })
    }

    @Test
    fun saysThatNothingCame() {
        val page = open(2)
        lanes()
        assertTrue(page.showsStatus())
        page.reloadContent()
        lanes(lane("l", series(1..1)))
        assertFalse(page.showsStatus())
        val next = open(1)
        fail(LANES, IOException())
        idle()
        assertTrue(next.showsStatus())
    }

    @Test
    fun startsWithTheLanesOfTheLastTime() {
        open(2)
        lanes(lane("kept", series(1..8)))
        waitFor("the lanes are saved") { account.cache.read("laneCacheList2") != null }
        val page = open(2)
        waitFor("shows the saved lanes") { page.names() == listOf("kept", "") }
    }

    private fun focusedTitle() = activity.window.decorView.findFocus().label(R.id.textView)

    /** Opens a page whose saved lanes are on the screen, and goes to "s24" in the third one. */
    private fun openSaved(): SeriesLanesFragment {
        open(1)
        val names = listOf("a", "b", "c")
        lanes(lane("a", series(1..6)), lane("b", series(11..16)), lane("c", series(21..26)))
        waitFor("the lanes are saved") {
            val saved = account.cache.read("laneCacheList1") as? List<*>
            saved.orEmpty().map { (it as LaneInfoModel).title } == names
        }
        val page = open(1)
        waitFor("shows the saved lanes") { page.names() == names }
        page.line(2).cards().row(3).requestFocus()
        return page
    }

    @Test
    fun theAnswerKeepsTheChosenSeries() {
        val page = openSaved()
        val top = lane("a", series(1..6))
        lanes(top, lane("new", series(24..25)), lane("c", series(20..25)))
        assertEquals("s24", focusedTitle())
        val row = page.list().run { getChildAdapterPosition(checkNotNull(focusedChild)) }
        assertEquals("in the lane where it was", 2, row)
        answer(TIMELINE, timeline())
        idle()
        assertEquals("s24", focusedTitle())
        page.refresh()
        lanes(top, lane("d", series(23..24)))
        assertEquals("a wanted refresh starts at the top", "s1", focusedTitle())
    }

    @Test
    fun theChosenSeriesMayMoveOrGo() {
        openSaved()
        lanes(lane("a", series(1..6)), lane("d", series(23..24)))
        assertEquals("in another lane", "s24", focusedTitle())
        openSaved()
        lanes(lane("a", series(1..6)))
        assertEquals("gone", "s1", focusedTitle())
    }

    private fun followed(ids: IntRange): BaseResponse<MyFollowingResponseWrapper> =
        json("""{"data":{"list":${ids.map { """{"season_id":$it,"cover":"//poster/$it"}""" }}}}""")

    /** The lane has stills of episodes; the list of followed series has the posters. */
    @Test
    fun followedSeriesGetTheirPosters() {
        account.userId = 9
        val page = open(1)
        lanes(
            lane("followed", series(listOf(1, 40)), ""","style":"follow""""),
            lane("other", series(1..1))
        )
        assertEquals("1, 1, 30, 9", asks(FOLLOWED))
        val card = page.line(0).cards().row(0)
        card.requestFocus()
        answer(FOLLOWED, followed(1..30))
        idle()

        fun covers() = page.lanes.map { lane -> lane.items.orEmpty().map { it.cover } }
        assertEquals(listOf(listOf("//poster/1", "//c/40"), listOf("//c/1")), covers())
        assertTrue("the focus stays", card.isFocused)
        assertEquals("1, 2, 30, 9", asks(FOLLOWED))
        answer(FOLLOWED, followed(31..40))
        idle()
        assertEquals("//poster/40", covers()[0][1])
        assertEquals(2, asked(FOLLOWED).size)
        // The posters are known by now.
        page.refresh()
        lanes(lane("followed", series(1..1), ""","style":"follow""""))
        assertEquals(listOf(listOf("//poster/1")), covers())
        answer(FOLLOWED, null)
        idle()
    }

    private fun day(weekday: Int, today: Boolean, episodes: String) =
        """{"day_of_week":$weekday,"is_today":${if (today) 1 else 0},"episodes":$episodes}"""

    private fun episode(id: Int, more: String = "") =
        """{"season_id":$id,"episode_id":${id + 100},"title":"e$id","pub_index":"第${id}话",
        "pub_time":"12:00"$more}"""

    /** Thirteen days from a Monday, one episode each; today is the second Monday. */
    private fun timeline(): GetTimeLineWrapper {
        val days = (0..12).map { index ->
            val episodes = when (index) {
                4 -> "[${episode(5, ""","delay_reason":"停更"""")}]"
                6 -> "[]"
                8 -> "[${(20..39).joinToString { episode(it) }}]"
                else -> "[${episode(index + 1)}]"
            }
            day(index % 7 + 1, index == 7, episodes)
        }
        return json("""{"code":0,"result":$days}""")
    }

    @Test
    fun showsWhatComesOutEachDay() {
        val page = open(1)
        lanes(lane("first", series(1..8)), lane("second", series(1..1)))
        answer(TIMELINE, timeline())
        idle()
        assertEquals(listOf("first", "", "", "second"), page.names())
        val row = page.line(2)
        assertEquals("the last days", listOf("e8", "e6", "e5"), row.titles())
        val card = row.cards().row(2)
        assertEquals("停更", card.label(R.id.text_sub))
        assertEquals("周五 12:00", card.label(R.id.text_badge))
        assertEquals("更新到第6话", row.cards().row(1).label(R.id.text_sub))

        val group: RadioGroup = row.findViewById(R.id.radio_group)

        fun choose(day: Int): List<String?>? {
            group.check(
                listOf(
                    R.id.button_radio_0,
                    R.id.button_radio_1,
                    R.id.button_radio_2,
                    R.id.button_radio_3,
                    R.id.button_radio_4,
                    R.id.button_radio_5,
                    R.id.button_radio_6,
                    R.id.button_radio_7
                )[day]
            )
            idle()
            val empty = row.findViewById<View>(R.id.image_empty).visibility == View.VISIBLE
            assertEquals(empty, row.cards().visibility != View.VISIBLE)
            return if (empty) null else row.titles()
        }
        assertEquals("a long day comes in parts", (20..39).map { "e$it" }, choose(2))
        assertEquals(listOf("e10"), choose(3))
        assertEquals(listOf("e13"), choose(6))
        assertEquals("not out yet", listOf("e13"), choose(7))
        assertEquals(listOf("e8", "e6", "e5"), choose(0))
        row.cards().row(1).performClick()
        idle()
        val opened = activity.supportFragmentManager.fragments.last() as SeriesDetailFragment
        assertEquals(6L, opened.arguments?.getLong("seasonId"))
        assertEquals(106L, opened.arguments?.getLong("episodeId"))
    }

    @Test
    fun pastDaysComeFromTheLastWeek() {
        val page = open(1)
        lanes(lane("first", series(1..1)))
        val days = (0..12).map {
            day(it % 7 + 1, it == 10, if (it == 8) "[]" else "[${episode(it + 1)}]")
        }
        answer(TIMELINE, json<GetTimeLineWrapper>("""{"code":0,"result":$days}"""))
        idle()
        val row = page.line(1)
        val group: RadioGroup = row.findViewById(R.id.radio_group)
        group.check(R.id.button_radio_1)
        idle()
        assertEquals(listOf("e8"), row.titles())
        group.check(R.id.button_radio_2)
        idle()
        assertEquals(View.VISIBLE, row.findViewById<View>(R.id.image_empty).visibility)
        group.check(R.id.button_radio_6)
        idle()
        assertEquals(listOf("e13"), row.titles())
    }

    @Test
    fun ignoresAShortTimeline() {
        val page = open(1)
        lanes(lane("first", series(1..1)))
        answer(TIMELINE, json<GetTimeLineWrapper>("""{"result":[${day(1, true, "[]")}]}"""))
        fail(TIMELINE, IOException())
        idle()
        assertEquals(listOf("first"), page.names())
        assertFalse(page.showsStatus())
    }

    @Test
    fun loadsAgainWhenAsked() {
        val anime = open(1)
        lanes(lane("l", series(1..1)))
        anime.followsEvents(LANES, "clickTab0", "signIn", "clickTopTab2")
        val sent = asked(LANES).size
        ScreenEvents.post("clickTopTab3")
        ScreenEvents.post("signOut")
        idle()
        assertEquals("nothing here belongs to an account", sent, asked(LANES).size)
        lanes(lane("followed", series(1..1), ""","style":"follow""""))
        anime.followsEvents(LANES, "signOut")
        val films = open(2)
        lanes(lane("l", series(1..1)))
        films.followsEvents(LANES, "clickTopTab3")
    }

    @Test
    fun theFocusComesBackToTheSeries() {
        val page = open(2)
        lanes(lane("a", series(1..6)), lane("b", series(11..16)))
        val card = page.line(1).cards().row(3)
        card.requestFocus()
        assertNotNull(page.list().focusedChild)
        card.performClick()
        idle()
        leave()
        idle()
        assertTrue(card.isFocused)
    }
}
