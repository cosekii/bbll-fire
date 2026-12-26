@file:Suppress("DEPRECATION")

package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.ListDataModel
import com.xx.blbl.platform.ContinueWatching
import com.xx.blbl.ui.catalog.CategoryFragment
import com.xx.blbl.ui.catalog.RankingFragment
import com.xx.blbl.ui.home.HomeFragment
import com.xx.blbl.ui.home.PopularVideosFragment
import com.xx.blbl.ui.playback.PlaybackFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HOT = "getHotVideos"

/** The first page of the app and the page of rankings. */
class HomeTest : ScreenTest() {
    private val fragments get() = activity.supportFragmentManager.fragments
    private val home get() = fragments.first() as HomeFragment
    private val card: View get() = home.requireView().findViewById(R.id.tv_resume)

    private fun HomeFragment.pager(): ViewPager = requireView().findViewById(R.id.viewPager)

    private fun watch(id: Long, position: Long = 65_000) {
        val watched = json<VideoModel>(
            """{"aid":$id,"cid":7,"bvid":"BV1GJ411x7h$id","title":"video $id"}"""
        )
        ContinueWatching.save(watched, position, 600_000)
    }

    /** Fills the popular list that the app opens with. */
    private fun popular(): PopularVideosFragment {
        val page = home.childFragmentManager.fragments.filterIsInstance<PopularVideosFragment>()
            .single()
        val videos = (1..24).joinToString { """{"aid":$it,"bvid":"BV$it","title":"$it"}""" }
        answer(
            HOT,
            json<BaseResponse<ListDataModel<VideoModel>>>("""{"data":{"list":[$videos]}}""")
        )
        idle()
        return page
    }

    private fun RecyclerView.focused() = focusedChild?.let { getChildAdapterPosition(it) }

    private fun top(list: RecyclerView) = checkNotNull(list.getChildAt(0)).let {
        list.getChildAdapterPosition(it) to it.top
    }

    @Test
    fun opensOnThePageOfTheSettings() {
        assertEquals(listOf(1, 1), listOf(home.pager().currentItem, home.currentPage()))
        assertEquals(4, checkNotNull(home.pager().adapter).count)
        for ((saved, page) in listOf(0 to 0, 5 to 1)) {
            preferences.edit().putInt("defaultStartPage", saved).commit()
            assertEquals(page, show(HomeFragment()).currentPage())
        }
        preferences.edit().putString("defaultStartPage", "damaged").commit()
        assertEquals(1, show(HomeFragment()).currentPage())
        val chosen = HomeFragment()
        assertEquals(-1, chosen.currentPage())
        chosen.showPage(3)
        assertEquals(3, show(chosen).currentPage())
        chosen.showPage(2)
        assertEquals(2, chosen.currentPage())
    }

    @Test
    fun aPageAsksOnlyOnceItIsOpened() {
        val before = asked(HOT).size

        fun pages() = asked(HOT).drop(before).map { it[0] }
        val chosen = HomeFragment()
        chosen.showPage(0)
        show(chosen)
        idle()
        assertEquals(emptyList<Any?>(), pages())
        chosen.showPage(1)
        idle()
        assertEquals(listOf<Any?>(1), pages())
    }

    @Test
    fun theBarShowsThePage() {
        fun chosen(id: Int) = activity.tabBar.findViewById<View>(id).isSelected
        assertTrue(chosen(R.id.button_home_hot))
        home.pager().currentItem = 2
        idle()
        assertTrue(chosen(R.id.button_home_series))
        home.showPage(0)
        idle()
        assertTrue(chosen(R.id.button_home))
    }

    @Test
    fun offersTheLastVideo() {
        assertEquals(View.GONE, card.visibility)
        show(HomeFragment())
        watch(1)
        activity.back()
        idle()
        assertTrue(card.isShown)
        val label = card.findViewById<TextView>(R.id.tv_resume_label).text.toString()
        assertEquals("继续观看  01:05", label)
        val title = card.findViewById<TextView>(R.id.tv_resume_title).text.toString()
        assertEquals("video 1", title)
        assertEquals("继续观看：video 1，已播放 01:05", card.contentDescription)
        card.requestFocus()
        idle()
        assertTrue(card.scaleX > 1)
    }

    /** Playing the offered video and coming back leads to the offer, not to the list. */
    @Test
    fun returnsToTheOffer() {
        watch(1)
        val page = popular()
        page.list().row(2).requestFocus()
        show(HomeFragment())
        activity.back()
        idle()
        assertEquals(2, page.list().focused())
        card.performClick()
        idle()
        val player = fragments.last() as PlaybackFragment
        val video = player.requireArguments().getSerializable("model") as VideoModel
        assertEquals("video 1", video.title)
        activity.supportFragmentManager.popBackStackImmediate()
        idle()
        assertTrue(card.isFocused)
        // Once only.
        page.list().row(2).requestFocus()
        show(HomeFragment())
        activity.back()
        idle()
        assertEquals(2, page.list().focused())
    }

    @Test
    fun theOfferMayBeGone() {
        watch(1)
        show(HomeFragment())
        activity.back()
        idle()
        app.getSharedPreferences("continue_watching", 0).edit().clear().commit()
        card.performClick()
        idle()
        assertFalse(fragments.last() is PlaybackFragment)
        show(HomeFragment())
        activity.back()
        idle()
        assertEquals(View.GONE, card.visibility)
    }

    @Test
    fun comesBackToTheSamePlace() {
        val list = popular().list()
        list.row(13).requestFocus()
        idle()
        val place = top(list)
        assertNotEquals(0 to 0, place)
        show(HomeFragment())
        activity.back()
        idle()
        assertEquals(13, list.focused())
        assertEquals(place, top(list))
    }

    /** The first BACK leads to the top bar, the next one asks whether to leave. */
    @Test
    fun backLeadsToTheTop() {
        val list = popular().list()
        list.row(13).requestFocus()
        idle()
        assertTrue(home.handleBack())
        idle()
        assertTrue(activity.tabBar.hasFocus())
        assertEquals(0, top(list).first)
        assertFalse(home.handleBack())
        activity.back()
        assertEquals(text(R.string.app_exit), lastToast())
        assertFalse(activity.isFinishing)
        activity.back()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun ranksEveryCategory() {
        val page = show(CategoryFragment())
        val tabs = page.requireView().findViewById<TabLayout>(R.id.tabLayout)
        val pager = page.requireView().findViewById<ViewPager>(R.id.viewPager)
        assertEquals(19, tabs.tabCount)
        val names = listOf(0, 1, 18).map { tabs.getTabAt(it)?.text }
        assertEquals(listOf(R.string.allWeb, R.string.cartoon, R.string.series).map(::text), names)
        val seen = (0 until tabs.tabCount).map { position ->
            pager.currentItem = position
            idle(100)
            val ranking = pager.adapter?.instantiateItem(pager, position) as RankingFragment
            (ranking.requireArguments().getSerializable("model") as CategoryModel).id
        }
        val zones = listOf(0, 1005, 1003, 1004, 1008, 1010, 1012, 1018, 1013, 160) +
            listOf(1020, 1024, 1007, 1014, 5, 1001, 177, 23, 11)
        assertEquals(zones, seen)
        activity.back()
        idle()
        assertEquals(null, pager.adapter)
    }
}
