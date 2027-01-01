package com.xx.blbl.ui.search

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.R
import com.xx.blbl.platform.Toasts
import com.xx.blbl.platform.TvMotion
import java.util.Calendar

/** Picks a start and an end day for video search with direction keys, without typing. */
internal fun showSearchDateDialog(
    context: Context,
    current: Pair<Long, Long>?,
    onUse: (Pair<Long, Long>) -> Unit,
    onDismiss: () -> Unit
): AlertDialog {
    val start = current?.let { SearchDates.dayOf(it.first) }
        ?: Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -30) }
    val end = current?.let { SearchDates.dayOf(it.second) } ?: Calendar.getInstance()
    val view = LayoutInflater.from(context).inflate(R.layout.dialog_search_date_range, null)
    val sy = view.findViewById<TextView>(R.id.start_year)
    val sm = view.findViewById<TextView>(R.id.start_month)
    val sd = view.findViewById<TextView>(R.id.start_day)
    val ey = view.findViewById<TextView>(R.id.end_year)
    val em = view.findViewById<TextView>(R.id.end_month)
    val ed = view.findViewById<TextView>(R.id.end_day)

    fun refresh() {
        sy.text = context.getString(R.string.year_, start.get(Calendar.YEAR))
        sm.text = context.getString(R.string.month_, start.get(Calendar.MONTH) + 1)
        sd.text = context.getString(R.string.day_, start.get(Calendar.DAY_OF_MONTH))
        ey.text = context.getString(R.string.year_, end.get(Calendar.YEAR))
        em.text = context.getString(R.string.month_, end.get(Calendar.MONTH) + 1)
        ed.text = context.getString(R.string.day_, end.get(Calendar.DAY_OF_MONTH))
    }

    fun updateMonthDay(cal: Calendar, year: Int, monthZero: Int) {
        val day = cal.get(Calendar.DAY_OF_MONTH).coerceAtMost(SearchDates.daysIn(year, monthZero))
        cal.set(year, monthZero, day)
        refresh()
    }

    fun bind(cell: TextView, labels: () -> List<String>, checked: () -> Int, use: (Int) -> Unit) {
        cell.setOnClickListener {
            val options = labels()
            val picker = AlertDialog.Builder(context)
                .setSingleChoiceItems(
                    options.toTypedArray(),
                    checked().coerceIn(0, options.size - 1)
                ) { dialog, position ->
                    use(position)
                    dialog.dismiss()
                }
                .create()
            picker.setOnDismissListener { cell.requestFocusFromTouch() }
            picker.show()
        }
    }

    fun yearLabels() = (SearchDates.FIRST_YEAR..SearchDates.lastYear())
        .map { context.getString(R.string.year_, it) }

    fun monthLabels() = (1..12).map { context.getString(R.string.month_, it) }

    bind(sy, ::yearLabels, { start.get(Calendar.YEAR) - SearchDates.FIRST_YEAR }) { index ->
        updateMonthDay(start, SearchDates.FIRST_YEAR + index, start.get(Calendar.MONTH))
    }
    bind(sm, ::monthLabels, { start.get(Calendar.MONTH) }) { index ->
        updateMonthDay(start, start.get(Calendar.YEAR), index)
    }

    fun dayLabels(cal: Calendar) =
        (1..SearchDates.daysIn(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH)))
            .map { context.getString(R.string.day_, it) }

    bind(sd, { dayLabels(start) }, { start.get(Calendar.DAY_OF_MONTH) - 1 }) { index ->
        start.set(Calendar.DAY_OF_MONTH, index + 1)
        refresh()
    }
    bind(ey, ::yearLabels, { end.get(Calendar.YEAR) - SearchDates.FIRST_YEAR }) { index ->
        updateMonthDay(end, SearchDates.FIRST_YEAR + index, end.get(Calendar.MONTH))
    }
    bind(em, ::monthLabels, { end.get(Calendar.MONTH) }) { index ->
        updateMonthDay(end, end.get(Calendar.YEAR), index)
    }
    bind(ed, { dayLabels(end) }, { end.get(Calendar.DAY_OF_MONTH) - 1 }) { index ->
        end.set(Calendar.DAY_OF_MONTH, index + 1)
        refresh()
    }
    for (cell in listOf(sy, sm, sd, ey, em, ed)) {
        cell.onFocusChangeListener = View.OnFocusChangeListener { v, focused ->
            TvMotion.focus(v, focused)
        }
    }

    refresh()
    val dialog = AlertDialog.Builder(context)
        .setTitle(R.string.custom_date_title)
        .setView(view)
        .setNegativeButton(R.string.cancel, null)
        .setPositiveButton(R.string.confirm, null)
        .create()
    dialog.setOnDismissListener { onDismiss() }
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val begin = SearchDates.seconds(start, false)
            val endSeconds = SearchDates.seconds(end, true)
            if (begin > endSeconds) {
                Toasts.makeText(context, R.string.date_range_invalid, Toast.LENGTH_SHORT).show()
            } else {
                onUse(begin to endSeconds)
                dialog.dismiss()
            }
        }
    }
    dialog.show()
    sy.post { sy.requestFocusFromTouch() }
    return dialog
}
