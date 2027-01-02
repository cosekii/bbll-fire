package com.xx.blbl.platform

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val MINUTE = 60
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR
private val CLOCK = Regex("\\d{1,6}(:\\d{1,2}){1,2}")
private val DAY_NAMES = listOf("今天", "昨天", "前天")

/** Writes counts, dates and durations the way Bilibili does. */
object DisplayFormat {
    private val lock = Any()
    private val calendar = Calendar.getInstance()
    private val formats = HashMap<String, SimpleDateFormat>()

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
        val pattern = synchronized(lock) {
            calendar.timeZone = TimeZone.getDefault()
            calendar.timeInMillis = millis
            val year = calendar[Calendar.YEAR]
            calendar.timeInMillis = nowMillis
            if (year == calendar[Calendar.YEAR]) thisYear else "yyyy-MM-dd"
        }
        return format(pattern, millis)
    }

    private fun format(pattern: String, millis: Long): String = synchronized(lock) {
        val format = formats[pattern] ?: SimpleDateFormat(pattern, Locale.CHINA).also {
            formats[pattern] = it
        }
        format.timeZone = TimeZone.getDefault()
        format.format(Date(millis))
    }

    /** "昨天 18:09": counted in calendar days, not in blocks of 24 hours. */
    fun watchedAt(seconds: Long, nowMillis: Long): String {
        val watched = seconds * 1000
        synchronized(lock) {
            calendar.timeZone = TimeZone.getDefault()
            calendar.timeInMillis = nowMillis
            calendar.set(
                calendar[Calendar.YEAR],
                calendar[Calendar.MONTH],
                calendar[Calendar.DAY_OF_MONTH],
                0,
                0,
                0
            )
            calendar[Calendar.MILLISECOND] = 0
            for (name in DAY_NAMES) {
                if (watched >= calendar.timeInMillis) return name + format(" HH:mm", watched)
                calendar.add(Calendar.DAY_OF_MONTH, -1)
            }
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
        val hours = seconds / HOUR
        val minutes = seconds % HOUR / MINUTE
        val secs = seconds % MINUTE
        val out = StringBuilder(8)
        if (hours > 0) {
            if (hours < 10) out.append('0')
            out.append(hours).append(':')
        }
        if (minutes < 10) out.append('0')
        out.append(minutes).append(':')
        if (secs < 10) out.append('0')
        return out.append(secs).toString()
    }
}
