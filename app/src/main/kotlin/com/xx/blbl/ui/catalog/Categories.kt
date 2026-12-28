package com.xx.blbl.ui.catalog

import androidx.core.content.edit
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.series.SeriesTypeEnum
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.screen.ScreenEvents

/** Lists that the editors of Bilibili pick. The app made up these numbers. */
internal const val WEEKLY = -1
internal const val PRECIOUS = -2

/** The numbers under which the server ranks each category. */
// Films and series have a ranking of their own, by the number of SeriesTypeEnum.
private val ZONES = listOf(
    0 to R.string.allWeb,
    WEEKLY to R.string.weekly,
    PRECIOUS to R.string.precious,
    1005 to R.string.cartoon,
    1003 to R.string.music,
    1004 to R.string.dance,
    1008 to R.string.game,
    1010 to R.string.knowledge,
    1012 to R.string.science,
    1018 to R.string.sport,
    1013 to R.string.auto,
    160 to R.string.lifestyle,
    1020 to R.string.food,
    1024 to R.string.pet,
    1007 to R.string.kichiku,
    1014 to R.string.fashion,
    1002 to R.string.entainment,
    1001 to R.string.film_and_television,
    SeriesTypeEnum.Documentary.type to R.string.documentary,
    SeriesTypeEnum.Movie.type to R.string.movie,
    SeriesTypeEnum.Drama.type to R.string.series
)

/** The categories in the order that the user chose. The others follow in the usual order. */
internal object Categories {
    const val CHANGED = "categoryOrder"
    private val prefs get() = Look.prefs(AppController.instance())

    /** The numbers of those put first. */
    private var first: List<String>
        get() = prefs.getString(CHANGED, "").orEmpty().split(',').filter { it.isNotEmpty() }
        set(value) {
            prefs.edit { putString(CHANGED, value.joinToString(",")) }
            ScreenEvents.post(CHANGED)
        }

    val changed get() = first.isNotEmpty()

    /** The number and the name of each. */
    fun all(): List<Pair<Int, Int>> {
        val first = first
        return ZONES.sortedBy { (id, _) ->
            first.indexOf("$id").takeIf { it >= 0 } ?: first.size
        }
    }

    fun putFirst(id: Int) {
        first = listOf("$id") + (first - "$id")
    }

    fun reset() {
        first = emptyList()
    }
}
