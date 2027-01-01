package com.xx.blbl.ui.search

import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.getSystemService
import androidx.core.text.parseAsHtml
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayoutMediator
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.search.HotWordModel
import com.xx.blbl.model.search.SearchVideoLength
import com.xx.blbl.model.search.SearchVideoOrder
import com.xx.blbl.model.search.SearchVideoTime
import com.xx.blbl.model.search.SearchVideoZone
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.HotWordWrapper
import com.xx.blbl.platform.FieldFocus
import com.xx.blbl.platform.RecyclerFocus
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.Toasts
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.adapter.PagedListAdapter
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.view.keyboard.KeyboardInput

private const val RECENT = "recentSearch"
private const val RECENT_LENGTH = 90

/** What both search pages do: offer terms to choose from, and show the results. */
abstract class SearchScreen :
    BaseScreenFragment(),
    MainActivity.BackHandler {
    /** The oldest first. */
    private val recent = ArrayList<String>()
    private var term = ""
    private var pages = ResultPages()
    private var suggestionRequest = 0
    private var searchRequest = 0
    private var originFocus: View? = null

    protected abstract val fieldId: Int
    protected val field: EditText get() = part(fieldId)
    protected val typed get() = KeyboardInput.trimKey(field.text.toString())
    protected val showsResults get() = part<View>(R.id.view_search_result).isVisible

    protected fun <T : View> part(id: Int): T = checkNotNull(screenView).findViewById(id)

    protected abstract fun showHotWords(words: List<HotWordModel>)

    /** The newest first. */
    protected abstract fun showRecent(terms: List<String>)

    protected abstract fun showSuggestions(terms: List<Term>)

    protected open fun showResults(shown: Boolean) {
        part<View>(R.id.view_search_result).isVisible = shown
    }

    override fun bindScreen(view: View) {
        FieldFocus.letLeave(field, hostActivity())
        field.setOnEditorActionListener { _, action, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_DOWN
            val submits = enter || action == EditorInfo.IME_ACTION_SEARCH
            if (submits) search(typed)
            submits
        }
        bindResults()
        AppController.network().getSearchHotWord(
            answer { words: HotWordWrapper?, _ -> words?.list?.let(::showHotWords) }
        )
        loadRecent()
        val keyword = arguments?.getString("keyword").orEmpty()
        // Android restores the text of the field after this.
        val shown = screenView
        if (keyword.isNotEmpty()) view.post { if (screenView === shown) choose(keyword) }
    }

    private fun bindResults() {
        val pager: ViewPager2 = part(R.id.view_pager_result)
        pages = ResultPages(
            isCurrent = { position -> position == pager.currentItem },
            showsResults = { showsResults }
        )
        val order: View = part(R.id.button_order)
        order.setOnClickListener { chooseOrder() }
        val length: View = part(R.id.button_length)
        length.setOnClickListener { chooseLength() }
        val time: View = part(R.id.button_time)
        time.setOnClickListener { chooseTime() }
        val zone: View = part(R.id.button_zone)
        zone.setOnClickListener { chooseZone() }
        pager.adapter = pages
        // Its own list takes the focus where no card lies below a button, and OK does nothing there.
        pager.getChildAt(0).isFocusable = false
        pager.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    order.isVisible = position == 0
                    length.isVisible = position == 0
                    time.isVisible = position == 0
                    zone.isVisible = position == 0
                }
            }
        )
        TabLayoutMediator(part(R.id.tab_search_result), pager) { tab, position ->
            tab.setText(pages.title(position))
        }.attach()
    }

    private fun chooseOrder() {
        val orders = SearchVideoOrder.entries
        val names = orders.map { it.showName }
        pick(R.string.video_order, names, pages.order.ordinal, R.id.text_order) {
            pages.order = orders[it]
        }
    }

    private fun chooseLength() {
        val lengths = SearchVideoLength.entries
        val names = lengths.map { it.showName }
        pick(R.string.video_length, names, pages.length.ordinal, R.id.text_length) {
            pages.length = lengths[it]
        }
    }

    private fun chooseTime() {
        val times = SearchVideoTime.entries
        val names = times.map { it.showName } + getString(R.string.custom_date)
        val checked = if (pages.range != null) times.size else pages.time.ordinal
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.publish_time)
            .setSingleChoiceItems(names.toTypedArray(), checked) { dialog, position ->
                if (position == times.size) {
                    dialog.dismiss()
                    chooseCustomTime()
                } else {
                    pages.range = null
                    pages.time = times[position]
                    part<TextView>(R.id.text_time).text = names[position]
                    dialog.dismiss()
                }
            }
            .show()
    }

    private fun chooseCustomTime() {
        val label = part<TextView>(R.id.text_time)
        val button = part<View>(R.id.button_time)
        showSearchDateDialog(
            requireContext(),
            pages.range,
            { range ->
                pages.range = range
                label.text = SearchDates.label(range)
            }
        ) { button.requestFocusFromTouch() }
    }

    private fun chooseZone() {
        val zones = SearchVideoZone.entries
        val names = zones.map { it.showName }
        pick(R.string.video_zone, names, pages.zone.ordinal, R.id.text_zone) {
            pages.zone = zones[it]
        }
    }

    private fun pick(title: Int, names: List<String>, now: Int, label: Int, use: (Int) -> Unit) {
        AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setSingleChoiceItems(names.toTypedArray(), now) { dialog, position ->
                use(position)
                part<TextView>(label).text = names[position]
                dialog.dismiss()
            }
            .show()
    }

    /** Passes an answer or its failure on, while the page still shows the same view. */
    private fun <T> answer(action: (T?, Throwable?) -> Unit) = object : NetResultCallback<T> {
        private val asking = screenView

        private fun pass(value: T?, error: Throwable?) = runOnMain {
            if (asking != null && screenView === asking) action(value, error)
        }

        override fun onResponse(value: T?) = pass(value, ApiFailure.fromResponse(value))

        override fun onFailure(error: Throwable?) = pass(null, error)
    }

    protected fun loadRecent() {
        if (recent.isNotEmpty()) return showRecent(recent.asReversed())
        val asking = screenView
        runIo {
            val kept = applicationState().cache.read(RECENT) as? List<*>
            runOnMain {
                if (asking != null && screenView === asking) {
                    if (recent.isEmpty()) recent += kept.orEmpty().filterIsInstance<String>()
                    showRecent(recent.asReversed())
                }
            }
        }
    }

    private fun saveRecent() {
        val terms = ArrayList(recent)
        runIo { applicationState().cache.write(RECENT, terms) }
    }

    protected fun confirmForget(term: String) {
        AlertDialog.Builder(requireContext())
            .setTitle("删除搜索记录「$term」？")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                recent.remove(term)
                saveRecent()
                showRecent(recent.asReversed())
            }
            .show()
    }

    protected fun suggest(text: String) {
        val request = ++suggestionRequest
        AppController.network().getSearchSuggest(
            text,
            answer { answer, _ ->
                val tags = answer?.result?.tag
                if (request == suggestionRequest && tags != null) {
                    showSuggestions(
                        tags.map {
                            Term(it.value.orEmpty(), it.name.orEmpty().parseAsHtml().toString())
                        }
                    )
                }
            }
        )
    }

    protected fun cancelSuggestions() {
        suggestionRequest++
    }

    protected fun choose(term: String) {
        field.setText(term)
        search(term)
    }

    protected fun search(text: String) {
        term = text
        if (text.isEmpty()) {
            Toasts.makeText(requireContext(), R.string.empty_keyword, Toast.LENGTH_SHORT).show()
            return
        }
        if (!showsResults && !showsStatus()) {
            originFocus = screenView?.findFocus()?.takeIf { it.id != R.id.view_park }
        }
        hideKeyboard()
        cancelSuggestions()
        val request = ++searchRequest
        setLoading(true)
        AppController.network().searchAll(
            text,
            answer { answer, error ->
                if (request != searchRequest) return@answer
                setLoading(false)
                if (error != null || answer == null) {
                    showError(RequestMessages.error(requireContext(), error))
                    return@answer
                }
                showContent()
                remember(text)
                answer.data?.let {
                    parkFocus()
                    showResults(true)
                    pages.show(text, it)
                    hideKeyboard()
                }
            }
        )
    }

    protected fun hideKeyboard() {
        val root = screenView ?: return
        val context = context ?: return
        context.getSystemService<InputMethodManager>()
            ?.hideSoftInputFromWindow(root.windowToken, 0)
    }

    /** Hides the results and gives the focus back to what started the search, never the top bar. */
    protected fun leaveResults(list: RecyclerView?, reload: () -> Unit) {
        val origin = originFocus
        originFocus = null
        parkFocus()
        showResults(false)
        reload()
        val restored = if (origin != null && origin.isAttachedToWindow && origin.isShown &&
            (list == null || !isUnder(origin, list))
        ) {
            origin.requestFocus()
        } else {
            focusMissingOrigin(origin, list)
        }
        if (!restored) showContent()
        hideKeyboard()
    }

    protected open fun focusMissingOrigin(origin: View?, list: RecyclerView?): Boolean {
        val adapter = list?.adapter as? PagedListAdapter ?: return false
        if (adapter.itemCount == 0) return false
        val position = (0 until adapter.itemCount).firstOrNull {
            (adapter.itemAt(it) as? Term)?.keyword == term
        } ?: 0
        RecyclerFocus.request(list, position)
        return true
    }

    private fun isUnder(view: View?, parent: View) =
        view != null && generateSequence(view.parent) { it.parent }.any { it === parent }

    private fun remember(term: String) {
        recent.remove(term)
        if (recent.sumOf { it.length } > RECENT_LENGTH) recent.removeAt(0)
        recent += term
        saveRecent()
    }

    override fun reloadContent() = search(term)
}
