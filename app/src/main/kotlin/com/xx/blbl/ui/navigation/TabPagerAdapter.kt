@file:Suppress("DEPRECATION")

package com.xx.blbl.ui.navigation

import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentStatePagerAdapter
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.model.live.LiveAreaCategoryParent
import com.xx.blbl.model.series.SeriesTypeEnum

/** The pages of a tab: 0 ranking, 1 home, 2 live, 3 the user's own lists. */
class TabPagerAdapter(private val manager: FragmentManager, private val kind: Int) :
    FragmentStatePagerAdapter(manager, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {
    /** A [CategoryModel] for each page, or a [LiveAreaCategoryParent] for live. */
    var pages = ArrayList<Any>()

    fun refreshPages() = notifyDataSetChanged()

    override fun getCount() = pages.size

    override fun getPageTitle(position: Int): CharSequence? =
        when (val page = pages.getOrNull(position)) {
            is CategoryModel -> page.name
            is LiveAreaCategoryParent -> page.name
            else -> ""
        }

    private fun create(name: String, arguments: Bundle? = null) = manager.fragmentFactory
        .instantiate(checkNotNull(javaClass.classLoader), "com.xx.blbl.ui.$name")
        .also { it.arguments = arguments }

    override fun getItem(position: Int): Fragment {
        val page = pages[position]
        val type = bundleOf("type" to if (position == 2) 1 else 2)
        return when (kind) {
            0 -> {
                val series = SeriesTypeEnum.entries.any { it.type == (page as CategoryModel).id }
                val name = if (series) "SeriesRankingFragment" else "RankingFragment"
                create("catalog.$name", bundleOf("model" to page))
            }

            1 -> when (position) {
                0 -> create("home.RecommendedVideosFragment")
                1 -> create("home.PopularVideosFragment")
                else -> create("home.SeriesLanesFragment", type)
            }

            2 -> when (position) {
                0 -> create("live.LiveRecommendationsFragment")
                else -> create("live.LiveCategoriesFragment", bundleOf("category" to page))
            }

            else -> when (position) {
                0 -> create("user.HistoryFragment")
                1 -> create("user.FavoriteFoldersFragment")
                4 -> create("user.WatchLaterFragment")
                5 -> create("user.SubscriptionsFragment")
                else -> create("user.FollowedSeriesFragment", type)
            }
        }
    }
}
