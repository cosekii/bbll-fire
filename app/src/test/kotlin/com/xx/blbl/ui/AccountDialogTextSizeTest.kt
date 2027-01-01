package com.xx.blbl.ui

import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import com.xx.blbl.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** AccountDialog (dialog_user_info.xml) body line and buttons must be >=29px at 1080p. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccountDialogTextSizeTest : ScreenTest() {
    @Test
    fun bodyAndButtonsUseAtLeastPx29AndFitOnOneLine() {
        val res = activity.resources
        val minBody = res.getDimension(R.dimen.px29)
        val root: View = LayoutInflater.from(activity)
            .inflate(R.layout.dialog_user_info, ConstraintLayout(activity), false)
        val width = res.getDimensionPixelSize(R.dimen.px500)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)

        val errors = mutableListOf<String>()
        val bodyIds = listOf(R.id.text_coin)
        val buttonIds = listOf(
            R.id.button_switch_account,
            R.id.button_view_space,
            R.id.button_sign_out
        )
        for (id in bodyIds + buttonIds) {
            val tv = root.findViewById<TextView>(id)
            val label = tv.text.toString()
            if (tv.textSize < minBody - 0.01f) {
                errors.add("id=$id textSize=${tv.textSize} < px29=$minBody ($label)")
            }
            if (tv.lineCount != 1) errors.add("id=$id lineCount=${tv.lineCount}")
            val avail = tv.width - tv.paddingLeft - tv.paddingRight
            val textW = tv.paint.measureText(label)
            if (textW > avail + 0.5f) errors.add("id=$id textW=$textW > avail=$avail ($label)")
        }
        for (id in listOf(R.id.text_vip, R.id.text_level)) {
            val tv = root.findViewById<TextView>(id)
            if (tv.textSize < res.getDimension(R.dimen.px23) - 0.01f) {
                errors.add("badge id=$id below px23")
            }
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }
}
