package com.xx.blbl.platform

import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Outline
import android.graphics.Rect
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewParent
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ContextThemeWrapper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.Priority
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.RequestManager
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.data.DataFetcher
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.ModelLoader
import com.bumptech.glide.load.model.ModelLoaderFactory
import com.bumptech.glide.load.model.MultiModelLoaderFactory
import com.bumptech.glide.request.Request
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.playback.AppTest
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.view.CoverView
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.RETURNS_SELF
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** Pictures, cells and the focus. */
class ViewsTest : AppTest() {
    private val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
    private val activity get() = controller.get()
    private lateinit var root: LinearLayout

    @Before
    fun openActivity() {
        activity.setTheme(R.style.Theme_Blbl_NoActionBar)
        controller.setup()
        root = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        activity.setContentView(root)
        `when`(network.currentUA).thenReturn("agent")
        // Both keep the application of the first test.
        ImageLoader::class.java.declaredFields.filter { it.type == Lazy::class.java }.forEach {
            val value = if (it.name == "f736a") AppController.state() else network
            put(checkNotNull(it.apply { isAccessible = true }.get(null)), "_value", value)
        }
    }

    @After
    fun closeActivity() {
        CellStash.stop(activity)
        controller.destroy()
        AppController.state().imageQuality = 1
        Look.focus = Look.SHADOW
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))

    @Test
    fun asksForPicturesInTheChosenSize() {
        val small = listOf("@240w_135h_1c", "@480w_270h_1c", "@672w_378h", null, "@480w_270h_1c")
        val large = listOf("@480w_270h_1c", "@672w_378h", null, null, "@672w_378h")

        fun url(size: String?) = "https://p/a.jpg" + size?.let { "$it.webp" }.orEmpty()
        for (quality in 0..4) {
            AppController.state().imageQuality = quality
            val sizes = listOf(false, true)
                .map { ImageLoader.thumbnailRequest("https://p/a.jpg", it).toStringUrl() }
            assertEquals(listOf(url(small[quality]), url(large[quality])), sizes)
        }
        val others = listOf(
            ImageLoader.avatarRequest("//p/a.jpg", true) to "@96w_96h_1c_1s",
            ImageLoader.avatarRequest("//p/a.jpg", false) to "@240w_240h_1c_1s",
            ImageLoader.pictureRequest("http://p/a.jpg") to "@1920w_1080h",
            ImageLoader.tallPictureRequest("http://p/a.jpg") to "@1200w_4096h",
            ImageLoader.emoteRequest("//p/a.jpg") to "@96w_96h",
            ImageLoader.sheetRequest("//p/a.jpg") to null
        )
        others.forEach { (request, size) -> assertEquals(url(size), request.toStringUrl()) }
        val headers = mapOf("Referer" to "https://www.bilibili.com/", "User-Agent" to "agent")
        assertEquals(headers, others[0].first.headers)
    }

    /** What [show] asks Glide to load. */
    private fun loaded(show: () -> Unit): Any? {
        val manager = mock(RequestManager::class.java)
        val builder = mock(RequestBuilder::class.java, RETURNS_SELF)
        `when`(manager.load(any<Any>())).thenReturn(null)
        mockStatic(Glide::class.java).use { glide ->
            glide.`when`<Any> { Glide.with(any(View::class.java)) }.thenReturn(manager)
            `when`(manager.load(any<Any>())).then { builder }
            show()
        }
        assertEquals(1, calls(builder, "into").size)
        return calls(manager, "load").last().single()
    }

    private fun Any?.address() = (this as GlideUrl?)?.toStringUrl()

    @Test
    fun loadsCovers() {
        val view = ImageView(activity)
        val address = loaded { ImageLoader.loadThumbnail("//p/a", view) }.address()
        assertEquals("https://p/a@480w_270h_1c.webp", address)
        assertNull(loaded { ImageLoader.loadThumbnail("", view) })
        assertEquals(ImageView.ScaleType.CENTER_CROP, view.scaleType)
        assertTrue(view.clipToOutline)
        view.layout(0, 0, 100, 50)
        val rect = Rect()
        val outline = Outline().also { view.outlineProvider.getOutline(view, it) }
        assertTrue(outline.getRect(rect))
        assertEquals(Rect(0, 0, 100, 50), rect)
        assertEquals(Look.radius.toFloat(), outline.radius)

        val inside = ImageView(activity)
        CoverView(activity, null).addView(inside)
        val clipped = inside.clipToOutline
        loaded { ImageLoader.loadThumbnail("//p/a", inside) }
        assertEquals(clipped, inside.clipToOutline)
    }

    @Test
    fun loadsPostersAndAvatars() {
        val view = ImageView(activity)
        val sizes = listOf("@160w_213h_1c", "@320w_426h_1c", "@466w_622h", null, "@480w_640h_1c")
        sizes.forEachIndexed { quality, size ->
            AppController.state().imageQuality = quality
            val url = loaded { ImageLoader.loadPoster("//p/a", view) }.address()
            assertEquals("https://p/a" + size?.let { "$it.webp" }.orEmpty(), url)
        }
        assertNull(loaded { ImageLoader.loadPoster("", view) })
        assertNull(loaded { ImageLoader.loadAvatar("", view) })
        val avatar = loaded { ImageLoader.loadAvatar("//p/a", view) }.address()
        assertEquals("https://p/a@240w_240h_1c_1s.webp", avatar)
        val small = loaded { ImageLoader.loadAvatar("//p/a", view, true) }.address()
        assertEquals("https://p/a@96w_96h_1c_1s.webp", small)
    }

    @Test
    fun rebindingTheSamePictureDoesNotLoadItAgain() {
        val fetches = AtomicInteger()
        val started = CountDownLatch(1)
        val gate = CountDownLatch(1)
        val png = ByteArrayOutputStream().also {
            Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        val factory = object : ModelLoaderFactory<GlideUrl, InputStream> {
            override fun build(factories: MultiModelLoaderFactory) =
                object : ModelLoader<GlideUrl, InputStream> {
                    override fun handles(model: GlideUrl) = true

                    override fun buildLoadData(
                        model: GlideUrl,
                        width: Int,
                        height: Int,
                        options: Options
                    ) = ModelLoader.LoadData(
                        model,
                        object : DataFetcher<InputStream> {
                            override fun loadData(
                                priority: Priority,
                                callback: DataFetcher.DataCallback<in InputStream>
                            ) {
                                fetches.incrementAndGet()
                                started.countDown()
                                gate.await(5, TimeUnit.SECONDS)
                                callback.onDataReady(ByteArrayInputStream(png))
                            }

                            override fun cleanup() = Unit

                            override fun cancel() = Unit

                            override fun getDataClass() = InputStream::class.java

                            override fun getDataSource() = DataSource.LOCAL
                        }
                    )
                }

            override fun teardown() = Unit
        }
        Glide.get(app).registry.replace(GlideUrl::class.java, InputStream::class.java, factory)
        try {
            val view = ImageView(activity).apply { layout(0, 0, 200, 100) }

            fun currentRequest() = view.getTag(R.id.glide_custom_view_target_tag) as? Request

            fun waitComplete() {
                val end = System.nanoTime() + 5_000_000_000
                while (currentRequest()?.isComplete != true && System.nanoTime() < end) {
                    Thread.sleep(10)
                    idle()
                }
                assertTrue("picture did not finish loading", currentRequest()?.isComplete == true)
            }
            ImageLoader.loadThumbnail("//p/a", view)
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val first = currentRequest()
            repeat(3) { ImageLoader.loadThumbnail("//p/a", view) }
            assertEquals(1, fetches.get())
            gate.countDown()
            waitComplete()
            assertSame(first, currentRequest())
            ImageLoader.loadThumbnail("//p/a", view)
            idle()
            assertEquals(1, fetches.get())
            assertSame(first, currentRequest())

            ImageLoader.loadThumbnail("//p/b", view)
            waitComplete()
            assertEquals(2, fetches.get())

            AppController.state().imageQuality = 0
            ImageLoader.loadThumbnail("//p/b", view)
            waitComplete()
            assertEquals(3, fetches.get())
        } finally {
            gate.countDown()
            Glide.tearDown()
        }
    }

    @Test
    fun showsTheDefaultAvatar() {
        val view = ImageView(activity)
        val manager = mock(RequestManager::class.java)
        mockStatic(Glide::class.java).use { glide ->
            glide.`when`<Any> { Glide.with(any(Context::class.java)) }.thenReturn(manager)
            ImageLoader.loadDefaultAvatar(view)
            verify(manager, never()).clear(any(View::class.java))
            view.setTag(R.id.glide_custom_view_target_tag, "request")
            ImageLoader.loadDefaultAvatar(view)
            verify(manager).clear(view)
        }
        assertEquals(R.mipmap.default_avatar, shadowOf(view.drawable).createdFromResId)
    }

    private fun cell(layout: Int = R.layout.cell_video, parent: ViewGroup = root) =
        object : Card<Any>(parent, layout) {
            override fun bind(item: Any) = Unit
        }.itemView

    /** A cell made ahead of time has not met its list yet. */
    private fun View.isStashed() = layoutParams !is LinearLayout.LayoutParams

    @Test
    fun takesCellsMadeAheadOfTime() {
        assertFalse(cell().isStashed())
        val other = ContextThemeWrapper(app, R.style.Theme_Blbl_NoActionBar)
        CellStash.start(activity)
        val worker = Thread.getAllStackTraces().keys.last { it.name == "cells" }
        val looper = shadowOf((worker as android.os.HandlerThread).looper)
        looper.idle()
        val cells = List(24) { cell() }
        assertTrue(cells.all { it.isStashed() })
        assertEquals(24, cells.toSet().size)
        looper.idle()
        assertTrue(cell().isStashed())
        assertFalse(cell(R.layout.cell_folder).isStashed())
        assertFalse(cell(parent = LinearLayout(other)).isStashed())
        CellStash.stop(Robolectric.buildActivity(AppCompatActivity::class.java).get())
        looper.idle()
        assertTrue(cell().isStashed())
        CellStash.stop(activity)
        assertFalse(cell().isStashed())
    }

    @Test
    fun marksActions() {
        val view = ImageView(activity)
        UiSupport.tint(view, true)
        assertEquals(activity.getColor(R.color.pink), view.imageTintList?.defaultColor)
        UiSupport.tint(view, false)
        assertTrue(checkNotNull(view.imageTintList).isStateful)
    }

    @Test
    fun growsTheFocusedCard() {
        Look.apply(activity)
        val wide = View(activity).apply { layout(0, 0, 1000, 50) }
        val narrow = View(activity).apply { layout(0, 0, 100, 50) }
        for ((view, scale) in listOf(wide to 1 + Look.px(24) / 1000f, narrow to 1.08f)) {
            TvMotion.focus(view, true)
            idle()
            assertEquals(scale, view.scaleX, .001f)
            assertEquals(scale, view.scaleY, .001f)
            TvMotion.focus(view, false)
            idle()
            assertEquals(1f, view.scaleX, 0f)
        }
        Look.focus = Look.OUTLINE
        TvMotion.focus(wide, true)
        idle()
        assertEquals(1f, wide.scaleX, 0f)
    }

    private fun button() = View(activity).apply {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    private fun press(view: View, key: Int, action: Int = KeyEvent.ACTION_DOWN) =
        view.dispatchKeyEvent(KeyEvent(action, key))

    @Test
    fun directionKeysLeaveAField() {
        val sides = List(4) { button() }
        val field = EditText(activity).apply { setText("ab") }
        val row = LinearLayout(activity)
        val size = LinearLayout.LayoutParams(100, 100)
        listOf(sides[0], field, sides[1]).forEach {
            row.addView(it, LinearLayout.LayoutParams(size))
        }
        root.addView(sides[2], LinearLayout.LayoutParams(300, 100))
        root.addView(row)
        root.addView(sides[3], LinearLayout.LayoutParams(300, 100))
        idle()
        FieldFocus.letLeave(field, null)

        fun after(key: Int, cursor: Int, action: Int = KeyEvent.ACTION_DOWN): Int {
            field.requestFocus()
            field.setSelection(cursor)
            press(field, key, action)
            return sides.indexOf(root.findFocus())
        }
        assertEquals(0, after(KeyEvent.KEYCODE_DPAD_LEFT, 0))
        assertEquals(-1, after(KeyEvent.KEYCODE_DPAD_LEFT, 1))
        assertEquals(1, after(KeyEvent.KEYCODE_DPAD_RIGHT, 2))
        assertEquals(-1, after(KeyEvent.KEYCODE_DPAD_RIGHT, 1))
        assertEquals(2, after(KeyEvent.KEYCODE_DPAD_UP, 1))
        assertEquals(3, after(KeyEvent.KEYCODE_DPAD_DOWN, 1))
        assertEquals(-1, after(KeyEvent.KEYCODE_DPAD_DOWN, 1, KeyEvent.ACTION_UP))
        assertEquals(-1, after(KeyEvent.KEYCODE_A, 1))

        val host = mock(MainActivity::class.java)
        FieldFocus.letLeave(field, host)
        assertEquals(3, after(KeyEvent.KEYCODE_DPAD_DOWN, 1))
        `when`(host.onKeyDown(anyInt(), any<KeyEvent>() ?: KeyEvent(0, 0))).thenReturn(true)
        assertEquals(-1, after(KeyEvent.KEYCODE_DPAD_DOWN, 1))
        root.removeView(sides[3])
        FieldFocus.letLeave(field, null)
        assertEquals(-1, after(KeyEvent.KEYCODE_DPAD_DOWN, 1))
    }

    /** Rows of 50 px, half of them with an inner focus target, in a list of 200 px. */
    private fun list(count: Int = 40): RecyclerView = RecyclerView(activity).apply {
        layoutManager = LinearLayoutManager(activity)
        itemAnimator = null
        adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = count

            override fun getItemViewType(position: Int) = position % 2

            override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder {
                val row = if (type == 0) button() else FrameLayout(activity)
                val inner = button().apply { id = R.id.click_view }
                (row as? FrameLayout)?.addView(inner, 100, 50)
                row.layoutParams = RecyclerView.LayoutParams(100, 50)
                return object : RecyclerView.ViewHolder(row) {}
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
        }
        root.addView(this, 100, 200)
    }

    private fun RecyclerView.focusedRow() = focusedChild?.let { getChildAdapterPosition(it) }

    @Test
    fun hearsALongPress() {
        val list = list()
        val pressed = mutableListOf<Int>()
        LongPress.onRows(list) { pressed.add(it) && it == 1 }
        idle()
        val rows = (0..1).map { checkNotNull(list.findViewHolderForAdapterPosition(it)).itemView }
        assertFalse(rows[0].performLongClick())
        assertTrue(rows[1].findViewById<View>(R.id.click_view).performLongClick())
        list.adapter = null
        assertFalse(rows[1].findViewById<View>(R.id.click_view).performLongClick())
        assertEquals(listOf(0, 1), pressed)
    }

    @Test
    fun focusesTheRowOnceItExists() {
        val list = list()
        RecyclerFocus.request(list, 30)
        assertNull(list.focusedRow())
        idle()
        assertEquals(30, list.focusedRow())
        RecyclerFocus.request(list, 3)
        RecyclerFocus.request(list, 5)
        idle()
        assertEquals(5, list.focusedRow())
        RecyclerFocus.request(list, 9)
        RecyclerFocus.cancel(list)
        idle()
        assertNotSame(9, list.focusedRow())
        RecyclerFocus.request(list, 40)
        RecyclerFocus.request(list, -1)
        RecyclerFocus.request(RecyclerView(activity), 0)
        idle()
    }

    @Test
    fun focusWaitsForTheList() {
        val list = list()
        list.visibility = View.INVISIBLE
        idle()
        RecyclerFocus.request(list, 1)
        idle()
        assertNull(list.focusedRow())
        list.visibility = View.VISIBLE
        list.requestLayout()
        idle()
        assertEquals(1, list.focusedRow())

        list.clearFocus()
        root.removeView(list)
        RecyclerFocus.request(list, 2)
        root.addView(list, 100, 200)
        idle()
        assertEquals(2, list.focusedRow())
        RecyclerFocus.request(list, 3)
        root.removeView(list)
        root.addView(list, 100, 200)
        idle()
        assertNotSame(3, list.focusedRow())
    }

    @Test
    fun aHeldKeyDoesNotOutrunTheList() {
        val focused = mock(View::class.java)
        val list = mock(RecyclerView::class.java)
        val still = mock(RecyclerView::class.java)
        val group = mock(ViewGroup::class.java)
        val chain = listOf<ViewParent?>(still, group, list, null)
        `when`(focused.parent).thenReturn(chain[0])
        chain.zipWithNext { parent, next -> `when`(checkNotNull(parent).parent).thenReturn(next) }
        `when`(focused.width).thenReturn(7)
        `when`(focused.height).thenReturn(8)
        RecyclerFocus.catchUp(null)
        RecyclerFocus.catchUp(focused)
        assertEquals(0, calls(focused, "requestRectangleOnScreen").size)
        `when`(list.scrollState).thenReturn(RecyclerView.SCROLL_STATE_SETTLING)
        RecyclerFocus.catchUp(focused)
        verify(list).stopScroll()
        verify(still, never()).stopScroll()
        val shown = listOf(listOf(Rect(0, 0, 7, 8), true))
        assertEquals(shown, calls(focused, "requestRectangleOnScreen"))

        val dialog = Dialog(activity)
        RecyclerFocus.catchUpIn(dialog)
        dialog.setContentView(button())
        dialog.show()
        val key = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)
        assertFalse(dialog.dispatchKeyEvent(key))
        dialog.dismiss()
    }
}
