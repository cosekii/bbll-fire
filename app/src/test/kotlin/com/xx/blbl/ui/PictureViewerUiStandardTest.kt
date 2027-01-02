package com.xx.blbl.ui

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.RequestManager
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.request.target.Target
import com.xx.blbl.model.interaction.CommentPage
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.ui.dialog.CommentsPanel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.MockedStatic
import org.mockito.Mockito.RETURNS_SELF
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.robolectric.annotation.GraphicsMode

/** Comment picture viewer against STANDARD U1, U6, U9 and focus return to the list. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PictureViewerUiStandardTest : UiStandardTestBase() {
    private val wideUrl = "https://p.example/wide.png"
    private val tallUrl = "https://p.example/tall.png"
    private var glideMock: MockedStatic<Glide>? = null
    private var loadedUrl = ""

    @Before
    @Suppress("UNCHECKED_CAST")
    fun fakeGlide() {
        val manager = mock(RequestManager::class.java)
        val builder = mock(RequestBuilder::class.java, RETURNS_SELF)
        val rawBuilder = builder as RequestBuilder<Any>
        val mockGlide = mockStatic(Glide::class.java)
        glideMock = mockGlide
        mockGlide.`when`<RequestManager> { Glide.with(any(View::class.java)) }.thenReturn(manager)
        doAnswer { call ->
            loadedUrl = (call.getArgument<Any>(0) as? GlideUrl)?.toStringUrl().orEmpty()
            builder
        }.`when`(manager).load(any<Any>())
        doAnswer { call ->
            val target = call.getArgument<Target<Any>>(0)
            val picture = if (loadedUrl.contains("tall")) picture(600, 2000) else picture(800, 600)
            target.onResourceReady(picture, null)
            target
        }.`when`(rawBuilder).into(any<Target<Any>>())
    }

    @After
    fun closeGlide() {
        glideMock?.close()
        glideMock = null
        preferences.edit().remove("theme").commit()
    }

    private fun picture(w: Int, h: Int) = BitmapDrawable(
        app.resources,
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
    )

    private fun pressKey(dialog: Dialog, code: Int) {
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        idle(300)
        layoutScreen()
    }

    private fun layoutDialog(dialog: Dialog) {
        val decor = checkNotNull(dialog.window).decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1920, 1080)
        idle(100)
    }

    private fun descendants(view: View): List<View> = listOf(view) + (
        (view as? ViewGroup)?.let { g ->
            (0 until g.childCount).flatMap { descendants(g.getChildAt(it)) }
        }.orEmpty()
        )

    @Test
    fun pictureViewerMeetsStandardAndReturnsFocus() {
        val errors = mutableListOf<String>()
        for ((name, theme) in listOf("dark" to 1, "light" to 2)) {
            useTheme(theme)
            layoutScreen()
            val panel = CommentsPanel(activity, 1).apply { show() }
            idle()
            val comment = """{"rpid":1,"like":12,"ctime":1,"member":{"uname":"user 1"},
                "content":{"message":"看图评论","pictures":[{"img_src":"$wideUrl"},{"img_src":"$tallUrl"}]}}"""
            answer(
                "comments",
                json<BaseResponse<CommentPage>>(
                    """{"data":{"page":{"num":1,"count":1},"replies":[$comment]}}"""
                )
            )
            idle(500)
            val list = columnList(panel)
            list.row(0).requestFocus()
            idle(200)
            pressKey(panel, KeyEvent.KEYCODE_DPAD_CENTER)
            val viewer = dialog()
            if (viewer == null || viewer.javaClass.simpleName != "PictureViewer") {
                errors.add(
                    "$name CENTER on picture comment did not open PictureViewer -> " +
                        "${viewer?.javaClass?.simpleName}"
                )
                panel.dismiss()
                idle(200)
                continue
            }
            val decor = checkNotNull(viewer.window).decorView
            if (decor.width != 1920 || decor.height != 1080) {
                errors.add("$name viewer natural decor size ${decor.width}x${decor.height}")
            }
            layoutDialog(viewer)
            val all = descendants(decor)
            val caption = all.filterIsInstance<TextView>().firstOrNull()
            val scroll = all.filterIsInstance<ScrollView>().firstOrNull()
            val images = all.filterIsInstance<ImageView>()
            val whole = images.getOrNull(0)
            if (caption == null || scroll == null || whole == null) {
                errors.add("$name viewer views missing: caption=$caption scroll=$scroll")
                viewer.dismiss()
                continue
            }
            layoutDialog(viewer)
            if (whole.drawable == null) errors.add("$name whole picture not set synchronously")
            checkBody("$name caption", caption, errors)
            checkContrast("$name wide caption", decor, listOf("caption" to caption), errors, viewer)
            if (!caption.text.toString().startsWith("1 / 2")) {
                errors.add("$name initial caption ${caption.text}")
            }

            // UP and DOWN on a normal picture must not move focus in the comments behind it.
            val panelFocusBefore = panel.window?.decorView?.findFocus()
            pressKey(viewer, KeyEvent.KEYCODE_DPAD_DOWN)
            pressKey(viewer, KeyEvent.KEYCODE_DPAD_UP)
            val panelFocusAfter = panel.window?.decorView?.findFocus()
            if (panelFocusAfter !== panelFocusBefore) {
                errors.add(
                    "$name UP/DOWN in picture viewer moved focus behind it: " +
                        "${desc(panelFocusBefore)} -> ${desc(panelFocusAfter)}"
                )
            }

            pressKey(viewer, KeyEvent.KEYCODE_DPAD_RIGHT)
            if (!caption.text.toString().startsWith("2 / 2")) {
                errors.add("$name RIGHT caption ${caption.text}")
            }
            pressKey(viewer, KeyEvent.KEYCODE_DPAD_RIGHT)
            if (!caption.text.toString().startsWith("2 / 2")) {
                errors.add("$name RIGHT past end ${caption.text}")
            }

            // Tall picture enlarges, scrolls, hides caption, and restores with BACK.
            if (!caption.text.toString().contains("按确定键放大")) {
                errors.add("$name tall prompt missing in ${caption.text}")
            }
            pressKey(viewer, KeyEvent.KEYCODE_DPAD_CENTER)
            layoutDialog(viewer)
            if (!scroll.isShown) errors.add("$name CENTER did not enlarge tall picture")
            if (!caption.text.toString().contains("上下键滚动")) {
                errors.add("$name reading caption ${caption.text}")
            }
            checkContrast(
                "$name enlarged caption",
                decor,
                listOf("caption" to caption),
                errors,
                viewer
            )
            pressKey(viewer, KeyEvent.KEYCODE_DPAD_DOWN)
            repeat(4) {
                decor.draw(Canvas(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)))
                idle(100)
            }
            if (scroll.scrollY <= 0) {
                errors.add(
                    "$name DOWN while reading did not scroll (scrollY=${scroll.scrollY}, " +
                        "scrollH=${scroll.height}, childH=${scroll.getChildAt(0)?.height})"
                )
            }
            if (caption.isVisible) {
                errors.add("$name caption stayed visible after scrolling to read")
            }
            pressKey(viewer, KeyEvent.KEYCODE_BACK)
            if (scroll.isShown) errors.add("$name BACK while reading did not restore whole picture")
            if (!viewer.isShowing) errors.add("$name BACK while reading closed viewer")

            pressKey(viewer, KeyEvent.KEYCODE_BACK)
            idle(500)
            layoutScreen()
            if (viewer.isShowing) errors.add("$name second BACK did not close viewer")
            if (!panel.isShowing) errors.add("$name closing viewer also closed comments panel")
            val backRow = list.findViewHolderForAdapterPosition(0)?.itemView
            if (backRow?.isFocused != true) {
                errors.add(
                    "$name focus after closing viewer is " +
                        "${desc(panel.window?.decorView?.findFocus())}, not row 0"
                )
            }
            panel.dismiss()
            idle(200)
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    private fun column(view: View): ViewGroup =
        (view as ViewGroup).takeIf { it.childCount == 2 } ?: column(view.getChildAt(0))

    private fun columnList(panel: CommentsPanel): RecyclerView =
        column(panel.requireViewById(android.R.id.content)).getChildAt(1) as RecyclerView
}
