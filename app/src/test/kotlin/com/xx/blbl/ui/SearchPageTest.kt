package com.xx.blbl.ui

import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.xx.blbl.R
import com.xx.blbl.model.search.SearchAllResponseData
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.HotWordWrapper
import com.xx.blbl.network.response.SearchResponseWrapper
import com.xx.blbl.network.response.SearchSuggestWrapper

const val ALL = "searchAll"
const val KIND = "searchByTypeWbi"
const val SUGGEST = "getSearchSuggest"
private const val RECENT = "recentSearch"

/** What the tests of both search pages share. */
abstract class SearchPageTest : ListTest() {
    protected val opened: Fragment get() = activity.supportFragmentManager.fragments.last()

    protected fun <T : View> Fragment.view(id: Int): T = requireView().findViewById(id)

    protected fun Fragment.sees(id: Int) = view<View>(id).visibility == View.VISIBLE

    protected fun Fragment.words(id: Int): List<String?> {
        val list: RecyclerView = view(id)
        return List(checkNotNull(list.adapter).itemCount) { list.row(it).label(R.id.text_title) }
    }

    protected fun Fragment.tabs(): List<String> {
        val tabs: TabLayout = view(R.id.tab_search_result)
        return List(tabs.tabCount) { "${tabs.getTabAt(it)?.text}" }
    }

    protected fun Fragment.choose(tab: Int) {
        view<TabLayout>(R.id.tab_search_result).getTabAt(tab)?.select()
        idle()
    }

    /** What the open tab shows. */
    protected fun Fragment.results(): View {
        val pager: ViewPager2 = view(R.id.view_pager_result)
        val pages = pager.getChildAt(0) as RecyclerView
        return checkNotNull(pages.findViewHolderForAdapterPosition(pager.currentItem)).itemView
    }

    protected fun Fragment.found(): RecyclerView = results().findViewById(R.id.recyclerView)

    protected fun Fragment.titles() = List(checkNotNull(found().adapter).itemCount) {
        found().row(it).label(R.id.textView)
    }

    protected fun Fragment.status() = results().findViewById<TextView>(R.id.search_result_status)

    protected fun item(id: Int, more: String = "") =
        """{"aid":$id,"bvid":"BV$id","title":"<em>v</em>$id"$more}"""

    protected fun items(ids: Iterable<Int>) = ids.map { item(it) }

    protected fun answerAll(vararg kinds: Pair<String, List<String>>) {
        val counts = kinds.joinToString { """"${it.first}":{"numResults":${it.second.size}}""" }
        val lists = kinds.map { """{"result_type":"${it.first}","data":${it.second}}""" }
        val data = """{"data":{"pageinfo":{$counts},"result":$lists}}"""
        answer(ALL, json<BaseResponse<SearchAllResponseData>>(data))
        idle()
    }

    protected fun answerKind(items: List<String>, pages: Int = 0) {
        val data = """{"data":{"numPages":$pages,"result":$items}}"""
        answer(KIND, json<BaseResponse<SearchResponseWrapper>>(data))
        idle()
    }

    protected fun sent(request: String) = asked(request).last().dropLast(1)

    protected fun suggest(vararg names: String) {
        val tags = names.map { """{"value":"$it","name":"<b>${it.take(1)}</b>${it.drop(1)}"}""" }
        val data = """{"result":{"tag":$tags}}"""
        answer(SUGGEST, json<Base2Response<SearchSuggestWrapper>>(data))
        idle()
    }

    protected fun hotWords() {
        val words = (1..3).map {
            """{"pos":$it,"keyword":"hot$it","show_name":"Hot $it","hot_id":"9$it"}"""
        }
        answer("getSearchHotWord", json<HotWordWrapper>("""{"list":$words}"""))
        idle()
    }

    protected fun recent(vararg terms: String) = account.cache.write(RECENT, arrayListOf(*terms))

    protected fun keptTerms() = account.cache.read(RECENT) as? List<*>

    protected fun Fragment.typed(id: Int = R.id.edit_text) = "${view<EditText>(id).text}"
}
