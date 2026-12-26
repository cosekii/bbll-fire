package com.xx.blbl.ui.view

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.TransitionDrawable
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.PagerAdapter
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.ui.ScreenTest
import com.xx.blbl.ui.adapter.PagedListAdapter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The views that the pages share. */
class WidgetsTest : ScreenTest() {
    private val content get() = activity.findViewById<ViewGroup>(android.R.id.content)

    @After
    fun resetLook() {
        Look.background = 0
        Look.focus = Look.SHADOW
        Look.reduceMotion = false
    }

    private fun <T : View> add(view: T, width: Int = 1920, height: Int = 1080): T {
        // The page of the activity would take part in the search for the next focus.
        content.getChildAt(0).visibility = View.GONE
        content.addView(view, FrameLayout.LayoutParams(width, height))
        idle()
        return view
    }

    private fun focusable() = View(activity).apply {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    @Test
    fun picksATab() {
        val bar = add(TabBarView(activity, null))

        fun item(id: Int): View = bar.findViewById(id)
        val seen = mutableListOf<String>()
        item(R.id.button_live).performClick()
        item(R.id.button_setting).performClick()
        bar.setOnTabClick(
            object : TabBarView.OnTabClick {
                override fun onTabSelected(position: Int) {
                    seen += "tab $position"
                }

                override fun onHomePage(page: Int) {
                    seen += "home $page"
                }
            }
        )
        bar.setActionListener(
            object : TabBarView.ActionListener {
                override fun onSettings() {
                    seen += "settings"
                }

                override fun onAccount(signedIn: Boolean) {
                    seen += "account $signedIn"
                }
            }
        )
        val ids = listOf(
            R.id.button_home, R.id.button_home_hot, R.id.button_home_series,
            R.id.button_home_movie, R.id.button_category, R.id.button_dynamic, R.id.button_live,
            R.id.button_me, R.id.button_search, R.id.button_setting, R.id.image_avatar
        )
        ids.forEach { item(it).performClick() }
        bar.setAccount(true, "//i/a.jpg")
        item(R.id.image_avatar).performClick()
        bar.setAccount(false, null)
        assertEquals(
            listOf(
                "home 0", "home 1", "home 2", "home 3", "tab 1", "tab 2", "tab 3", "tab 4",
                "tab 5", "settings", "account false", "account true"
            ),
            seen
        )

        fun selected() = ids.filter { item(it).isSelected }
        assertEquals(listOf(R.id.button_search), selected())
        bar.setHomePage(2)
        assertEquals(listOf(R.id.button_search), selected())
        bar.select(0)
        assertEquals(listOf(R.id.button_home_series), selected())
        assertTrue(bar.focusSelected())
        assertTrue(item(R.id.button_home_series).isFocused)
        bar.visibility = View.GONE
        assertFalse(bar.focusSelected())
    }

    @Test
    fun entersTheTabsAtThePageOnScreen() {
        val column = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.fragment_search_new, content, false)
        val tabs: PageTabLayout = view.findViewById(R.id.tab_search_result)
        (tabs.parent as ViewGroup).removeView(tabs)
        column.addView(tabs, LinearLayout.LayoutParams(1920, 80))
        val below = focusable()
        column.addView(below, LinearLayout.LayoutParams(1920, 200))
        add(column)
        tabs.focusWhenShown()
        idle()
        assertFalse("the empty row does not show that it has the focus", tabs.isFocused)
        repeat(3) { tabs.addTab(tabs.newTab().setText("tab $it")) }
        tabs.selectTab(tabs.getTabAt(2))
        idle()

        fun tab(index: Int): View = checkNotNull(tabs.getTabAt(index)).view
        below.requestFocus()
        assertSame(tabs, below.focusSearch(View.FOCUS_UP))
        tabs.requestFocus()
        assertTrue(tab(2).isFocused)
        assertSame(tab(1), tab(2).focusSearch(View.FOCUS_LEFT))
        val right = tab(2).focusSearch(View.FOCUS_RIGHT)
        assertTrue(right == null || right !== below)
        assertSame(below, tab(2).focusSearch(View.FOCUS_DOWN))
        below.requestFocus()
        tabs.visibility = View.GONE
        tabs.focusWhenShown()
        idle()
        assertTrue(below.isFocused)
        tabs.visibility = View.VISIBLE
        tabs.focusWhenShown()
        idle()
        assertTrue(tab(2).isFocused)
    }

    @Test
    fun theDirectionKeysDoNotTurnThePage() {
        val pager = StayingViewPager(activity, null)
        pager.adapter = object : PagerAdapter() {
            override fun getCount() = 3

            override fun isViewFromObject(view: View, item: Any) = view === item

            override fun instantiateItem(container: ViewGroup, position: Int) =
                focusable().also { container.addView(it) }

            override fun destroyItem(container: ViewGroup, position: Int, item: Any) =
                container.removeView(item as View)
        }
        add(pager)
        pager.setCurrentItem(1, false)
        idle()
        pager.requestFocus()
        for (key in listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
            pager.executeKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            assertEquals(1, pager.currentItem)
        }
        pager.currentItem = 2
        assertEquals(2, pager.currentItem)
    }

    /** Numbers in cells 300 high. */
    private inner class Cells(count: Int) : PagedListAdapter() {
        init {
            replaceItems(List(count) { it })
        }

        override fun createItemHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val cell = focusable()
            cell.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 300)
            return object : RecyclerView.ViewHolder(cell) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
    }

    private fun RecyclerView.cell(position: Int) =
        checkNotNull(findViewHolderForAdapterPosition(position)).itemView

    @Test
    fun downOnTheLastRowStays() {
        val cells = Cells(8)
        val layout = WrapContentGirdLayoutManager(activity, 3)
        val list = add(
            RecyclerView(activity).apply {
                layoutManager = layout
                adapter = cells
            }
        )
        assertFalse(layout.supportsPredictiveItemAnimations())
        list.cell(6).requestFocus()
        assertNull(layout.onInterceptFocusSearch(list.cell(6), View.FOCUS_DOWN))
        var runs = 0
        layout.downAtEnd = Runnable { runs++ }
        val row = list.cell(6)
        assertSame(row, layout.onInterceptFocusSearch(row, View.FOCUS_DOWN))
        assertNull(layout.onInterceptFocusSearch(row, View.FOCUS_UP))
        assertNull(layout.onInterceptFocusSearch(list.cell(5), View.FOCUS_DOWN))
        assertNull(layout.onInterceptFocusSearch(View(activity), View.FOCUS_DOWN))
        assertEquals(1, runs)
        assertEquals(1, layout.spanSizeLookup.getSpanSize(8))
        layout.widenLoadMoreRow(cells)
        assertEquals(listOf(1, 3), listOf(7, 8).map { layout.spanSizeLookup.getSpanSize(it) })
        layout.onInterceptFocusSearch(row, View.FOCUS_DOWN)
        assertEquals(2, runs)
    }

    /** RecyclerView throws this when a list changed without saying so. */
    @Test
    fun aChangedListDoesNotCrash() {
        val cells = Cells(3)
        val list = add(
            RecyclerView(activity).apply {
                layoutManager = WrapContentGirdLayoutManager(activity, 3)
                adapter = cells
            }
        )
        cells.items.clear()
        list.requestLayout()
        idle()
        assertTrue(list.isAttachedToWindow)
    }

    private class Layers : Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)) {
        val heights = mutableListOf<Float>()
        val clips = mutableListOf<Int>()

        override fun saveLayer(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            paint: android.graphics.Paint?
        ): Int {
            heights += bottom
            return save()
        }

        override fun clipRect(left: Int, top: Int, right: Int, bottom: Int): Boolean {
            clips += top
            return super.clipRect(left, top, right, bottom)
        }
    }

    @Test
    fun rowsFadeAtTheTop() {
        val list = add(FadingRecyclerView(activity, null))
        list.layoutManager = LinearLayoutManager(activity)
        list.adapter = Cells(20)
        idle()

        fun draw(): Layers {
            val layers = Layers()
            list.draw(layers)
            return layers
        }
        assertEquals(emptyList<Float>(), draw().heights)
        list.scrollBy(0, 30)
        assertEquals(listOf(30f), draw().heights)
        assertTrue(30 in draw().clips)
        list.scrollBy(0, 120)
        val full = Look.px(72).toFloat()
        assertEquals(listOf(full), draw().heights)
        list.scrollBy(0, 130)
        assertEquals("not into the next row", listOf(20f), draw().heights)
    }

    /** A card as the lists make it, with its cover. */
    private fun card(tag: String? = null): Pair<View, CoverView> {
        val card = LayoutInflater.from(activity).inflate(R.layout.cell_video, content, false)
        add(card, 400, ViewGroup.LayoutParams.WRAP_CONTENT)
        val cover: CoverView = card.findViewById(R.id.cover)
        cover.tag = tag
        return card to cover
    }

    @Test
    fun theCoverGrowsWithTheFocus() {
        val elsewhere = add(focusable())
        val (card, cover) = card()
        assertFalse((cover.parent.parent as ViewGroup).clipChildren)
        val holder = cover.parent as ViewGroup

        fun look() = listOf(cover.scaleX, cover.scaleY, cover.translationZ, holder.translationZ)
        val focus = card.findViewById<View>(R.id.click_view) ?: card
        focus.requestFocus()
        idle()
        val lift = Look.px(28).toFloat()
        assertEquals(listOf(1.08f, 1.08f, lift, 1f), look())
        val title = (0 until holder.childCount).map { holder.getChildAt(it) }.first { it != cover }
        assertEquals(lift + 1, title.translationZ, 0f)
        elsewhere.requestFocus()
        idle()
        assertEquals(listOf(1f, 1f, 0f, 0f), look())
        assertEquals(0f, title.translationZ, 0f)
        Look.focus = Look.OUTLINE
        focus.requestFocus()
        idle()
        assertEquals(listOf(1f, 1f, 0f, 1f), look())
        Look.focus = 1
        elsewhere.requestFocus()
        focus.requestFocus()
        idle()
        assertEquals(listOf(1.08f, 1.08f, 0f, 1f), look())
    }

    @Test
    fun theOutlineIsDrawnOverTheCover() {
        val rings = mutableListOf<Float>()
        val canvas = object : Canvas(Bitmap.createBitmap(500, 500, Bitmap.Config.ARGB_8888)) {
            override fun drawRoundRect(
                left: Float,
                top: Float,
                right: Float,
                bottom: Float,
                rx: Float,
                ry: Float,
                paint: android.graphics.Paint
            ) {
                rings += rx
            }
        }
        Look.focus = Look.OUTLINE
        val (card, cover) = card()
        cover.draw(canvas)
        assertEquals(0, rings.size)
        (card.findViewById<View>(R.id.click_view) ?: card).requestFocus()
        idle()
        cover.draw(canvas)
        cover.tag = "avatar"
        cover.draw(canvas)
        assertEquals(listOf(Look.radius.toFloat(), cover.width / 2f), rings)
    }

    @Test
    fun onlyThePictureOfTheCoverIsClipped() {
        val (_, cover) = card()
        val clipped = (0 until cover.childCount).map { cover.getChildAt(it) }
            .filter { it.clipToOutline }
        assertTrue(cover.findViewById<View>(R.id.imageView) in clipped)
        assertTrue(clipped.none { it is TextView })
        val outline = android.graphics.Outline()
        cover.outlineProvider.getOutline(cover, outline)
        assertEquals(Look.radius.toFloat(), outline.radius, 0f)
        clipped.first().outlineProvider.getOutline(clipped.first(), outline)
        assertEquals(Look.radius.toFloat(), outline.radius, 0f)
    }

    @Test
    fun aNewPictureDoesNotLayOutThePage() {
        val image = add(CoverImageView(activity, null), 200, 100)
        image.setImageDrawable(BitmapDrawable(activity.resources, picture(Color.RED)))
        assertFalse(image.isLayoutRequested)
        image.requestLayout()
        assertTrue(image.isLayoutRequested)
    }

    private fun picture(color: Int, width: Int = 320): Bitmap =
        Bitmap.createBitmap(width, 180, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    @Test
    fun theBackgroundFollowsTheFocusedCover() {
        Look.background = 0
        val target = add(ImageView(activity))
        val background = AmbientBackground(target)
        val first = target.drawable
        assertTrue(first is BitmapDrawable)
        val (card, _) = card()
        val image: ImageView = card.findViewById(R.id.imageView)
        background.onGlobalFocusChanged(null, null)
        background.onGlobalFocusChanged(null, target)
        background.onGlobalFocusChanged(null, card)
        idle()
        assertSame("no picture yet", first, target.drawable)
        image.setImageDrawable(BitmapDrawable(activity.resources, picture(Color.RED)))
        background.onGlobalFocusChanged(null, card)
        idle(300)
        assertSame(first, target.drawable)
        waitFor("fades to the cover") {
            idle(50)
            target.drawable is TransitionDrawable
        }
        waitFor("keeps only the new one") {
            idle(500)
            target.drawable is BitmapDrawable && target.drawable !== first
        }
        val red = target.drawable
        Look.reduceMotion = true
        image.setImageDrawable(BitmapDrawable(activity.resources, picture(Color.BLUE)))
        background.onGlobalFocusChanged(null, card)
        idle(400)
        waitFor("the next cover") { target.drawable !== red }
        assertTrue(target.drawable is BitmapDrawable)
        val blue = target.drawable
        Look.background = Look.NO_ARTWORK
        background.onGlobalFocusChanged(null, card)
        idle(1_000)
        assertSame(blue, target.drawable)
        assertTrue(AmbientBackground(target).let { target.drawable } is ColorDrawable)
    }

    @Test
    fun blursAndEnlarges() {
        val size = 9
        val pixels = IntArray(size * size) { Color.BLACK }
        pixels[4 * size + 4] = Color.WHITE
        AmbientBackground.blur(pixels, size, size, 1)
        val red = pixels.map { Color.red(it) }
        assertTrue(red[4 * size + 4] in 10..60)
        assertEquals(red[4 * size + 3], red[4 * size + 5])
        assertEquals(red[3 * size + 4], red[5 * size + 4])
        assertEquals(0, red[0])
        assertTrue(pixels.all { Color.alpha(it) == 255 })
        val flat = IntArray(4) { Color.rgb(100, 50, 200) }
        AmbientBackground.blur(flat, 2, 2, 3)
        assertEquals(List(4) { Color.rgb(100, 50, 200) }, flat.toList())
        val large = AmbientBackground.enlarge(flat, 2, 2, .5f)
        assertEquals(12 to 12, large.width to large.height)
        val middle = large.getPixel(6, 6)
        assertTrue(Color.red(middle) in 50..51)
        assertTrue(Color.green(middle) in 25..26)
        assertTrue(Color.blue(middle) in 100..101)
        val across = AmbientBackground.enlarge(
            intArrayOf(Color.BLACK, Color.WHITE, Color.BLACK, Color.WHITE),
            2,
            2,
            1f
        )
        assertEquals(0, Color.red(across.getPixel(0, 0)))
        assertTrue(Color.red(across.getPixel(3, 3)) in 127..128)
        assertEquals(255, Color.red(across.getPixel(11, 11)))
    }

    @Test
    fun aDialogBlursThePageBehindIt() {
        val backdrop = Backdrop(activity)
        val page = content as FrameLayout
        backdrop.show(false)
        assertNull(page.foreground)
        backdrop.show(true)
        waitFor("the still picture") { page.foreground is TransitionDrawable }
        val still = page.foreground
        backdrop.show(true)
        idle(0)
        assertSame(still, page.foreground)
        backdrop.show(false)
        assertSame(still, page.foreground)
        idle()
        assertNull(page.foreground)
        Look.reduceMotion = true
        backdrop.show(true)
        waitFor("shows again") { page.foreground != null }
        assertNotSame(still, page.foreground)
        backdrop.show(false)
        assertNull(page.foreground)
    }
}
