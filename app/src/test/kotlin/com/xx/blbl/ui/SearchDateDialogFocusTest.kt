package com.xx.blbl.ui

import android.content.DialogInterface
import android.view.View
import com.xx.blbl.R
import com.xx.blbl.ui.search.showSearchDateDialog
import org.junit.Assert.assertSame
import org.junit.Test

class SearchDateDialogFocusTest : ScreenTest() {
    @Test
    fun downFromTheEndRowReachesConfirm() {
        val dialog = showSearchDateDialog(activity, null, {}, {})
        idle()
        val confirm = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
        for (id in listOf(R.id.end_year, R.id.end_month, R.id.end_day)) {
            assertSame(
                confirm,
                requireNotNull(dialog.findViewById<View>(id)).focusSearch(View.FOCUS_DOWN)
            )
        }
    }
}
