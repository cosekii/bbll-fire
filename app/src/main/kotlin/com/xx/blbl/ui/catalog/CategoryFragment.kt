package com.xx.blbl.ui.catalog

import android.view.View
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.ui.screen.TabScreenFragment

/** The numbers under which the server ranks each category. */
private val ZONES = listOf(
    0 to R.string.allWeb,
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
    5 to R.string.entainment,
    1001 to R.string.film_and_television,
    177 to R.string.documentary,
    23 to R.string.movie,
    11 to R.string.series
)

/** A ranking for each category. */
class CategoryFragment : TabScreenFragment() {
    override fun layoutResource() = R.layout.fragment_category

    override fun bindScreen(view: View) {
        val pager =
            showPages(view, 0, ZONES.map { (id, name) -> CategoryModel(id, getString(name)) })
        view.findViewById<TabLayout>(R.id.tabLayout).setupWithViewPager(pager)
    }
}
