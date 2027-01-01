package com.xx.blbl.ui.view.exoplayer

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.ImageView
import com.xx.blbl.R
import kotlin.math.abs
import kotlin.math.sqrt

/** Measures rendered control-bar icons at 1080p (px80 = 80 px), without the circle background. */
abstract class PlayerIconTestBase : PlayerViewTest() {
    protected class IconShape(
        val width: Int,
        val height: Int,
        val wPct: Double,
        val hPct: Double,
        val dxBbox: Double,
        val dyBbox: Double,
        val dxMass: Double,
        val dyMass: Double,
        val medRun: Double,
        val ink: Double
    )

    protected val bar: MyPlayerControlView
        get() = controls as MyPlayerControlView

    protected val iconSize: Int
        get() = app.resources.getDimensionPixelSize(R.dimen.px80)

    protected fun renderIcon(id: Int, focused: Boolean = false): Bitmap {
        val v = find<ImageView>(id)
        val oldBg = v.background
        val oldVis = v.visibility
        val oldTint = v.imageTintList
        val oldBounds = intArrayOf(v.left, v.top, v.right, v.bottom)
        try {
            v.clearFocus()
            v.scaleX = 1f
            v.scaleY = 1f
            v.visibility = View.VISIBLE
            v.background = null
            if (focused) {
                val colors = checkNotNull(app.getColorStateList(R.color.tv_on_dark))
                val black =
                    colors.getColorForState(intArrayOf(android.R.attr.state_focused), Color.BLACK)
                v.imageTintList = ColorStateList.valueOf(black)
            }
            val spec = View.MeasureSpec.makeMeasureSpec(iconSize, View.MeasureSpec.EXACTLY)
            v.measure(spec, spec)
            v.layout(0, 0, iconSize, iconSize)
            val bmp = Bitmap.createBitmap(iconSize, iconSize, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bmp))
            return bmp
        } finally {
            v.imageTintList = oldTint
            v.background = oldBg
            v.visibility = oldVis
            v.scaleX = 1f
            v.scaleY = 1f
            v.layout(oldBounds[0], oldBounds[1], oldBounds[2], oldBounds[3])
        }
    }

    protected fun measureIcon(bmp: Bitmap): IconShape {
        val side = bmp.width
        val pixels = IntArray(side * side)
        bmp.getPixels(pixels, 0, side, 0, 0, side, side)
        val mask = BooleanArray(side * side) { (pixels[it] ushr 24) >= 128 }
        val xs = mutableListOf<Int>()
        val ys = mutableListOf<Int>()
        mask.forEachIndexed { i, on ->
            if (on) {
                xs.add(i % side)
                ys.add(i / side)
            }
        }
        require(xs.isNotEmpty()) { "icon rendered empty" }
        val x0 = xs.min()
        val x1 = xs.max()
        val y0 = ys.min()
        val y1 = ys.max()
        var totalW = 0.0
        var wx = 0.0
        var wy = 0.0
        for (y in 0 until side) {
            for (x in 0 until side) {
                val w = (pixels[y * side + x] ushr 24) / 255.0
                totalW += w
                wx += w * (x + 0.5)
                wy += w * (y + 0.5)
            }
        }
        val runs = mutableListOf<Int>()
        for (y in 0 until side) runs += runsIn(mask.copyOfRange(y * side, (y + 1) * side))
        for (x in 0 until side) runs += runsIn(BooleanArray(side) { mask[it * side + x] })
        val shortRuns = runs.filter { it <= 14 }.sorted()
        val med = if (shortRuns.isEmpty()) {
            0.0
        } else {
            val mid = shortRuns.size / 2
            if (shortRuns.size % 2 == 1) {
                shortRuns[mid].toDouble()
            } else {
                (shortRuns[mid - 1] + shortRuns[mid]) / 2.0
            }
        }
        return IconShape(
            width = x1 - x0 + 1,
            height = y1 - y0 + 1,
            wPct = 100.0 * (x1 - x0 + 1) / side,
            hPct = 100.0 * (y1 - y0 + 1) / side,
            dxBbox = (x0 + x1 + 1) / 2.0 - side / 2.0,
            dyBbox = (y0 + y1 + 1) / 2.0 - side / 2.0,
            dxMass = wx / totalW - side / 2.0,
            dyMass = wy / totalW - side / 2.0,
            medRun = med,
            ink = totalW
        )
    }

    private fun runsIn(line: BooleanArray): List<Int> {
        val out = mutableListOf<Int>()
        var cur = 0
        for (on in line) {
            if (on) {
                cur++
            } else if (cur > 0) {
                out.add(cur)
                cur = 0
            }
        }
        if (cur > 0) out.add(cur)
        return out
    }

    /** Fraction of the ink bounding-box border pixels that carry ink (high for box frames). */
    protected fun frameCoverage(bmp: Bitmap): Double {
        val side = bmp.width
        val on = BooleanArray(side * side) { bmp.getPixel(it % side, it / side) ushr 24 >= 128 }
        val xs = on.indices.filter { on[it] }.map { it % side }
        val ys = on.indices.filter { on[it] }.map { it / side }
        val x0 = xs.min()
        val x1 = xs.max()
        val y0 = ys.min()
        val y1 = ys.max()
        var hit = 0
        var total = 0
        for (x in x0..x1) {
            for (y in intArrayOf(y0, y1)) {
                total++
                if (on[y * side + x]) hit++
            }
        }
        for (y in y0..y1) {
            for (x in intArrayOf(x0, x1)) {
                total++
                if (on[y * side + x]) hit++
            }
        }
        return hit.toDouble() / total
    }

    /** Alpha-composites over [bg] so luma never sees transparent pixel RGB, then scales to 1/4. */
    protected fun quarterPatch(bmp: Bitmap, bg: Int = Color.rgb(60, 62, 66)): DoubleArray {
        val comp = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(comp)
        c.drawColor(bg)
        c.drawBitmap(bmp, 0f, 0f, null)
        val side = bmp.width / 4
        val small = Bitmap.createScaledBitmap(comp, side, side, true)
        val start = (side - 14) / 2
        val out = DoubleArray(14 * 14)
        for (y in 0 until 14) {
            for (x in 0 until 14) {
                val p = small.getPixel(start + x, start + y)
                val luma = 299 * Color.red(p) + 587 * Color.green(p) + 114 * Color.blue(p)
                out[y * 14 + x] = luma / 1000.0
            }
        }
        return out
    }

    /** Correlation of detail after removing 3x3 local mean (circle/background glow removed). */
    protected fun detailNcc(a: DoubleArray, b: DoubleArray, shift: Int = 1): Double {
        val ha = highPass(a)
        val hb = highPass(b)
        val n = 12
        var best = -1.0
        for (dy in -shift..shift) {
            for (dx in -shift..shift) {
                val va = mutableListOf<Double>()
                val vb = mutableListOf<Double>()
                for (y in maxOf(0, dy) until minOf(n, n + dy)) {
                    for (x in maxOf(0, dx) until minOf(n, n + dx)) {
                        va.add(ha[y * n + x])
                        vb.add(hb[(y - dy) * n + (x - dx)])
                    }
                }
                val ma = va.average()
                val mb = vb.average()
                var dot = 0.0
                var da = 0.0
                var db = 0.0
                for (i in va.indices) {
                    val sa = va[i] - ma
                    val sb = vb[i] - mb
                    dot += sa * sb
                    da += sa * sa
                    db += sb * sb
                }
                val denom = sqrt(da * db)
                val r = if (denom > 1e-6) dot / denom else 0.0
                if (r > best) best = r
            }
        }
        return best
    }

    private fun highPass(p: DoubleArray): DoubleArray {
        val out = DoubleArray(12 * 12)
        for (y in 0 until 12) {
            for (x in 0 until 12) {
                var sum = 0.0
                for (dy in 0..2) {
                    for (dx in 0..2) sum += p[(y + dy) * 14 + (x + dx)]
                }
                out[y * 12 + x] = p[(y + 1) * 14 + (x + 1)] - sum / 9.0
            }
        }
        return out
    }

    protected fun assertCentered(shape: IconShape, tolerance: Double) {
        assert(abs(shape.dxMass) <= tolerance && abs(shape.dyMass) <= tolerance) {
            "mass offset (${shape.dxMass}, ${shape.dyMass}) exceeds $tolerance"
        }
    }
}
