package com.xx.blbl.ui.navigation

import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.view.ContextThemeWrapper
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentFactory
import androidx.fragment.app.FragmentManager
import com.xx.blbl.AppController
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.playback.AppTest
import com.xx.blbl.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/** Which page opens, and with what. */
class NavigationTest : AppTest() {
    private val main: MainActivity = mock(MainActivity::class.java)
    private val manager: FragmentManager = mock(FragmentManager::class.java)

    /** Views often wrap the activity to change the theme. */
    private val context: Context = ContextThemeWrapper(ContextWrapper(main), 0)

    @Before
    fun giveFragments() {
        `when`(manager.fragmentFactory).thenReturn(FragmentFactory())
        `when`(main.supportFragmentManager).thenReturn(manager)
        `when`(main.classLoader).thenReturn(javaClass.classLoader)
        // The Java version keeps the state of the first test.
        ScreenNavigator::class.java.declaredFields.filter { it.type == Lazy::class.java }.forEach {
            put(
                checkNotNull(it.apply { isAccessible = true }.get(null)),
                "_value",
                AppController.state()
            )
        }
    }

    @After
    fun reset() {
        AppController.state().showVideoDetails = false
    }

    private fun describe(page: Fragment) = page.javaClass.simpleName to contents(page.arguments)

    @Suppress("DEPRECATION")
    private fun contents(bundle: Bundle?) = bundle?.keySet()?.associateWith { bundle.get(it) }

    /** Name, arguments and tag of the page that [open] showed. */
    private fun opened(open: () -> Unit): Triple<String, Map<String, Any?>?, Any?> {
        val before = calls(main, "showScreen").size
        open()
        val (page, tag) = calls(main, "showScreen").drop(before).single()
        val (name, arguments) = describe(page as Fragment)
        return Triple(name, arguments, tag)
    }

    @Test
    fun opensAVideoOrItsDetails() {
        val video = video()
        val list = arrayListOf(video(2))
        val open = { ScreenNavigator.openVideo(context, video, true) }
        assertEquals(
            Triple("PlaybackFragment", mapOf("model" to video), "videoPlayer"),
            opened(open)
        )
        val both = mapOf("model" to video, "list" to list)
        val openList = { ScreenNavigator.openPlaylist(context, video, list, true) }
        assertEquals(Triple("PlaybackFragment", both, "videoPlayer"), opened(openList))
        AppController.state().showVideoDetails = true
        assertEquals(
            "VideoDetailFragment" to "videoDetail",
            opened(open).let { it.first to it.third }
        )
        assertEquals(Triple("VideoDetailFragment", both, "videoDetail"), opened(openList))
        val directly = opened { ScreenNavigator.openVideo(context, video, false) }
        assertEquals("PlaybackFragment", directly.first)
        val list2 = opened { ScreenNavigator.openPlaylist(context, video, list, false) }
        assertEquals("PlaybackFragment", list2.first)
    }

    private fun history(uri: String) = json<HistoryVideoModel>(
        """{"title":"t","uri":"$uri","progress":12,"history":{"oid":7,"bvid":"BV7","cid":70}}"""
    )

    @Test
    fun opensTheHistory() {
        val seen = history("https://www.bilibili.com/video/BV7")
        val (name, arguments, tag) = opened { ScreenNavigator.openHistoryVideo(context, seen) }
        assertEquals("PlaybackFragment" to "videoPlayer", name to tag)
        assertEquals(12_000L, arguments?.get("progress"))
        assertEquals("t", (arguments?.get("model") as VideoModel).title)
        val rest = opened { ScreenNavigator.openHistoryPlaylist(context, seen, arrayListOf(seen)) }
        assertEquals(1, (rest.second?.get("list") as List<*>).size)
        assertEquals(setOf("model", "list"), rest.second?.keys)
        AppController.state().showVideoDetails = true
        val details = opened { ScreenNavigator.openHistoryVideo(context, seen) }
        assertEquals("VideoDetailFragment" to setOf("model"), details.first to details.second?.keys)
        val live = opened {
            ScreenNavigator.openHistoryVideo(context, history("https://live.bilibili.com/6"))
        }
        assertEquals("PlaybackFragment", live.first)
        val broken = opened { ScreenNavigator.openHistoryVideo(context, history("nothing")) }
        assertEquals("VideoDetailFragment", broken.first)
        val none = opened { ScreenNavigator.openHistoryVideo(context, history("")) }
        assertEquals("VideoDetailFragment", none.first)
    }

    @Test
    fun opensTheSeriesOfTheHistory() {
        val season = history("https://www.bilibili.com/bangumi/play/ss33?from=1")
        val expected = Triple(
            "SeriesDetailFragment",
            mapOf("seasonId" to 33L, "title" to "t"),
            "seriesDetail"
        )
        assertEquals(expected, opened { ScreenNavigator.openHistoryVideo(context, season) })
        assertEquals(
            expected,
            opened { ScreenNavigator.openHistoryPlaylist(context, season, arrayListOf(season)) }
        )
        val odd = history("https://www.bilibili.com/bangumi/play/ssX")
        assertEquals(
            "PlaybackFragment",
            opened { ScreenNavigator.openHistoryVideo(context, odd) }.first
        )
    }

    @Test
    fun opensOtherPages() {
        val episode = opened { ScreenNavigator.openSeries(context, 3L, 9L, "s") }
        val seasonAndEpisode = mapOf("seasonId" to 3L, "episodeId" to 9L, "title" to "s")
        assertEquals(Triple("SeriesDetailFragment", seasonAndEpisode, "seriesDetail"), episode)
        val series = opened { ScreenNavigator.openSeries(context, 3L, null, "s") }
        assertEquals(setOf("seasonId", "title"), series.second?.keys)
        val people = opened { ScreenNavigator.openRelationships(1, context, "5") }
        val followers = mapOf("userId" to "5", "type" to 1)
        assertEquals(
            Triple("RelationshipListFragment", followers, "followingFollowerUser"),
            people
        )
        val space = opened { ScreenNavigator.openUserSpace(context, "5", "n", "a") }
        val user = mapOf("mid" to "5", "name" to "n", "avatar" to "a")
        assertEquals(Triple("UserSpaceFragment", user, "userSpace"), space)
        // A view that is no longer in the activity.
        ScreenNavigator.openUserSpace(app, "5", "n", "a")
        ScreenNavigator.openVideo(null, video(), true)
        ScreenNavigator.openSeries(app, 3L, null, "s")
        ScreenNavigator.openRelationships(1, app, "5")
        ScreenNavigator.openHistoryVideo(app, history(""))
        ScreenNavigator.openHistoryPlaylist(app, history(""), arrayListOf(history("")))
        ScreenNavigator.openPlaylist(app, video(), arrayListOf(video()), true)
        assertEquals(4, calls(main, "showScreen").size)
    }

    private fun pager(kind: Int, count: Int) = TabPagerAdapter(manager, kind).apply {
        repeat(count) { pages.add(json<CategoryModel>("""{"id":$it,"name":"c$it"}""")) }
    }

    @Test
    fun picksTheTabs() {
        val ranking = pager(0, 2)
        assertEquals(2 to "c1", ranking.count to ranking.getPageTitle(1).toString())
        assertEquals("", ranking.getPageTitle(2).toString())
        val category = mapOf("model" to ranking.pages[1])
        assertEquals("RankingFragment" to category, describe(ranking.getItem(1)))
        assertThrows(IndexOutOfBoundsException::class.java) { ranking.getItem(2) }
        val home = pager(1, 4)
        assertEquals(
            listOf(
                "RecommendedVideosFragment" to null,
                "PopularVideosFragment" to null,
                "SeriesLanesFragment" to mapOf("type" to 1),
                "SeriesLanesFragment" to mapOf("type" to 2)
            ),
            List(4) { describe(home.getItem(it)) }
        )
        val library = pager(3, 5)
        assertEquals(
            listOf(
                "HistoryFragment" to null,
                "FavoriteFoldersFragment" to null,
                "FollowedSeriesFragment" to mapOf("type" to 1),
                "FollowedSeriesFragment" to mapOf("type" to 2),
                "WatchLaterFragment" to null
            ),
            List(5) { describe(library.getItem(it)) }
        )
        val live = TabPagerAdapter(manager, 2)
        val area = json<LiveAreaCategoryParent>("""{"name":"area"}""")
        live.pages.add(area)
        live.pages.add(area)
        assertEquals("area", live.getPageTitle(1).toString())
        assertEquals("LiveRecommendationsFragment" to null, describe(live.getItem(0)))
        assertEquals(
            "LiveCategoriesFragment" to mapOf("category" to area),
            describe(live.getItem(1))
        )
    }
}
