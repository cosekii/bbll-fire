package com.xx.blbl.platform

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MINUTE = 60
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR
private val CLOCK = Regex("\\d{1,6}(:\\d{1,2}){1,2}")

/** Writes counts, dates and durations the way Bilibili does. */
object DisplayFormat {
    /** 123456 as 12.3万. */
    fun count(count: Long): String = when {
        count < 0 -> "—" // unknown
        count > 100_000_000 -> shorten(count, 10_000_000) + "亿"
        count > 10_000 -> shorten(count, 1000) + "万"
        else -> count.toString()
    }

    private fun shorten(count: Long, tenth: Long) =
        "${count / tenth / 10}.${count / tenth % 10}".removeSuffix(".0")

    fun ago(seconds: Long): String = relative(seconds, System.currentTimeMillis())

    /** "name · 3天前"; paid courses in the search results have no publication time. */
    fun byline(name: String?, seconds: Long): String? = when {
        seconds <= 0 -> name
        name.isNullOrEmpty() -> ago(seconds)
        else -> "$name · ${ago(seconds)}"
    }

    fun relative(seconds: Long, nowMillis: Long): String {
        val elapsed = nowMillis / 1000 - seconds
        return when {
            elapsed < MINUTE -> "刚刚"
            elapsed < HOUR -> "${elapsed / MINUTE}分钟前"
            elapsed < DAY -> "${elapsed / HOUR}小时前"
            elapsed < 4 * DAY -> "${elapsed / DAY}天前"
            else -> date(seconds * 1000, nowMillis, "MM-dd")
        }
    }

    private fun date(millis: Long, nowMillis: Long, thisYear: String): String {
        val same = calendar(millis)[Calendar.YEAR] == calendar(nowMillis)[Calendar.YEAR]
        return format(if (same) thisYear else "yyyy-MM-dd", millis)
    }

    private fun calendar(millis: Long) = Calendar.getInstance().apply { timeInMillis = millis }

    private fun format(pattern: String, millis: Long) =
        SimpleDateFormat(pattern, Locale.CHINA).format(Date(millis))

    /** "昨天 18:09": counted in calendar days, not in blocks of 24 hours. */
    fun watchedAt(seconds: Long, nowMillis: Long): String {
        val watched = seconds * 1000
        val day = calendar(nowMillis)
        day.set(day[Calendar.YEAR], day[Calendar.MONTH], day[Calendar.DAY_OF_MONTH], 0, 0, 0)
        day[Calendar.MILLISECOND] = 0
        for (name in listOf("今天", "昨天", "前天")) {
            if (watched >= day.timeInMillis) return name + format(" HH:mm", watched)
            day.add(Calendar.DAY_OF_MONTH, -1)
        }
        return date(watched, nowMillis, "MM-dd HH:mm")
    }

    /** Search sends "3:8" and "355:26"; other pages show 03:08 and 05:55:26. */
    fun duration(clock: String?): String? {
        if (clock == null || !CLOCK.matches(clock)) return clock
        return time(clock.split(":").fold(0L) { seconds, part -> seconds * 60 + part.toLong() })
    }

    /** 3609 seconds as 01:00:09. */
    fun time(seconds: Long): String {
        if (seconds <= 0) return "00:00"
        val parts = listOf(seconds / HOUR, seconds % HOUR / MINUTE, seconds % MINUTE)
        return parts.drop(if (seconds < HOUR) 1 else 0)
            .joinToString(":") { it.toString().padStart(2, '0') }
    }
}
