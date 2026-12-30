package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.children
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.search.SearchFragment
import com.xx.blbl.ui.view.FadingRecyclerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Result cards line their byline up and fade the row cut off at the bottom. */
class SearchCardLayoutTest : SearchPageTest() {
    private val content get() = activity.findViewById<ViewGroup>(android.R.id.content)

    private fun cardWithTitle(title: String): View {
        val card = LayoutInflater.from(activity).inflate(R.layout.cell_video, content, false)
        card.findViewById<TextView>(R.id.textView).text = title
        card.measure(
            View.MeasureSpec.makeMeasureSpec(450, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        card.layout(0, 0, card.measuredWidth, card.measuredHeight)
        return card
    }

    @Test
    fun aOneLineAndATwoLineTitlePutTheBylineOnTheSameLine() {
        val one = cardWithTitle("一行标题")
        val two = cardWithTitle("第一行标题文字\n第二行标题文字")
        val titleOne = one.findViewById<TextView>(R.id.textView)
        val titleTwo = two.findViewById<TextView>(R.id.textView)
        assertEquals(1, titleOne.lineCount)
        assertEquals(2, titleTwo.lineCount)

        val bylineOne = one.findViewById<View>(R.id.textView_owner).top
        val bylineTwo = two.findViewById<View>(R.id.textView_owner).top
        assertEquals(
            "byline top offset must match (one=$bylineOne two=$bylineTwo)",
            bylineOne,
            bylineTwo
        )
        assertEquals(titleOne.top, titleTwo.top)
    }

    private class FadeCanvas : Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)) {
        val layers = mutableListOf<List<Float>>()
        val rects = mutableListOf<List<Float>>()
        val clips = mutableListOf<List<Float>>()

        override fun clipRect(left: Float, top: Float, right: Float, bottom: Float): Boolean {
            clips += listOf(left, top, right, bottom)
            return super.clipRect(left, top, right, bottom)
        }

        override fun clipRect(left: Int, top: Int, right: Int, bottom: Int): Boolean {
            clips += listOf(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
            return super.clipRect(left, top, right, bottom)
        }

        override fun saveLayer(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            paint: Paint?
        ): Int {
            layers += listOf(left, top, right, bottom)
            return super.saveLayer(left, top, right, bottom, paint)
        }

        override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
            rects += listOf(left, top, right, bottom)
            super.drawRect(left, top, right, bottom, paint)
        }
    }

    @Test
    fun resultListFadesTheBottomCutRowOnlyWhileItIsCut() {
        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page = show(
            SearchFragment().apply { arguments = bundleOf("keyword" to "cats") }
        )
        answerAll("video" to items(1..20))
        val list = page.found() as FadingRecyclerView
        list.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, 1920, 700)
        idle(100)
        list.layout(0, 0, 1920, 700)

        val initial = FadeCanvas()
        list.draw(initial)
        val fade = Look.px(40).toFloat()
        val topFade = Look.px(72).toFloat()
        assertEquals(
            "initial bottom cut draws only one bottom strip layer: ${initial.layers}",
            listOf(listOf(0f, 700f - fade, 1920f, 700f)),
            initial.layers
        )
        assertTrue("bottom strip erases with a gradient rect", initial.rects.isNotEmpty())

        list.scrollBy(0, list.paddingTop + 30)
        list.layout(0, 0, 1920, 700)
        val both = FadeCanvas()
        list.draw(both)
        assertEquals(
            "scrolled list fades both top cut and bottom cut: ${both.layers}",
            listOf(listOf(0f, 0f, 1920f, 30f), listOf(0f, 700f - fade, 1920f, 700f)),
            both.layers
        )
        assertTrue(
            "the middle between both fades is drawn once, not in two overlapping passes: " +
                both.clips,
            both.clips.contains(listOf(0f, 30f, 1920f, 700f - fade))
        )

        list.scrollBy(0, 20000)
        idle(50)
        list.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, 1920, 700)
        assertTrue(
            "last row must reach the bottom edge without another row cut below: " +
                list.children.map { "${it.top}..${it.bottom}(h=${list.height})" },
            list.children.none { it.top < list.height && it.bottom > list.height }
        )
        val end = FadeCanvas()
        list.draw(end)
        assertTrue("end of the list has no bottom layer: ${end.layers}", end.layers.size <= 1)
        assertTrue(
            "at the end only a top strip (bottom=$topFade at most) may be drawn: ${end.layers}",
            end.layers.all { it[3] <= topFade }
        )
    }

    @Test
    fun aFreshFadingListDoesNotFadeItsBottomByDefault() {
        val list = FadingRecyclerView(activity, null).apply {
            layoutManager = LinearLayoutManager(activity)
            adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                    object : RecyclerView.ViewHolder(View(activity)) {}

                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    holder.itemView.layoutParams = RecyclerView.LayoutParams(1920, 300)
                }

                override fun getItemCount() = 20
            }
        }
        content.addView(list, FrameLayout.LayoutParams(1920, 700))
        idle(100)
        list.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, 1920, 700)
        val canvas = FadeCanvas()
        list.draw(canvas)
        assertEquals(emptyList<List<Float>>(), canvas.layers)
    }
}
