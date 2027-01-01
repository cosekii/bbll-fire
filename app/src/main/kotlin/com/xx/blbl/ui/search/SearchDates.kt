package com.xx.blbl.ui.search

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Publish time bounds of a chosen date range, in the TV's local time zone. */
internal object SearchDates {
    const val FIRST_YEAR = 2009

    fun lastYear() = Calendar.getInstance().get(Calendar.YEAR)

    fun seconds(day: Calendar, endOfDay: Boolean): Long {
        val at = day.clone() as Calendar
        at.set(Calendar.HOUR_OF_DAY, if (endOfDay) 23 else 0)
        at.set(Calendar.MINUTE, if (endOfDay) 59 else 0)
        at.set(Calendar.SECOND, if (endOfDay) 59 else 0)
        at.set(Calendar.MILLISECOND, 0)
        return at.timeInMillis / 1000
    }

    fun daysIn(year: Int, monthZero: Int): Int = Calendar.getInstance()
        .apply {
            clear()
            set(year, monthZero, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)

    fun dayOf(seconds: Long): Calendar =
        Calendar.getInstance().apply { timeInMillis = seconds * 1000 }

    fun label(range: Pair<Long, Long>): String {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val first = format.format(Date(range.first * 1000))
        val last = format.format(Date(range.second * 1000))
        return "$first~$last"
    }
}
