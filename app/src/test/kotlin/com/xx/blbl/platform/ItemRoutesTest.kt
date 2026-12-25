package com.xx.blbl.platform

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.model.ContinuationPlayEnum
import com.xx.blbl.model.lane.LaneItemModel
import com.xx.blbl.model.series.SeriesModel
import com.xx.blbl.model.video.HistoryVideoModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.channel.ChannelVideoModel
import com.xx.blbl.playback.AppTest
import com.xx.blbl.recovery.ItemRouterL
import com.xx.blbl.recovery.ItemRouterT
import com.xx.blbl.ui.adapter.CatalogAdapter
import com.xx.blbl.ui.adapter.DynamicFeedAdapter
import com.xx.blbl.ui.adapter.ItemClickCallback
import com.xx.blbl.ui.adapter.LaneItemAdapter
import com.xx.blbl.ui.adapter.PagedListAdapter
import com.xx.blbl.ui.adapter.PlayerOptionAdapter
import com.xx.blbl.ui.adapter.RelatedVideosAdapter
import com.xx.blbl.ui.adapter.VideoGridAdapter
import com.xx.blbl.ui.navigation.ScreenNavigator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.mockingDetails

/** Where a click on a card leads. */
class ItemRoutesTest : AppTest() {
    private val view = View(app)
    private val opened: MockedStatic<ScreenNavigator> = mockStatic(ScreenNavigator::class.java)

    @After
    fun close() {
        opened.close()
        AppController.state().continuationMode = 0
    }

    private fun <T : PagedListAdapter> T.with(vararg rows: Any) = apply { items.addAll(rows) }

    /** The screen that the click opened and what it got, without the context. */
    private fun ItemClickCallback.click(position: Int): List<Any?>? {
        opened.clearInvocations()
        onClick(view, position)
        val calls = mockingDetails(ScreenNavigator::class.java).invocations
        return calls.singleOrNull()?.let { call ->
            listOf(call.method.name) + call.arguments.filter { it !== view.context }
        }
    }

    @Test
    fun opensSeries() {
        val series = CatalogAdapter(0)
            .with(json<SeriesModel>("""{"season_id":4,"title":"s"}"""))
        assertEquals(listOf("openSeries", 4L, null, "s"), series.f10332f.click(0))
        assertEquals(null, series.f10332f.click(1))
        val lane = LaneItemAdapter(4)
        lane.f10345b.add(json<LaneItemModel>("""{"season_id":5,"title":"l"}"""))
        assertEquals(listOf("openSeries", 5L, null, "l"), ItemRouterT(lane, 26).click(0))
        series.f10333p.onFocusChange(view, 0, true)
        assertSame(view, series.lastFocusedItem)
    }

    @Test
    fun opensAVideoOrTheRestOfTheList() {
        val videos = List(3) { video(it + 1L) }
        val adapter = VideoGridAdapter(0).with(*videos.toTypedArray())
        assertEquals(listOf("openVideo", videos[0], true), adapter.f10335p.click(0))
        assertEquals(null, adapter.f10335p.click(3))
        AppController.state().continuationMode = ContinuationPlayEnum.CurrentList.order
        val rest = listOf("openPlaylist", videos[0], videos.drop(1), true)
        assertEquals(rest, adapter.f10335p.click(0))
        assertEquals(listOf("openVideo", videos[2], true), adapter.f10335p.click(2))
        adapter.f10336v.onFocusChange(view, 1, true)
        assertSame(view, adapter.lastFocusedItem)
    }

    @Test
    fun opensTheHistory() {
        val videos = List(2) { json<HistoryVideoModel>("""{"title":"$it"}""") }
        val adapter = VideoGridAdapter(1).with(*videos.toTypedArray())
        assertEquals(listOf("openHistoryVideo", videos[0]), adapter.f10335p.click(0))
        assertEquals(null, adapter.f10335p.click(2))
        AppController.state().continuationMode = ContinuationPlayEnum.CurrentList.order
        val rest = listOf("openHistoryPlaylist", videos[0], videos.drop(1))
        assertEquals(rest, adapter.f10335p.click(0))
        assertEquals(listOf("openHistoryVideo", videos[1]), adapter.f10335p.click(1))
        adapter.f10336v.onFocusChange(view, 1, true)
        assertSame(view, adapter.lastFocusedItem)
    }

    @Test
    fun opensAChannelVideo() {
        val channel = json<ChannelVideoModel>(
            """{"bvid":"BV17x411w7KC","name":"n","cover":"c","author_id":"5","author_name":"a"}"""
        )
        val adapter = CatalogAdapter(1).with(channel)
        val (screen, video, details) = checkNotNull(adapter.f10332f.click(0))
        assertEquals("openVideo" to true, screen to details)
        val seen = (video as VideoModel).run {
            listOf(aid, bvid, title, pic, owner?.mid, owner?.name)
        }
        assertEquals(listOf(170_001L, "BV17x411w7KC", "n", "c", "5", "a"), seen)
        assertEquals(null, adapter.f10332f.click(1))
    }

    @Test
    fun passesClicksOn() {
        val clicked = mutableListOf<Int>()
        val listener = ItemClickCallback { _, position -> clicked += position }
        val feed = DynamicFeedAdapter(1)
        val options = PlayerOptionAdapter()
        val related = RelatedVideosAdapter()
        val routes = listOf(ItemRouterL(feed, 27), options.f10349c, related.d)
        routes.forEach { it.onClick(view, 1) }
        assertEquals(1, feed.f10343c)
        feed.d = listener
        options.f10348b = listener
        related.f10351b = listener
        routes.forEachIndexed { index, route -> route.onClick(view, index) }
        assertEquals(listOf(0, 1, 2), clicked)
        assertThrows(IllegalStateException::class.java) { ItemRouterL(feed, 1).onClick(view, 0) }
        assertThrows(IllegalStateException::class.java) { ItemRouterT(feed, 1).onClick(view, 0) }
        assertThrows(IllegalStateException::class.java) {
            ItemRouterT(feed, 1).onFocusChange(view, 0, true)
        }
    }
}
