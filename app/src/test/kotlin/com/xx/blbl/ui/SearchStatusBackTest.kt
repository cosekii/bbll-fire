package com.xx.blbl.ui

import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.ui.search.SearchFragment
import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Back from a failed search on the remote-keyboard search page. */
class SearchStatusBackTest : SearchPageTest() {
    @Test
    fun backFromFailedResearchHidesOldResultsAndRestoresKeyboard() {
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page = show(
            SearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
        )
        answerAll("video" to items(1..2))
        assertTrue(page.sees(R.id.view_search_result))
        val edit = page.view<EditText>(R.id.edit_text)
        edit.setText("dogs")
        edit.onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        fail(ALL, IOException())
        idle()
        assertTrue(page.showsStatus())
        leave()
        idle()
        assertTrue(page.isAdded)
        assertFalse(page.showsStatus())
        assertFalse("stale results hidden", page.sees(R.id.view_search_result))
        assertTrue("keyboard restored", page.sees(R.id.view_keyboard))
        assertTrue("hot words restored", page.sees(R.id.recycler_view_end))
    }
}
