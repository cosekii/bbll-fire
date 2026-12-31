package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.series.EpisodesDetailModel
import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.catalog.SeriesDetailFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** The 正序/倒序 button on a series row shows focus like the buttons above it. */
class LaneFocusTest : ScreenTest() {
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun orderButtonUsesHeaderButtonFocusStyle() {
        Look.reduceMotion = false
        Look.focus = Look.SHADOW
        val page = openPage()
        val play: View = itemAt(page, 0).findViewById(R.id.button_continue_watch)
        val order: View = itemAt(page, 1).findViewById(R.id.button_order)
        assertTrue(order.isShown)
        val unfocusedBg = drawState(order.background, intArrayOf())
        assertTrue(Color.alpha(unfocusedBg) > 0)
        order.requestFocus()
        idle()
        assertTrue(order.isFocused)
        assertTrue(order.scaleX > 1f)
        val focusedBg = drawState(order.background, intArrayOf(android.R.attr.state_focused))
        assertTrue(focusedBg != unfocusedBg)
        play.requestFocus()
        idle()
        assertEquals(1f, order.scaleX, 0f)
    }

    @Test
    fun orderButtonStillReversesTheLane() {
        val item = itemAt(openPage(), 1)
        val order: View = item.findViewById(R.id.button_order)
        val label = item.findViewById<TextView>(R.id.text_order)
        assertEquals(text(R.string.negative_sequence), label.text.toString())
        order.requestFocus()
        order.performClick()
        idle()
        assertEquals(text(R.string.positive_sequence), label.text.toString())
        assertTrue(order.isFocused)
    }

    private fun openPage(): SeriesDetailFragment {
        val page = show(SeriesDetailFragment().apply { arguments = bundleOf("seasonId" to 7L) })
        val episodes = (1..3).joinToString { """{"id":$it,"title":"$it"}""" }
        answer(
            "getVideoEpisodes",
            json<Base2Response<EpisodesDetailModel>>("""{"result":{"episodes":[$episodes]}}""")
        )
        idle()
        return page
    }

    private fun itemAt(page: SeriesDetailFragment, position: Int): View {
        val list = page.requireView().findViewById<RecyclerView>(R.id.recyclerView)
        return checkNotNull(list.findViewHolderForAdapterPosition(position)).itemView
    }

    private fun drawState(d: Drawable, state: IntArray): Int {
        val oldState = d.state
        val oldBounds = Rect(d.bounds)
        d.state = state
        d.setBounds(0, 0, 200, 100)
        val bmp = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        d.draw(Canvas(bmp))
        d.state = oldState
        d.bounds = oldBounds
        return bmp.getPixel(100, 50)
    }
}
