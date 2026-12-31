package com.xx.blbl.ui

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.series.CheckUserSeriesResult
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.model.series.FollowSeriesResult
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.platform.Look
import com.xx.blbl.playback.MediaHosts
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import com.xx.blbl.ui.playback.PlaybackFragment
import com.xx.blbl.ui.screen.ScreenEvents
import java.io.IOException
import java.net.ServerSocket
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DETAIL = "getVideoEpisodes"
private const val STATE = "checkSeriesUserState"

/** The page of one series. */
class SeriesDetailTest : ScreenTest() {
    @After
    fun resetTheme() {
        preferences.edit().remove("theme").commit()
    }

    private fun open(season: Long = 7) =
        show(SeriesDetailFragment().apply { arguments = bundleOf("seasonId" to season) })

    private fun episode(id: Int, more: String = "") =
        """{"id":$id,"aid":${id + 100},"cid":${id + 200},"bvid":"BV$id","title":"$id",
        "cover":"//c/$id","pub_time":5,"share_url":"u$id","long_title":"part $id",
        "show_title":"第${id}话 part $id"$more}"""

    private val episodes = """"episodes":[${(1..3).joinToString { episode(it) }}]"""

    private fun shown(more: String, page: SeriesDetailFragment = open()) = page.also {
        val body = """{"result":{"season_id":7,"season_title":"Season","title":"Title",
            "cover":"//cover","square_cover":"//square"$more}}"""
        answer(DETAIL, json<Base2Response<EpisodesDetailModel>>(body))
        idle()
    }

    private fun progress(episode: Int, seconds: Int) =
        ""","user_status":{"progress":{"last_ep_id":$episode,"last_ep_index":"$episode",
        "last_time":$seconds}}"""

    private fun SeriesDetailFragment.line(position: Int): View {
        list().scrollToPosition(position)
        idle()
        return checkNotNull(list().findViewHolderForAdapterPosition(position)).itemView
    }

    private fun View.cards(): RecyclerView = findViewById(R.id.recyclerView)

    private fun View.texts(id: Int) = cards().run {
        (0 until checkNotNull(adapter).itemCount).map { row(it).label(id) }
    }

    private fun View.label(id: Int) = findViewById<android.widget.TextView>(id)
        .takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    private val SeriesDetailFragment.play get() = line(0).findViewById<Button>(PLAY)
    private val SeriesDetailFragment.follow get() = line(0).findViewById<Button>(FOLLOW)

    private fun opened() = activity.supportFragmentManager.fragments.last()

    private fun played() = (opened() as PlaybackFragment).requireArguments().let {
        @Suppress("DEPRECATION")
        val video = it.getSerializable("model") as VideoModel
        listOf(video.aid, video.cid, video.bvid, video.title, video.pic) to it.getLong("progress")
    }

    /** The button that plays has the focus, so the servers are needed soon. */
    @Test
    fun connectsToTheMediaServersWhenItOpens() = ServerSocket(0).use { server ->
        server.soTimeout = 5000
        MediaHosts.remember(listOf("http://127.0.0.1:${server.localPort}/v"))
        open()
        val request = server.accept().getInputStream().bufferedReader().readLine()
        preferences.edit().remove("mediaHosts").commit()
        assertEquals("HEAD / HTTP/1.1", request)
    }

    @Test
    fun describesTheSeries() {
        val page = shown(
            ""","new_ep":{"desc":"全3话"},"rating":{"score":"9.7"},"evaluate":"About it",
            "stat":{"views":123456,"danmakus":20},$episodes"""
        )
        assertEquals(listOf(7L, 0L), asked(DETAIL).last().take(2))
        val head = page.line(0)
        assertEquals("Season", head.label(R.id.text_title))
        assertEquals("全3话 · 9.7分 · 12.3万次观看 · 20条弹幕", head.label(R.id.text_subtitle))
        assertEquals("About it", head.label(R.id.text_description))
        assertEquals(null, head.label(R.id.text_watch_info))
        assertEquals(text(R.string.start_watch), page.play.text)
        assertTrue(head.findViewById<View>(R.id.image_top).isShown)
        page.play.performClick()
        idle()
        assertEquals(listOf(101L, 201L, "BV1", "第1话 part 1", "//c/1") to 0L, played())
    }

    @Test
    fun aPlainThemeHasNoPictureOnTop() {
        preferences.edit().putInt("theme", 3).commit()
        val page = shown("")
        assertFalse(page.line(0).findViewById<View>(R.id.image_top).isShown)
        assertEquals("", page.line(0).label(R.id.text_subtitle))
        assertEquals(1, checkNotNull(page.list().adapter).itemCount)
        page.play.performClick()
        idle()
        assertTrue("there is nothing to play", page.isVisible)
    }

    @Test
    fun goesOnWhereTheAccountStopped() {
        val page = shown(",$episodes${progress(2, 605)}")
        assertEquals("上次观看到第2集 10:05", page.line(0).label(R.id.text_watch_info))
        assertEquals(text(R.string.continue_watch), page.play.text)
        page.play.performClick()
        idle()
        assertEquals(listOf(102L, 202L, "BV2", "第2话 part 2", "//c/2") to 605_000L, played())
    }

    /** The last one watched can be a trailer, which the list leaves out. */
    @Test
    fun startsWhenTheLastEpisodeIsNotListed() {
        val page = shown(",$episodes${progress(9, 60)}")
        assertEquals(null, page.line(0).label(R.id.text_watch_info))
        assertEquals(text(R.string.start_watch), page.play.text)
        page.play.performClick()
        idle()
        assertEquals(0L, played().second)
        assertEquals(101L, played().first[0])
    }

    @Test
    fun goesOnWithTheEpisodeAfterAFinishedOne() {
        val page = shown(",$episodes,\"user_status\":{}")
        ScreenEvents.post("playEpisode|2|-1000|2")
        idle()
        assertEquals("上次观看到第2集 已看完", page.line(0).label(R.id.text_watch_info))
        page.play.performClick()
        idle()
        assertEquals(103L, played().first[0])
        assertEquals(0L, played().second)
    }

    @Test
    fun followsWhatThePlayerShowed() {
        val page = shown(",$episodes,\"user_status\":{}")
        for (broken in listOf("playEpisode|3|65000", "playEpisode|x|65000|3", "other")) {
            ScreenEvents.post(broken)
            idle()
            assertEquals(null, page.line(0).label(R.id.text_watch_info))
        }
        ScreenEvents.post("playEpisode|3|3725000|3")
        idle()
        assertEquals("上次观看到第3集 62:05", page.line(0).label(R.id.text_watch_info))
        ScreenEvents.post("playEpisode|9|1000|clip")
        idle()
        assertEquals("a clip", "上次观看到第3集 62:05", page.line(0).label(R.id.text_watch_info))
        page.play.performClick()
        idle()
        assertEquals(3_725_000L, played().second)
    }

    @Test
    fun growsHeaderButtonsWhenFocused() {
        Look.reduceMotion = false
        Look.focus = Look.SHADOW
        val page = shown("")
        page.play.requestFocus()
        idle()
        assertTrue(page.play.scaleX > 1f)
        page.follow.requestFocus()
        idle()
        assertEquals(1f, page.play.scaleX, 0f)
        assertTrue(page.follow.scaleX > 1f)
    }

    private fun state(follow: Int) {
        answer(
            STATE,
            json<Base2Response<CheckUserSeriesResult>>("""{"result":{"follow":$follow}}""")
        )
        idle()
    }

    private fun followed(method: String, status: Int, toast: String) {
        answer(
            method,
            json<Base2Response<FollowSeriesResult>>(
                """{"result":{"status":$status,"toast":"$toast"}}"""
            )
        )
        idle()
    }

    @Test
    fun followsAndUnfollows() {
        val page = shown(",\"type\":1,$episodes")
        assertEquals(listOf(7L, null), asked(STATE).last().take(2))
        page.follow.performClick()
        assertEquals("the state is not known yet", null, lastToast())
        state(1)
        assertEquals(text(R.string.followed_animation), page.follow.text)
        page.follow.performClick()
        assertEquals(text(R.string.need_sign_in), lastToast())
        account.signedIn = true
        page.follow.performClick()
        page.follow.performClick()
        assertEquals(1, asked("cancelFollowSeries").size)
        assertEquals(7L, asked("cancelFollowSeries").last()[0])
        followed("cancelFollowSeries", 1, "未取消")
        assertEquals(text(R.string.followed_animation), page.follow.text)
        assertEquals("未取消", lastToast())
        page.follow.performClick()
        followed("cancelFollowSeries", 0, "已取消")
        assertEquals(text(R.string.follow_animation), page.follow.text)
        page.follow.performClick()
        followed("followSeries", 0, "没有成功")
        assertEquals(text(R.string.follow_animation), page.follow.text)
        page.follow.performClick()
        val refusal = """{"code":-403,"message":"访问权限不足"}"""
        answer("followSeries", json<Base2Response<FollowSeriesResult>>(refusal))
        idle()
        assertEquals("访问权限不足（-403）", lastToast())
        assertEquals(text(R.string.follow_animation), page.follow.text)
        page.follow.performClick()
        fail("followSeries", IOException())
        idle()
        assertEquals(text(R.string.no_connection), lastToast())
        page.follow.performClick()
        followed("followSeries", 1, "追番成功")
        assertEquals(text(R.string.followed_animation), page.follow.text)
        assertEquals(4, asked("followSeries").size)
    }

    @Test
    fun filmsAreFollowedInOtherWords() {
        val page = shown(",\"type\":2")
        state(0)
        assertEquals(text(R.string.follow_series), page.follow.text)
        state(1)
        assertEquals(text(R.string.followed_series), page.follow.text)
        fail(STATE, IOException())
        idle()
        assertEquals(text(R.string.followed_series), page.follow.text)
    }

    @Test
    fun listsTheEpisodesNewestFirst() {
        val badge = ""","badge":"会员","badge_info":{"text":"x","bg_color_night":"#FF0000"}"""
        val list = listOf(
            episode(1),
            episode(2, badge),
            episode(3, ""","badge":"预告"""").replace("part 3", "")
        )
        val page = shown(",\"episodes\":$list")
        val lane = page.line(1)
        assertEquals(text(R.string.episodes), lane.label(R.id.top_title))
        assertEquals(text(R.string.negative_sequence), lane.label(R.id.text_order))
        assertEquals(listOf("3", "2", "1"), lane.texts(R.id.text_position))
        assertEquals(listOf(null, "part 2", "part 1"), lane.texts(R.id.text_title))
        assertEquals(listOf(null, "会员", null), lane.texts(R.id.text_badge))
        lane.findViewById<View>(R.id.button_order).performClick()
        idle()
        assertEquals(text(R.string.positive_sequence), lane.label(R.id.text_order))
        assertEquals(listOf("1", "2", "3"), lane.texts(R.id.text_position))
        lane.cards().row(1).performClick()
        idle()
        val video = asked("getVideoDetail")
        assertEquals(listOf(102L, 202L, "BV2", "第2话 part 2", "//c/2") to 0L, played())
        assertTrue(video.size <= 1)
    }

    @Test
    fun longDescriptionCapsAtTwoLinesAndExpandsOnClick() {
        val long = (1..12).joinToString("\n") { "第${it}行剧情简介，很长的一段介绍。" }
        val jsonLong = long.replace("\n", "\\n")
        val page = shown(""","evaluate":"$jsonLong",$episodes""")
        val head = page.line(0)
        val description = head.findViewById<android.widget.TextView>(R.id.text_description)
        assertTrue(description.isFocusable && description.isClickable)
        assertEquals(2, description.maxLines)
        assertEquals(android.text.TextUtils.TruncateAt.END, description.ellipsize)
        description.performClick()
        idle()
        assertTrue("expanded maxLines ${description.maxLines}", description.maxLines > 2)
        assertEquals(long, description.text.toString())
        description.performClick()
        idle()
        assertEquals(2, description.maxLines)
        assertEquals(long, description.text.toString())
        description.performClick()
        idle()
        assertTrue(description.maxLines > 2)
        page.list().adapter?.notifyItemChanged(0)
        idle()
        val rebound = page.line(0).findViewById<android.widget.TextView>(R.id.text_description)
        assertEquals("rebind resets to collapsed", 2, rebound.maxLines)
    }

    @Test
    fun descriptionFocusHasPaddingAndKeepsAlignmentAndPosition() {
        val long = (1..12).joinToString("\n") { "第${it}行剧情简介，很长的一段介绍。" }
        val jsonLong = long.replace("\n", "\\n")
        val head = shown(""","evaluate":"$jsonLong",$episodes""").line(0)
        val title = head.findViewById<android.widget.TextView>(R.id.text_title)
        val desc = head.findViewById<android.widget.TextView>(R.id.text_description)
        val play = head.findViewById<View>(PLAY)
        val padX = head.resources.getDimensionPixelSize(R.dimen.px24)
        val padY = head.resources.getDimensionPixelSize(R.dimen.px16)
        assertEquals(padX, desc.paddingStart)
        assertEquals(padX, desc.paddingEnd)
        assertEquals(padY, desc.paddingTop)
        assertEquals(padY, desc.paddingBottom)
        assertEquals(title.left, desc.left + desc.paddingStart)
        assertEquals(title.width, desc.width - desc.paddingStart - desc.paddingEnd)

        fun rect(v: View) = android.graphics.Rect(v.left, v.top, v.right, v.bottom)
        play.requestFocus()
        idle()
        val onPlay = listOf(title, desc, play).map(::rect)
        assertTrue(desc.requestFocus())
        idle()
        val onDesc = listOf(title, desc, play).map(::rect)
        assertEquals(onPlay, onDesc)
    }

    @Test
    fun ellipsizedCheckTracksTwoLineEllipsisChanges() {
        val layout = org.mockito.Mockito.mock(android.text.Layout::class.java)
        org.mockito.Mockito.`when`(layout.lineCount).thenReturn(2)
        org.mockito.Mockito.`when`(layout.getEllipsisCount(1)).thenReturn(0)
        assertFalse(com.xx.blbl.ui.catalog.ellipsizedInTwoLines(layout))
        org.mockito.Mockito.`when`(layout.getEllipsisCount(1)).thenReturn(3)
        assertTrue(com.xx.blbl.ui.catalog.ellipsizedInTwoLines(layout))
        org.mockito.Mockito.`when`(layout.getEllipsisCount(1)).thenReturn(0)
        assertFalse(com.xx.blbl.ui.catalog.ellipsizedInTwoLines(layout))
    }

    private fun View.firstCard() = cards().run { getChildAdapterPosition(getChildAt(0)) }

    @Test
    fun watchInfoUsesBodyFontSize() {
        val head = shown(""",$episodes${progress(1, 60)}""").line(0)
        val watched = head.findViewById<android.widget.TextView>(R.id.text_watch_info)
        assertTrue(watched.isShown)
        assertEquals(head.resources.getDimension(R.dimen.px30), watched.textSize)
    }

    @Test
    fun laneOrderButtonStaysInsideSafeRightMargin() {
        val lane = shown(",$episodes").line(1)
        val order = lane.findViewById<View>(R.id.button_order)
        val label = lane.findViewById<View>(R.id.text_order)
        val title = lane.findViewById<View>(R.id.top_title)
        val loc = IntArray(2)
        order.getLocationOnScreen(loc)
        val orderLeft = loc[0]
        val gap = activity.window.decorView.width - (loc[0] + order.width)
        title.getLocationOnScreen(loc)
        val screenW = activity.window.decorView.width
        assertTrue(
            "SD order gap $gap left $orderLeft w ${order.width} screen $screenW",
            gap in 80..96
        )
        assertTrue("order overlaps title", orderLeft >= loc[0] + title.width)
        assertEquals(0, order.paddingEnd % 8)
        assertEquals(0, (label.layoutParams as ViewGroup.MarginLayoutParams).marginStart % 8)
    }

    @Test
    fun keepsItsPlaceInALongList() {
        val seasons = (1..30).joinToString { """{"season_id":$it,"title":"S$it"}""" }
        val page = shown(
            ""","episodes":[${(1..30).joinToString { episode(it) }}],"seasons":[$seasons]"""
        )
        for (position in 1..2) {
            page.line(position).cards().scrollToPosition(20)
            idle()
            val first = page.line(position).firstCard()
            assertTrue(first > 5)
            checkNotNull(page.list().adapter).notifyItemChanged(position, "again")
            idle()
            assertEquals(first, page.line(position).firstCard())
        }
        page.line(1).findViewById<View>(R.id.button_order).performClick()
        idle()
        assertEquals("the other order", 0, page.line(1).firstCard())
    }

    /** The next episode comes first, and the last one watched is below the button for it. */
    @Test
    fun startsAtTheLastEpisodeWatched() {
        val all = "\"episodes\":[${(1..30).joinToString { episode(it) }}]"
        val lane = shown(",$all${progress(12, 60)}").line(1)
        val layout = lane.cards().layoutManager as LinearLayoutManager
        assertEquals(30 - 13, layout.findFirstCompletelyVisibleItemPosition())
        for (newest in listOf("", progress(30, 60), progress(99, 60))) {
            assertEquals(0, shown(",$all$newest").line(1).firstCard())
        }
    }

    @Test
    fun listsExtrasAndOtherSeasons() {
        val link = "https://www.bilibili.com/bangumi/play/ep4"
        val clip = """{"id":4,"aid":5,"bvid":"BV5","cid":6,"title":"clip","cover":"//x",
            "long_title":"rest","show_title":"clip rest","share_url":"$link"}"""
        val seasons = (7..8).map {
            """{"season_id":$it,"season_title":"S$it","progress":"p","badge_info":{"text":"b"}}"""
        }
        val page = shown(
            ""","section":[{"title":"none","episodes":[]},
            {"title":"extras","episodes":[$clip,{"aid":6,"title":"upload"}]}],"seasons":$seasons"""
        )
        assertEquals(3, checkNotNull(page.list().adapter).itemCount)
        val extras = page.line(1)
        assertEquals("extras", extras.label(R.id.top_title))
        assertEquals(null, extras.findViewById<View>(R.id.button_order).takeIf { it.isShown })
        assertEquals(listOf("clip rest", "upload"), extras.texts(R.id.text_title))
        assertEquals(listOf(null, null), extras.texts(R.id.text_position))
        assertEquals(listOf(null, null), extras.texts(R.id.text_badge))
        val others = page.line(2)
        assertEquals("Title 相关系列", others.label(R.id.top_title))
        assertEquals(listOf("S7", "S8"), others.texts(R.id.textView))
        assertEquals(listOf("p", "p"), others.texts(R.id.text_sub))
        assertEquals(listOf("b", "b"), others.texts(R.id.text_badge))
        others.cards().row(0).performClick()
        assertEquals(text(R.string.series_already_open), lastToast())
        assertTrue(page.isVisible)
        others.cards().row(1).performClick()
        idle()
        val next = opened() as SeriesDetailFragment
        assertEquals(8L, next.arguments?.getLong("seasonId"))
        assertEquals("S8", next.arguments?.getString("title"))
        leave()
        page.line(1).cards().row(0).performClick()
        idle()
        assertEquals(listOf<Any?>(5L, 6L, "BV5", "clip rest", "//x"), played().first)
        @Suppress("DEPRECATION")
        val video = opened().requireArguments().getSerializable("model") as VideoModel
        assertEquals("the link says that it is an episode", link, video.redirect_url)
    }

    private fun leave() {
        activity.back()
        idle()
    }

    @Test
    fun saysWhatWentWrong() {
        val page = open()
        fail(DETAIL, IOException())
        idle()
        assertTrue(page.showsStatus())
        page.reloadContent()
        shown("", page)
        assertFalse(page.showsStatus())
        activity.back()
        idle()
        assertFalse(page.isAdded)
    }

    private companion object {
        val PLAY = R.id.button_continue_watch
        val FOLLOW = R.id.button_follow_series
    }
}
