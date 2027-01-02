package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.ui.search.SearchFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** Focused cells and buttons of the custom date dialog draw whole at 1920x1080, 320dpi. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchDateFocusClipTest : SearchPageTest() {
    @Test
    fun focusedCellsAndButtonsAreNotClippedFlatAt1080p320dpi() {
        val metrics = activity.resources.displayMetrics
        assertEquals(1920, metrics.widthPixels)
        assertEquals(1080, metrics.heightPixels)
        assertEquals(320, metrics.densityDpi)

        preferences.edit().putBoolean("isT9Keyboard", false).commit()
        val page = show(SearchFragment().apply { arguments = bundleOf("keyword" to "cats") })
        answerAll(
            "video" to items(1..2),
            "media_bangumi" to items(3..3),
            "live_room" to items(4..4)
        )
        page.view<View>(R.id.button_time).performClick()
        idle()
        val presets = dialog() as AlertDialog
        presets.listView.performItemClick(null, 6, 6L)
        idle()
        val found = dialog()
        assertTrue(found is AlertDialog && found.isShowing)
        val dateDialog = checkNotNull(found) as AlertDialog
        val root = checkNotNull(dateDialog.window).decorView

        val cells = listOf(
            R.id.start_year to R.dimen.px16,
            R.id.start_month to R.dimen.px16,
            R.id.start_day to R.dimen.px16,
            R.id.end_year to R.dimen.px16,
            R.id.end_month to R.dimen.px16,
            R.id.end_day to R.dimen.px16
        )
        val tested = mutableSetOf<View>()
        val errors = mutableListOf<String>()
        for ((id, radiusId) in cells) {
            val name = root.resources.getResourceEntryName(id)
            val cell = root.findViewById<TextView>(id)
            tested.add(cell)
            cell.requestFocusFromTouch()
            idle()
            if (!cell.isFocused) errors.add("$name did not take focus")
            if (cell.scaleY <= 1f) errors.add("$name did not grow: scaleY=${cell.scaleY}")
            assertDrawnWhole(root, cell, root.resources.getDimension(radiusId), name, errors)
        }

        val buttons =
            listOf(
                "confirm" to AlertDialog.BUTTON_POSITIVE,
                "cancel" to AlertDialog.BUTTON_NEGATIVE
            )
        for ((label, buttonId) in buttons) {
            val button = dateDialog.getButton(buttonId)
            tested.add(button)
            button.requestFocusFromTouch()
            idle()
            if (!button.isFocused) errors.add("button $label did not take focus")
            val radius = root.resources.getDimension(R.dimen.px22)
            assertDrawnWhole(root, button, radius, "button $label", errors)
        }

        val focusables = mutableListOf<View>()
        collectFocusable(root, focusables)
        assertEquals("所有可聚焦控件都检查过了", tested.size, focusables.size)
        assertEquals(tested.toSet(), focusables.toSet())
        idle()
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    private fun collectFocusable(view: View, out: MutableList<View>) {
        if (view.isFocusable && view.visibility == View.VISIBLE) out.add(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collectFocusable(view.getChildAt(i), out)
        }
    }

    private fun assertDrawnWhole(
        root: View,
        target: View,
        radiusPx: Float,
        name: String,
        errors: MutableList<String>
    ) {
        val dLoc = IntArray(2).also(root::getLocationInWindow)
        val chain = mutableListOf<View>()
        var current: View? = target
        while (current != null) {
            chain.add(current)
            if (current === root) break
            current = current.parent as? View
        }
        val origins = HashMap<View, FloatArray>()
        origins[root] = floatArrayOf(dLoc[0].toFloat(), dLoc[1].toFloat())
        for (i in chain.size - 2 downTo 0) {
            val child = chain[i]
            val parent = chain[i + 1] as ViewGroup
            assertEquals(1f, parent.scaleX, 0.001f)
            assertEquals(1f, parent.scaleY, 0.001f)
            val po = origins.getValue(parent)
            val cx = po[0] + child.left - parent.scrollX
            val cy = po[1] + child.top - parent.scrollY
            origins[child] = floatArrayOf(cx, cy)
        }

        val o = origins.getValue(target)
        val w = target.width.toFloat()
        val h = target.height.toFloat()
        val scaled = RectF(
            o[0] + (w - w * target.scaleX) / 2,
            o[1] + (h - h * target.scaleY) / 2,
            o[0] + (w + w * target.scaleX) / 2,
            o[1] + (h + h * target.scaleY) / 2
        )
        var clipL = Float.NEGATIVE_INFINITY
        var clipT = Float.NEGATIVE_INFINITY
        var clipR = Float.POSITIVE_INFINITY
        var clipB = Float.POSITIVE_INFINITY
        for (i in 1 until chain.size) {
            val g = chain[i] as ViewGroup
            if (!g.clipChildren) continue
            val go = origins.getValue(g)
            val pl = if (g.clipToPadding) g.paddingLeft else 0
            val pt = if (g.clipToPadding) g.paddingTop else 0
            val pr = if (g.clipToPadding) g.paddingRight else 0
            val pb = if (g.clipToPadding) g.paddingBottom else 0
            clipL = maxOf(clipL, go[0] + pl)
            clipT = maxOf(clipT, go[1] + pt)
            clipR = minOf(clipR, go[0] + g.width - pr)
            clipB = minOf(clipB, go[1] + g.height - pb)
        }
        println(
            "FOCUS-CLIP $name scaleY=${target.scaleY} scaled=$scaled clip=[$clipL, $clipT, $clipR, $clipB]"
        )
        if (clipL > scaled.left + 0.5f || clipT > scaled.top + 0.5f ||
            clipR < scaled.right - 0.5f || clipB < scaled.bottom - 0.5f
        ) {
            val parents = chain.drop(1).joinToString {
                "${it.javaClass.simpleName}(clip=${(it as? ViewGroup)?.clipChildren})"
            }
            errors.add(
                "$name 放大后被祖先裁切: scaled=$scaled clip=[$clipL, $clipT, $clipR, $clipB] $parents"
            )
        }

        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(14, 14, 16))
        root.draw(Canvas(bmp))
        val local = RectF(
            scaled.left - dLoc[0],
            scaled.top - dLoc[1],
            scaled.right - dLoc[0],
            scaled.bottom - dLoc[1]
        )
        var minWhiteY = Int.MAX_VALUE
        var maxWhiteY = Int.MIN_VALUE
        val colStart = (local.left + local.width() * 0.45f).toInt()
        val colEnd = (local.left + local.width() * 0.55f).toInt()
        val yMin = (local.top - 24).toInt().coerceAtLeast(0)
        val yMax = (local.bottom + 24).toInt().coerceAtMost(bmp.height - 1)
        for (x in colStart..colEnd) {
            for (y in yMin..yMax) {
                if (isWhite(bmp.getPixel(x, y))) {
                    minWhiteY = minOf(minWhiteY, y)
                    maxWhiteY = maxOf(maxWhiteY, y)
                }
            }
        }
        println(
            "FOCUS-PIXELS $name drawnY=[$minWhiteY, $maxWhiteY] " +
                "expectedY=[${local.top}, ${local.bottom}]"
        )
        if (minWhiteY == Int.MAX_VALUE || minWhiteY - local.top !in 0.0f..2.0f ||
            local.bottom - maxWhiteY !in 0.0f..2.0f
        ) {
            errors.add(
                "$name 画出的白底上下边与放大尺寸不符: drawn=[$minWhiteY, $maxWhiteY] " +
                    "expected=[${local.top}, ${local.bottom}]"
            )
        }
        val inset = radiusPx * target.scaleY * 0.2f
        val corners = listOf(
            local.left + inset to local.top + inset,
            local.right - inset to local.top + inset,
            local.left + inset to local.bottom - inset,
            local.right - inset to local.bottom - inset
        )
        for ((cx, cy) in corners) {
            if (isWhite(bmp.getPixel(cx.toInt(), cy.toInt()))) {
                errors.add("$name 圆角处 ($cx, $cy) 变成直角实心")
            }
        }
    }

    private fun isWhite(color: Int): Boolean =
        Color.red(color) >= 245 && Color.green(color) >= 245 && Color.blue(color) >= 245
}
