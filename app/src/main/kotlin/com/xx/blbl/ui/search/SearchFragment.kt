package com.xx.blbl.ui.search

import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.search.HotWordModel
import com.xx.blbl.platform.LongPress
import com.xx.blbl.ui.dialog.PhonePageDialog
import com.xx.blbl.ui.view.keyboard.KeyboardView

/** The search page of the top bar, with a keyboard for the remote. */
class SearchFragment :
    SearchScreen(),
    KeyboardView.KeySelectListener {
    private val terms get() = part<RecyclerView>(R.id.recycler_view_center)
    private val hotWords get() = part<RecyclerView>(R.id.recycler_view_end)

    override val fieldId = R.id.edit_text

    override fun layoutResource() = R.layout.fragment_search_new

    override fun bindScreen(view: View) {
        part<KeyboardView>(R.id.view_keyboard).setKeySelectListener(this)
        val phone = part<View>(R.id.button_phone_input)
        phone.setOnClickListener {
            PhonePageDialog.show(requireHostActivity())
        }
        val caption = part<TextView>(R.id.phone_input_caption)
        phone.setOnFocusChangeListener { _, focused -> caption.isVisible = focused }
        for (list in listOf(terms, hotWords)) {
            list.layoutManager = LinearLayoutManager(list.context)
            list.adapter = TermsAdapter(R.layout.cell_search_recently, ::choose)
        }
        LongPress.onRows(terms) { position ->
            // The same list also shows suggestions.
            val term = terms.shownTerms().items[position] as Term
            (term.icon == R.drawable.ic_history).also { if (it) confirmForget(term.keyword) }
        }
        super.bindScreen(view)
    }

    private fun RecyclerView.shownTerms() = adapter as TermsAdapter

    override fun showHotWords(words: List<HotWordModel>) = hotWords.shownTerms().replaceItems(
        words.map { Term(it.keyword.orEmpty(), it.show_name, R.drawable.ic_hot) }
    )

    override fun showRecent(terms: List<String>) {
        this.terms.shownTerms().replaceItems(terms.map { Term(it, it, R.drawable.ic_history) })
        this.terms.isVisible = terms.isNotEmpty()
    }

    override fun showSuggestions(terms: List<Term>) {
        this.terms.shownTerms().replaceItems(terms)
        if (terms.isNotEmpty()) this.terms.isVisible = true
    }

    override fun showResults(shown: Boolean) {
        super.showResults(shown)
        val offers = listOf<View>(part(R.id.view_keyboard), terms, hotWords)
        for (view in offers) view.isVisible = !shown
    }

    private fun type(text: String) {
        field.setText(text)
        if (text.isEmpty()) {
            cancelSuggestions()
            loadRecent()
        } else {
            suggest(text)
        }
    }

    override fun onCharacter(character: String) = type(typed + character)

    override fun onDelete() = type(typed.dropLast(1))

    override fun onClear() = type("")

    override fun onSearch() = search(typed)

    override fun handleBack(): Boolean {
        when {
            showsStatus() -> {
                showContent()
                showResults(false)
                loadRecent()
            }

            showsResults -> leaveResults(terms) { type("") }

            else -> requireHostActivity().selectTab(0)
        }
        return true
    }
}
