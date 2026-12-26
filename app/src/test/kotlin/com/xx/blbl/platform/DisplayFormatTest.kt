package com.xx.blbl.platform

import java.util.GregorianCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayFormatTest {
    private val now = at(2026, 6, 20, 12, 0)

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        GregorianCalendar(year, month - 1, day, hour, minute).timeInMillis

    @Test
    fun shortensCounts() {
        val counts = mapOf(
            -1L to "-1", 0L to "0", 10_000L to "10000", 10_001L to "1万", 15_000L to "1.5万",
            129_999L to "12.9万", 100_000_000L to "10000万", 100_000_001L to "1亿",
            250_000_000L to "2.5亿"
        )
        counts.forEach { (count, text) -> assertEquals(text, DisplayFormat.count(count)) }
    }

    @Test
    fun saysHowLongAgo() {
        fun ago(seconds: Long) = DisplayFormat.relative(now / 1000 - seconds, now)
        assertEquals("刚刚", ago(59))
        assertEquals("1分钟前", ago(60))
        assertEquals("59分钟前", ago(3599))
        assertEquals("23小时前", ago(86_399))
        assertEquals("3天前", ago(4 * 86_400 - 1))
        assertEquals("06-16", ago(4 * 86_400))
        assertEquals("2025-06-20", ago(365 * 86_400))
    }

    @Test
    fun leavesOutAMissingDate() {
        val recent = System.currentTimeMillis() / 1000
        assertEquals("刚刚", DisplayFormat.ago(recent))
        assertEquals("UP · 刚刚", DisplayFormat.byline("UP", recent))
        assertEquals("UP", DisplayFormat.byline("UP", 0))
    }

    @Test
    fun countsCalendarDays() {
        val cases = mapOf(
            at(2026, 1, 2, 0, 0) to "今天 00:00",
            at(2026, 1, 1, 18, 9) to "昨天 18:09",
            at(2025, 12, 31, 23, 59) to "前天 23:59",
            at(2025, 12, 30, 23, 59) to "2025-12-30"
        )
        cases.forEach { (watched, text) ->
            assertEquals(text, DisplayFormat.watchedAt(watched / 1000, at(2026, 1, 2, 5, 17)))
        }
        assertEquals("03-01 08:05", DisplayFormat.watchedAt(at(2026, 3, 1, 8, 5) / 1000, now))
    }

    @Test
    fun writesDurations() {
        assertEquals("00:00", DisplayFormat.time(-1))
        assertEquals("01:05", DisplayFormat.time(65))
        assertEquals("59:59", DisplayFormat.time(3599))
        assertEquals("01:00:00", DisplayFormat.time(3600))
        assertEquals("01:00:09", DisplayFormat.time(3609))
        assertEquals("100:00:00", DisplayFormat.time(360_000))
        assertEquals("03:08", DisplayFormat.duration("3:8"))
        assertEquals("05:55:26", DisplayFormat.duration("355:26"))
        assertEquals("01:02:03", DisplayFormat.duration("1:2:3"))
        assertEquals("直播", DisplayFormat.duration("直播"))
        assertEquals("", DisplayFormat.duration(""))
        assertNull(DisplayFormat.duration(null))
    }

    @Test
    fun convertsVideoNumbers() {
        val pairs = mapOf(
            2L to "BV1xx411c7mD",
            170_001L to "BV17x411w7KC",
            2_251_799_813_685_247L to null
        )
        pairs.forEach { (aid, bvid) ->
            val shown = VideoIdConverter.toBvid(aid)
            if (bvid != null) assertEquals(bvid, shown)
            assertEquals(aid, VideoIdConverter.toAid(shown))
        }
    }
}
