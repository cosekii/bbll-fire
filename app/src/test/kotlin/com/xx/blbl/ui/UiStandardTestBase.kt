package com.xx.blbl.ui

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.ColorUtils.calculateContrast
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.round
import org.junit.Assert.assertEquals
import org.junit.Before
import org.robolectric.Robolectric

/** NATIVE 1920x1080 320dpi checks shared by STANDARD U1, U6, U9 and focus walkthrough tests. */
abstract class UiStandardTestBase : ScreenTest() {
    @Before
    fun noTouchMode() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
    }

    protected fun useTheme(theme: Int) {
        controller.pause().stop().destroy()
        preferences.edit().putInt("theme", theme).commit()
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
        val metrics = activity.resources.displayMetrics
        assertEquals(1920, metrics.widthPixels)
        assertEquals(1080, metrics.heightPixels)
        assertEquals(320, metrics.densityDpi)
    }

    protected fun layoutScreen() {
        val decor = activity.window.decorView
        repeat(3) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1920, 1080)
            idle(100)
        }
        decor.layout(0, 0, 1920, 1080)
    }

    private fun rounded(ratio: Double) = round(ratio * 100) / 100

    private fun drawScreen(decor: View, dialog: Dialog?): Bitmap {
        val bitmap = Bitmap.createBitmap(
            decor.width.coerceAtLeast(1),
            decor.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        if (dialog != null) {
            val loc = IntArray(2).also(decor::getLocationInWindow)
            canvas.save()
            canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())
            activity.window.decorView.draw(canvas)
            canvas.restore()
            dialog.window?.decorView?.draw(canvas)
        } else {
            decor.draw(canvas)
        }
        return bitmap
    }

    private fun renderWithout(decor: View, texts: List<TextView>, dialog: Dialog?): Bitmap {
        val colors = texts.map { it.textColors }
        texts.forEach { it.setTextColor(Color.TRANSPARENT) }
        val bitmap = drawScreen(decor, dialog)
        texts.zip(colors).forEach { (text, color) -> text.setTextColor(color) }
        return bitmap
    }

    /** Minimum contrast between [text]'s color and unchanged backdrop pixels beside its glyphs. */
    private fun minContrastOn(
        text: TextView,
        decor: View,
        without: Bitmap,
        withText: Bitmap
    ): Pair<Double, Int> {
        val loc = IntArray(2).also(text::getLocationInWindow)
        val dLoc = IntArray(2).also(decor::getLocationInWindow)
        val left = (loc[0] - dLoc[0] - 4).coerceIn(0, without.width - 1)
        val right = (loc[0] - dLoc[0] + text.width + 4).coerceIn(left + 1, without.width)
        val top = (loc[1] - dLoc[1] - 4).coerceIn(0, without.height - 1)
        val bottom = (loc[1] - dLoc[1] + text.height + 4).coerceIn(top + 1, without.height)
        var min = 99.0
        var bgPixel = Color.WHITE
        var glyphCount = 0
        for (x in left until right) {
            for (y in top until bottom) {
                if (without.getPixel(x, y) == withText.getPixel(x, y)) continue
                glyphCount++
                for (dx in -2..2) {
                    for (dy in -2..2) {
                        val nx = (x + dx).coerceIn(left, right - 1)
                        val ny = (y + dy).coerceIn(top, bottom - 1)
                        val bg = without.getPixel(nx, ny)
                        if (bg != withText.getPixel(nx, ny)) continue
                        val ratio = calculateContrast(text.currentTextColor, bg)
                        if (ratio < min) {
                            min = ratio
                            bgPixel = bg
                        }
                    }
                }
            }
        }
        return (if (glyphCount == 0) -1.0 else min) to bgPixel
    }

    protected fun checkContrast(
        label: String,
        decor: View,
        targets: List<Pair<String, TextView>>,
        errors: MutableList<String>,
        dialog: Dialog? = null
    ) {
        if (dialog == null) layoutScreen()
        val backdrop = renderWithout(decor, targets.map { it.second }, dialog)
        val withText = drawScreen(decor, dialog)
        for ((name, view) in targets) {
            val (ratio, bg) = minContrastOn(view, decor, backdrop, withText)
            val r = rounded(ratio)
            if (ratio < 0) {
                errors.add("$label $name glyphs not found at expected position")
            } else if (r < 4.5) {
                errors.add(
                    "$label $name contrast $r < 4.5 (fg=#%08x bg=#%08x text=%s)".format(
                        view.currentTextColor,
                        bg,
                        view.text.toString().take(12)
                    )
                )
            }
        }
        withText.recycle()
        backdrop.recycle()
    }

    protected fun checkBody(label: String, view: TextView, errors: MutableList<String>) {
        if (view.textSize < 29f) {
            errors.add("$label body ${view.textSize.toInt()}px < 29px")
        }
    }

    /** A focused control's solid highlight must stand out from what surrounds it by at least 3:1. */
    protected fun focusIndicator(
        label: String,
        view: View,
        root: View,
        dialog: Dialog?,
        errors: MutableList<String>
    ) {
        if (!view.isFocused) {
            errors.add("$label focus highlight check skipped: not focused")
            return
        }
        val bg = view.background ?: return
        bg.state = view.drawableState
        val oldBounds = Rect(bg.bounds)
        val bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        bg.setBounds(0, 0, 80, 80)
        val bCanvas = Canvas(bitmap)
        bCanvas.drawColor(Color.BLACK)
        bg.draw(bCanvas)
        val fill = bitmap.getPixel(40, 40)
        bitmap.recycle()
        bg.bounds = oldBounds
        val without = drawScreen(root, dialog)
        val loc = IntArray(2).also(view::getLocationInWindow)
        val rootLoc = IntArray(2).also(root::getLocationInWindow)
        val x = (loc[0] - rootLoc[0] + view.width / 2).coerceIn(0, without.width - 1)
        val y = (loc[1] - rootLoc[1] - 4).coerceIn(0, without.height - 1)
        val ratio = rounded(calculateContrast(fill, without.getPixel(x, y)))
        if (ratio < 3.0) errors.add("$label focus highlight contrast $ratio < 3.0")
        without.recycle()
    }

    /** Scaled rect of [target] must fit inside every clipping ancestor below [root]. */
    protected fun clipProblem(root: View, target: View): String? {
        val rLoc = IntArray(2).also(root::getLocationInWindow)
        val chain = mutableListOf<View>()
        var current: View? = target
        while (current != null) {
            chain.add(current)
            if (current === root) break
            current = current.parent as? View
        }
        val origins = HashMap<View, FloatArray>()
        origins[root] = floatArrayOf(rLoc[0].toFloat(), rLoc[1].toFloat())
        for (i in chain.size - 2 downTo 0) {
            val child = chain[i]
            val parent = chain[i + 1] as ViewGroup
            origins[child] = floatArrayOf(
                origins.getValue(parent)[0] + child.left - parent.scrollX,
                origins.getValue(parent)[1] + child.top - parent.scrollY
            )
        }
        val o = origins.getValue(target)
        val w = target.width.toFloat()
        val h = target.height.toFloat()
        val scaled = RectF(
            o[0] + target.pivotX - target.pivotX * target.scaleX,
            o[1] + target.pivotY - target.pivotY * target.scaleY,
            o[0] + target.pivotX + (w - target.pivotX) * target.scaleX,
            o[1] + target.pivotY + (h - target.pivotY) * target.scaleY
        )
        var clipL = Float.NEGATIVE_INFINITY
        var clipT = Float.NEGATIVE_INFINITY
        var clipR = Float.POSITIVE_INFINITY
        var clipB = Float.POSITIVE_INFINITY
        for (i in 1 until chain.size) {
            val g = chain[i] as? ViewGroup ?: continue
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
        if (clipL > scaled.left + 0.5f || clipT > scaled.top + 0.5f ||
            clipR < scaled.right - 0.5f || clipB < scaled.bottom - 0.5f
        ) {
            return "scaled=$scaled clip=[$clipL,$clipT,$clipR,$clipB] scale=${target.scaleX}"
        }
        return null
    }

    /** Default D-pad navigation in the activity, as in SettingsUiStandardTest. */
    protected fun go(
        from: View,
        direction: Int,
        errors: MutableList<String>,
        label: String
    ): View? {
        val code = when (direction) {
            View.FOCUS_UP -> KeyEvent.KEYCODE_DPAD_UP
            View.FOCUS_DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
            View.FOCUS_LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
            else -> KeyEvent.KEYCODE_DPAD_RIGHT
        }
        val next = from.focusSearch(direction)
        if (activity.onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code))) {
            errors.add("$label: MainActivity swallowed key $code")
        }
        next?.requestFocus()
        idle(150)
        layoutScreen()
        val actual = activity.window.decorView.findFocus()
        if (next != null && actual !== next) {
            errors.add("$label: focusSearch gave ${desc(next)} but focus went to ${desc(actual)}")
        }
        return actual
    }

    protected fun goInDialog(dialog: Dialog, from: View, direction: Int): View? {
        val next = from.focusSearch(direction)
        next?.requestFocus()
        idle(150)
        return checkNotNull(dialog.window).decorView.findFocus()
    }

    protected fun inside(parent: View, child: View?): Boolean {
        var cur = child
        while (cur != null) {
            if (cur === parent) return true
            cur = cur.parent as? View
        }
        return false
    }

    protected fun desc(view: View?): String {
        if (view == null) return "null"
        val name = runCatching { activity.resources.getResourceEntryName(view.id) }
            .getOrDefault("${view.id}")
        return "${view.javaClass.simpleName}#$name"
    }
}
