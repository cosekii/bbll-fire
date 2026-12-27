package com.xx.blbl.ui.catalog

import android.view.View
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.ui.screen.TabScreenFragment

/** A ranking for each category. */
class CategoryFragment : TabScreenFragment() {
    override fun layoutResource() = R.layout.fragment_category

    override fun bindScreen(view: View) {
        view.findViewById<TabLayout>(R.id.tabLayout).setupWithViewPager(showCategories(view))
    }

    private fun showCategories(view: View) = showPages(
        view,
        0,
        Categories.all().map { (id, name) -> CategoryModel(id, getString(name)) }
    )

    override fun onMessageEvent(event: String) {
        if (event == Categories.CHANGED) view?.let(::showCategories)
    }
}
