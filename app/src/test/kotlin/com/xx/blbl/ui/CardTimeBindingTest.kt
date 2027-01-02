package com.xx.blbl.ui

import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.xx.blbl.R
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.playback.AppTest
import com.xx.blbl.ui.card.VideoCard
import java.util.Calendar
import java.util.GregorianCalendar
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito
import org.mockito.Mockito.mockStatic
import org.robolectric.Robolectric

/** Card binding must not fetch a new calendar or date formatter on every bind. */
class CardTimeBindingTest : AppTest() {
    private val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
    private val activity get() = controller.get()
    private lateinit var parent: FrameLayout

    @Before
    fun openActivity() {
        activity.setTheme(R.style.Theme_Blbl_NoActionBar)
        controller.setup()
        parent = FrameLayout(activity)
    }

    @After
    fun closeActivity() {
        controller.destroy()
    }

    private fun VideoCard.byline() =
        itemView.findViewById<TextView>(R.id.textView_owner).text.toString()

    private fun VideoCard.durationText() =
        itemView.findViewById<TextView>(R.id.text_duration).text.toString()

    private fun expectedByline(video: VideoModel) = video.owner.let {
        if (it == null) {
            DisplayFormat.ago(video.pubdate)
        } else {
            DisplayFormat.byline(it.name, video.pubdate)
        }
    }

    @Test
    fun rebindingVideoCardsDoesNotFetchNewCalendars() {
        val now = System.currentTimeMillis() / 1000
        val fiveDaysAgo = now - 5 * 86_400
        val videos = listOf(
            video(1, more = ""","pubdate":$fiveDaysAgo,"duration":65,"owner":{"name":"甲"}"""),
            video(2, more = ""","pubdate":${now - 400 * 86_400},"duration":3609"""),
            video(3, more = ""","pubdate":${now - 7200},"duration":3600,"owner":{"name":"乙"}"""),
            video(4, more = ""","pubdate":${now - 30},"duration":0""")
        )
        // Warm up once; steady-state scrolling and rebinding must reuse what it created.
        for (item in videos) VideoCard(parent).bindText(item)
        val expected =
            videos.map { Triple(it, expectedByline(it), DisplayFormat.time(it.duration)) }

        mockStatic(Calendar::class.java, Mockito.CALLS_REAL_METHODS).use { calendars ->
            repeat(2) {
                for ((item, byline, duration) in expected) {
                    val card = VideoCard(parent)
                    card.bindText(item)
                    assertEquals(byline, card.byline())
                    assertEquals(duration, card.durationText())
                    card.bindText(item)
                    assertEquals(byline, card.byline())
                }
            }
            calendars.verifyNoInteractions()
        }
    }

    @Test
    fun relativeAndWatchedDatesKeepTheirFormatsWhenInterleaved() {
        val nowMillis = GregorianCalendar(2027, Calendar.JANUARY, 20, 12, 0).timeInMillis
        val now = nowMillis / 1000

        fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
            GregorianCalendar(year, month - 1, day, hour, minute).timeInMillis / 1000

        val relative = listOf(
            now - 30 to "刚刚",
            now - 60 to "1分钟前",
            now - 3600 to "1小时前",
            now - 3 * 86_400 to "3天前",
            at(2027, 1, 15, 12, 0) to "01-15",
            at(2026, 12, 15, 12, 0) to "2026-12-15"
        )
        val watched = listOf(
            at(2027, 1, 20, 8, 5) to "今天 08:05",
            at(2027, 1, 19, 18, 9) to "昨天 18:09",
            at(2027, 1, 18, 7, 3) to "前天 07:03",
            at(2027, 1, 2, 9, 8) to "01-02 09:08",
            at(2026, 12, 31, 23, 59) to "2026-12-31"
        )
        for ((seconds, _) in relative) DisplayFormat.relative(seconds, nowMillis)
        for ((seconds, _) in watched) DisplayFormat.watchedAt(seconds, nowMillis)

        mockStatic(Calendar::class.java, Mockito.CALLS_REAL_METHODS).use { calendars ->
            repeat(2) {
                for ((seconds, text) in relative) {
                    assertEquals(text, DisplayFormat.relative(seconds, nowMillis))
                }
                for ((seconds, text) in watched) {
                    assertEquals(text, DisplayFormat.watchedAt(seconds, nowMillis))
                }
            }
            calendars.verifyNoInteractions()
        }
        assertEquals("10:09", DisplayFormat.time(609))
        assertEquals("00:09", DisplayFormat.time(9))
        assertEquals("100:00:00", DisplayFormat.time(360_000))
    }
}
