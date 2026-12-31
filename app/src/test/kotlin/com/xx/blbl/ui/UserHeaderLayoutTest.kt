package com.xx.blbl.ui

import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.xx.blbl.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** User space header button bar anchors to the right edge, independent of nickname or signature. */
class UserHeaderLayoutTest : ScreenTest() {
    private fun layoutHead(sign: String?): View {
        val root = LayoutInflater.from(activity).inflate(R.layout.cell_user_space_top, null, false)
        root.findViewById<TextView>(R.id.text_title).text = "小潮院长"
        val sub = root.findViewById<TextView>(R.id.text_subtitle)
        sub.text = sign.orEmpty()
        sub.visibility = if (sign.isNullOrEmpty()) View.GONE else View.VISIBLE
        val width = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        val height = View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.UNSPECIFIED)
        root.measure(width, height)
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        return root
    }

    @Test
    fun buttonBarRightEdgeDoesNotMoveWhenSignatureLoads() {
        val before = layoutHead(null)
        val beforeBar = before.findViewById<View>(R.id.view_buttons)
        val beforeFollow = before.findViewById<View>(R.id.button_follow)

        val after = layoutHead("签名很长".repeat(40))
        val afterBar = after.findViewById<View>(R.id.view_buttons)
        val afterFollow = after.findViewById<View>(R.id.button_follow)

        val marginEnd = before.resources.getDimensionPixelSize(R.dimen.px80)
        val expectedRight = before.width - marginEnd
        assertEquals(expectedRight, beforeBar.right)
        assertEquals(expectedRight, afterBar.right)
        assertEquals("follow left stays", beforeFollow.left, afterFollow.left)
        assertTrue(after.findViewById<View>(R.id.view_name).right <= afterBar.left)
        val sub = after.findViewById<View>(R.id.text_subtitle)
        assertTrue("signature stays inside view_name, was ${sub.right}", sub.right <= afterBar.left)
    }
}
