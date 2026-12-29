package com.xx.blbl.ui

import android.view.View
import android.widget.ProgressBar
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.GetAllSeriesWrapper
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.network.response.RecommendListDataModel
import com.xx.blbl.network.response.WeekModel
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.ui.catalog.RankingFragment
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.catalog.SeriesRankingFragment
import com.xx.blbl.ui.home.PopularVideosFragment
import com.xx.blbl.ui.home.RecommendedVideosFragment
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.ScreenEvents
import com.xx.blbl.ui.user.HistoryFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.mockingDetails

private const val HOT = "getHotVideos"
private const val RECOMMENDED = "getRecommendVideos"
private const val HISTORY = "getHistory"
private const val RANKING = "getRanking"
private const val FILMS = "getSeriesRanking"

/** The cards of videos, and the recommended, popular and ranked ones. */
class VideoListsTest : ListTest() {
    private fun hot(vararg videos: VideoModel) = BaseResponse<ListDataModel<VideoModel>>().apply {
        data = json<ListDataModel<VideoModel>>("{}").apply { list = arrayListOf(*videos) }
    }

    private fun hot(ids: Iterable<Int>) = hot(*ids.map { video(it.toLong()) }.toTypedArray())

    private fun recommended(
        videos: List<String>
    ): BaseResponse<RecommendListDataModel<VideoModel>> =
        json("""{"code":0,"data":{"item":$videos}}""")

    @Test
    fun aCardTellsWhatTheVideoIs() {
        val page = show(PopularVideosFragment())
        val more = ""","duration":83,"pubdate":1000,"owner":{"name":"up"},
            "stat":{"view":12345,"danmaku":6}"""
        val episode = ""","bangumi":{"long_title":"episode","cover":"c"}"""
        answer(HOT, hot(video(1, more = more), video(2, more = episode)))
        idle()
        val card = page.list().row(0)
        val byline = DisplayFormat.byline("up", 1000)
        assertEquals(
            listOf("video 1", byline, DisplayFormat.count(12345), "6", "01:23"),
            card.texts()
        )
        assertEquals(listOf(true), card.shown(R.id.image_avatar))
        val other = page.list().row(1)
        val nobody = listOf("episode", DisplayFormat.ago(0), "—", "—", DisplayFormat.time(0))
        assertEquals(nobody, other.texts())
        assertEquals(listOf(false), other.shown(R.id.image_avatar))
    }

    @Test
    fun aWatchedCardTellsHowFar() = signedIn {
        val page = show(HistoryFragment())
        val far = ""","duration":120,"progress":30"""
        val whole = ""","duration":120,"progress":-1"""
        answer(
            HISTORY,
            watched(
                listOf(
                    entry(3, far),
                    entry(2, whole),
                    entry(1, ""","badge":"live now"""", business = "live"),
                    """{"title":"video 0"}"""
                )
            )
        )
        idle()
        val card = page.list().row(0)
        val time = DisplayFormat.watchedAt(3, System.currentTimeMillis())
        assertEquals(listOf("video 3", time, null, null, "00:30/02:00"), card.texts())
        val icons = intArrayOf(R.id.image_avatar, R.id.icon_play_count, R.id.icon_danmaku)
        assertEquals(listOf(false, false, false), card.shown(*icons))
        val bar = card.findViewById<ProgressBar>(R.id.progressBar)
        assertEquals(listOf(View.VISIBLE, 30, 120), listOf(bar.visibility, bar.progress, bar.max))
        val finished = page.list().row(1)
        assertEquals(text(R.string.watched), finished.label(R.id.text_duration))
        assertEquals(120, finished.findViewById<ProgressBar>(R.id.progressBar).progress)
        assertEquals("live now", page.list().row(2).label(R.id.text_duration))
        assertEquals("00:00/00:00", page.list().row(3).label(R.id.text_duration))
    }

    /** What a click on row [position] opened, without the context. */
    private fun PagedListFragment<*>.open(position: Int): List<Any?> {
        val row = list().row(position)
        return mockStatic(ScreenNavigator::class.java).use {
            row.performClick()
            val call = mockingDetails(ScreenNavigator::class.java).invocations.single()
            listOf(call.method.name) + call.arguments.filter { it !== row.context }
        }
    }

    @Test
    fun opensAVideoAndMaybeTheRest() = signedIn {
        val page = show(PopularVideosFragment())
        answer(HOT, hot(1..3))
        idle()
        val (first, second, third) = page.rows
        assertEquals(listOf("openVideo", first, true), page.open(0))
        account.continuationMode = ContinuationPlayEnum.CurrentList.order
        assertEquals(listOf("openPlaylist", first, listOf(second, third), true), page.open(0))
        assertEquals(listOf("openVideo", third, true), page.open(2))
        val history = show(HistoryFragment())
        answer(HISTORY, watched(listOf(entry(2), entry(1))))
        idle()
        val (last, before) = history.rows
        assertEquals(listOf("openHistoryPlaylist", last, listOf(before)), history.open(0))
        assertEquals(listOf("openHistoryVideo", before), history.open(1))
        account.continuationMode = 0
        assertEquals(listOf("openHistoryVideo", last), history.open(0))
    }

    @Test
    fun aRefreshKeepsTheFocusOnTheSameVideo() {
        val page = show(PopularVideosFragment())
        answer(HOT, hot(1..12))
        idle()
        page.list().row(5).requestFocus()
        assertEquals("6", page.focused())
        page.refresh()
        answer(HOT, hot(listOf(20, 21, 6, 6, 1)))
        page.shows(20, 21, 6, 6, 1)
        idle()
        assertEquals("6", page.focused())
        assertEquals(2, page.list().run { getChildAdapterPosition(focusedChild) })
        // The video is gone: the card in its place takes the focus.
        page.refresh()
        answer(HOT, hot(listOf(30, 31, 32, 33)))
        page.shows(30, 31, 32, 33)
        idle()
        assertEquals("32", page.focused())
        ScreenEvents.post("keyMenuPress")
        idle()
        answer(HOT, hot(listOf(40, 32)))
        page.shows(40, 32)
        idle()
        assertEquals("from the top", "40", page.focused())
    }

    @Test
    fun aRefreshShowsWhatChanged() {
        val page = show(PopularVideosFragment())

        fun counted(views: Int, picture: String) =
            video(1, more = ""","pic":"$picture","stat":{"view":$views}""")
        answer(HOT, hot(counted(1, "a"), video(2)))
        idle()
        for ((views, picture) in listOf(2 to "a", 3 to "b")) {
            page.refresh()
            answer(HOT, hot(counted(views, picture), video(2)))
            waitFor("$views views") {
                page.list().row(0).label(R.id.text_play_count) == "$views"
            }
        }
    }

    /** Only the newest list may show, also when the worker still compares an older one. */
    @Test
    fun theLastOfTwoAnswersStays() {
        val page = show(PopularVideosFragment())
        answer(HOT, hot(1..3))
        idle()
        val adapter = checkNotNull(page.listAdapter)
        adapter.replaceItems(listOf(video(8)))
        adapter.replaceItems(listOf(video(9)))
        adapter.appendItems(listOf(video(10)))
        page.shows(9, 10)
        adapter.replaceItems(listOf(video(11)))
        adapter.items.removeAt(0)
        page.shows(11)
    }

    @Test
    fun returnsToThePlaceInTheList() {
        val page = show(PopularVideosFragment())
        answer(HOT, hot(1..24))
        idle()
        page.list().row(17).requestFocus()
        idle()
        val layout = checkNotNull(page.listLayout)
        val place = checkNotNull(page.listAdapter).captureViewportState(layout)
        val first = layout.findFirstVisibleItemPosition()
        assertTrue(first > 0)
        val other = show(PopularVideosFragment())
        leave()
        idle()
        assertFalse(other.isAdded)
        assertEquals("18", page.focused())
        page.returnToTopNavigation()
        idle()
        assertEquals(0, layout.findFirstVisibleItemPosition())
        checkNotNull(page.listAdapter).restoreViewportState(place, layout)
        idle()
        assertEquals(first, layout.findFirstVisibleItemPosition())
    }

    @Test
    fun aSlowCacheDoesNotReplaceTheAnswer() {
        val cache = account.cache
        cache.write("hotCacheList", arrayListOf(video(7)))
        val page = show(PopularVideosFragment())
        page.shows(7)
        answer(HOT, hot(1..2))
        page.shows(1, 2)
        page.renderCachedData(arrayListOf(video(7)))
        assertEquals(listOf("1", "2"), page.titles())
        page.reloadContent()
        answer(HOT, hot())
        page.shows()
        page.renderCachedData(arrayListOf(video(7)))
        assertEquals(emptyList<String>(), page.titles())
        page.renderCachedData("damaged")
    }

    @Test
    fun recommendsOnlyWhatCanPlay() = signedIn {
        val page = show(RecommendedVideosFragment())
        assertTrue(page.hasMore())
        assertEquals(listOf(1, 24), asked(RECOMMENDED).last().take(2))
        val advertisement = """{"title":"ad"}"""
        val untitled = """{"bvid":"BV9"}"""
        answer(RECOMMENDED, recommended((1..22).map(::plain) + advertisement + untitled))
        idle()
        assertEquals((1..22).map { "$it" }, page.titles())
        assertTrue("a full answer, although two were dropped", page.hasMore())
        waitFor("saves them") {
            (account.cache.read("recommendCacheList") as? List<*>).orEmpty().size >= 22
        }
        page.list().scrollToPosition(21)
        idle()
        assertEquals(2, asked(RECOMMENDED).last()[0])
        answer(RECOMMENDED, recommended(listOf(advertisement)))
        idle()
        assertEquals(22, page.titles().size)
        page.refresh()
        answer(RECOMMENDED, recommended(listOf(untitled)))
        page.shows()
        assertTrue(page.showsStatus())
        fail(RECOMMENDED, IOException())
        idle()
        assertNull("the page says it", lastToast())
    }

    @Test
    fun recommendationsFollowTheAccount() {
        val page = show(RecommendedVideosFragment())
        assertFalse(page.hasMore())
        val before = asked(RECOMMENDED).size
        account.signedIn = true
        ScreenEvents.post("updateUserInfo")
        idle()
        assertTrue(page.hasMore())
        assertEquals("nothing is shown yet", before + 1, asked(RECOMMENDED).size)
        answer(RECOMMENDED, recommended((1..24).map(::plain)))
        idle()
        ScreenEvents.post("updateUserInfo")
        idle()
        assertEquals(before + 1, asked(RECOMMENDED).size)
        for (event in listOf("signIn", "clickTab0", "clickTopTab0", "keyMenuPress")) {
            val sent = asked(RECOMMENDED).size
            ScreenEvents.post(event)
            idle()
            assertEquals(event, sent + 1, asked(RECOMMENDED).size)
        }
    }

    @Test
    fun asksEarlierWhileMovingDown() {
        val page = show(PopularVideosFragment())

        fun lastPage() = asked(HOT).last()[0]
        answer(HOT, hot(1..40))
        idle()
        assertEquals("nothing moves", 1, lastPage())
        page.list().scrollBy(0, 1)
        idle()
        assertEquals("long before the end", 2, lastPage())
        fail(HOT, IOException())
        idle()
        val sent = asked(HOT).size
        page.list().scrollBy(0, 1)
        idle()
        assertEquals("not at every row after a failure", sent, asked(HOT).size)
        page.list().scrollToPosition(39)
        idle()
        assertEquals("again at the end", sent + 1, asked(HOT).size)
    }

    @Test
    fun popularFollowsEvents() {
        val page = show(PopularVideosFragment())
        answer(HOT, hot(1..23))
        idle()
        page.followsEvents(HOT, "clickTab0", "clickTopTab1", "keyMenuPress")
        fail(HOT, IOException())
        idle()
        assertTrue("the list stays, so a message says it", lastToast().orEmpty().isNotEmpty())
        assertFalse(page.showsStatus())
    }

    @Test
    fun ranksOneCategory() {
        val page = RankingFragment()
        page.arguments = bundleOf("model" to CategoryModel(1005, "name"))
        show(page)
        assertEquals(1005, asked(RANKING).last()[0])
        assertFalse(page.hasMore())
        fail(RANKING, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        answer(RANKING, hot(1..100))
        idle()
        assertEquals(100, page.titles().size)
        assertFalse(page.hasMore())
        waitFor("saves the list") { account.cache.read("categoryCacheList1005") != null }
        page.followsEvents(RANKING, "clickTab1")
        answer(RANKING, hot())
        idle()
        assertTrue(page.showsStatus())
    }

    private fun picks(id: Int) = RankingFragment().also {
        it.arguments = bundleOf("model" to CategoryModel(id, "name"))
        show(it)
    }

    private fun weeks(data: String) {
        answer("getWeeks", json<BaseResponse<ListDataModel<WeekModel>>>(data))
        idle()
    }

    @Test
    fun goesBackWeekByWeek() {
        val page = picks(-1)
        weeks("""{"data":{"list":[{"number":2},{"number":1}]}}""")
        assertEquals(2, asked("getWeek").last()[0])
        answer("getWeek", hot(1..50))
        idle()
        assertTrue(page.hasMore())
        page.list().scrollToPosition(49)
        idle()
        assertEquals(1, asked("getWeek").last()[0])
        answer("getWeek", hot(51..60))
        idle()
        assertEquals((1..60).map { "$it" }, page.titles())
        assertFalse("this was the first week", page.hasMore())
        assertEquals(0, asked(RANKING).size)
    }

    @Test
    fun saysWhyThereAreNoWeeks() {
        val page = picks(-1)
        fail("getWeeks", IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        weeks("""{"code":-352,"message":"-352"}""")
        assertTrue("-352" in page.requireView().label(R.id.text_error).orEmpty())
        page.reloadContent()
        weeks("""{"data":{"list":[]}}""")
        assertTrue(page.showsStatus())
        assertEquals(0, asked("getWeek").size)
    }

    @Test
    fun showsWhatEveryNewcomerShouldSee() {
        val page = picks(-2)
        answer("getPrecious", hot(1..98))
        idle()
        assertEquals(98, page.titles().size)
        assertFalse(page.hasMore())
    }

    @Test
    fun ranksTheFilms() {
        val page = SeriesRankingFragment()
        page.arguments = bundleOf("model" to CategoryModel(2, "name"))
        show(page)
        assertEquals(2, asked(FILMS).last()[0])
        val films = (1..100).map { """{"season_id":$it,"title":"s$it","desc":"line"}""" }
        answer(FILMS, json<BaseResponse<GetAllSeriesWrapper>>("""{"data":{"list":$films}}"""))
        idle()
        assertEquals(100, page.listAdapter?.items?.size)
        waitFor("saves the list") { account.cache.read("seriesRankingCacheList2") != null }
        page.followsEvents(FILMS, "clickTab1")
        checkNotNull(page.recyclerView?.findViewHolderForAdapterPosition(2)).itemView.performClick()
        idle()
        val opened = activity.supportFragmentManager.fragments.last() as SeriesDetailFragment
        assertEquals(3L, opened.requireArguments().getLong("seasonId"))
    }

    @Test
    fun aRankingNeedsItsCategory() {
        show(RankingFragment())
        assertEquals(0, asked(RANKING).size)
        show(SeriesRankingFragment())
        assertEquals(0, asked(FILMS).size)
    }
}
