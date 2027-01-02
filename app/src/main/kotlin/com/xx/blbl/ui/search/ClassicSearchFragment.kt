package com.xx.blbl.ui.search

import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.getSystemService
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.flexbox.FlexboxLayout
import com.xx.blbl.R
import com.xx.blbl.model.search.HotWordModel
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.RecyclerFocus

/** The search page that tags and the phone open, with the keyboard of the system. */
class ClassicSearchFragment : SearchScreen() {
    private val suggestions get() = part<RecyclerView>(R.id.recyclerViewSuggest)
    private val hotWords get() = part<RecyclerView>(R.id.recyclerViewHotSearch)

    override val fieldId = R.id.edit_search

    override fun layoutResource() = R.layout.fragment_search

    /** Scrim under the whole page keeps text off the classic wallpaper and bright ambient covers. */
    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)
        val colors = view.context.obtainStyledAttributes(intArrayOf(R.attr.tvSettingsScrim))
        val scrim = colors.getColor(0, 0)
        colors.recycle()
        view.background = scrim.toDrawable()
    }

    override fun bindScreen(view: View) {
        hotWords.layoutManager = GridLayoutManager(view.context, 2)
        hotWords.isFocusable = false
        suggestions.layoutManager = LinearLayoutManager(view.context)
        for (list in listOf(hotWords, suggestions)) {
            list.adapter = TermsAdapter(R.layout.cell_hot_word, ::choose)
        }
        field.doAfterTextChanged {
            if (it.isNullOrEmpty()) {
                cancelSuggestions()
                suggestions.isVisible = false
            } else {
                suggest(it.toString())
            }
        }
        field.setOnFocusChangeListener { _, focused ->
            screenView?.findViewById<View>(R.id.image_search)?.isActivated = focused
            if (!focused) hideKeyboard()
        }
        field.setOnClickListener { view ->
            view.context.getSystemService<InputMethodManager>()
                ?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        }
        super.bindScreen(view)
    }

    override fun showHotWords(words: List<HotWordModel>) {
        (hotWords.adapter as TermsAdapter)
            .replaceItems(words.map { Term(it.keyword.orEmpty(), "${it.pos}、${it.show_name}") })
        if (!showsStatus()) showContent()
    }

    override fun showSuggestions(terms: List<Term>) {
        (suggestions.adapter as TermsAdapter).replaceItems(terms)
        if (terms.isNotEmpty()) suggestions.isVisible = true
    }

    override fun showRecent(terms: List<String>) {
        val chips: FlexboxLayout = part(R.id.view_flex_layout)
        chips.isVisible = terms.isNotEmpty()
        part<View>(R.id.title_recent).isVisible = terms.isNotEmpty()
        val focused = chips.indexOfChild(chips.focusedChild)
        chips.removeAllViews()
        for (term in terms) chips.addView(chip(term))
        if (focused >= 0) chips.getChildAt(minOf(focused, terms.size - 1))?.requestFocus()
    }

    private fun chip(term: String) = TextView(requireContext()).apply {
        text = term
        isFocusable = true
        setTextColor(AppCompatResources.getColorStateList(context, R.color.tv_text))
        setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.px30))
        setPadding(Look.px(20), Look.px(10), Look.px(20), Look.px(10))
        setBackgroundResource(R.drawable.cell_background)
        setOnClickListener { choose(term) }
        setOnLongClickListener {
            confirmForget(term)
            true
        }
    }

    override fun showResults(shown: Boolean) {
        super.showResults(shown)
        part<View>(R.id.view_hot_search).isVisible = !shown
        suggestions.isVisible = false
    }

    override fun focusMissingOrigin(origin: View?, list: RecyclerView?): Boolean {
        val text = (origin as? TextView)?.text?.toString()
        if (text != null) {
            val chips: FlexboxLayout = part(R.id.view_flex_layout)
            for (i in 0 until chips.childCount) {
                val child = chips.getChildAt(i)
                if (child is TextView && child.text.toString() == text) {
                    return child.requestFocus()
                }
            }
        }
        if ((hotWords.adapter?.itemCount ?: 0) == 0) return false
        RecyclerFocus.request(hotWords, 0)
        return true
    }

    override fun screenHiddenChanged(hidden: Boolean) {
        super.screenHiddenChanged(hidden)
        if (hidden) hideKeyboard()
    }

    override fun onDestroyView() {
        if (view != null) hideKeyboard()
        super.onDestroyView()
    }

    override fun handleBack(): Boolean {
        if (showsStatus()) {
            parkFocus()
            loadRecent()
            showContent()
            hideKeyboard()
            return true
        }
        if (!showsResults && !suggestions.isVisible) return false
        leaveResults(null) { loadRecent() }
        return true
    }
}
