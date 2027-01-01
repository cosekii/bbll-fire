package com.xx.blbl.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.View
import android.widget.TextView
import com.xx.blbl.R
import com.xx.blbl.ui.dialog.AccountDialog
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

/** AccountDialog text stays at or above 4.5:1 (U9) on its real rendered background. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccountDialogContrastTest : ScreenTest() {
    private fun openAccount(): AccountDialog {
        account.signedIn = true
        account.userId = 5
        account.nickname = "Ann"
        account.vipLabel = "VIP"
        account.userLevel = 6
        account.coinBalance = 12.5f
        return AccountDialog(activity).apply { show() }
    }

    /** Draws the shown dialog over [page] with the theme's window dim applied. */
    private fun render(d: AccountDialog, page: Int): Pair<Bitmap, Rect> {
        val decor = checkNotNull(d.window).decorView
        val w = if (decor.width > 0) decor.width else decor.measuredWidth
        val h = if (decor.height > 0) decor.height else decor.measuredHeight
        assertTrue("dialog decor measured ${w}x$h", w > 0 && h > 0)
        val left = (1920 - w) / 2
        val top = (1080 - h) / 2
        val ta = d.context.obtainStyledAttributes(intArrayOf(android.R.attr.backgroundDimAmount))
        val dim = ta.getFloat(0, 0.35f)
        ta.recycle()
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(page)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.argb((255 * dim).roundToInt(), 0, 0, 0))
        canvas.translate(left.toFloat(), top.toFloat())
        decor.draw(canvas)
        return bmp to Rect(left, top, left + w, top + h)
    }

    private fun rectOf(decor: View, child: View, win: Rect): Rect {
        val p = IntArray(2).also { decor.getLocationInWindow(it) }
        val c = IntArray(2).also { child.getLocationInWindow(it) }
        val l = win.left + c[0] - p[0]
        val t = win.top + c[1] - p[1]
        return Rect(l, t, l + child.width, t + child.height)
    }

    private fun luminance(color: Int): Double {
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(Color.red(color)) + 0.7152 * channel(Color.green(color)) +
            0.0722 * channel(Color.blue(color))
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun rgb(c: Int) = "#%06X".format(Locale.ROOT, c and 0xFFFFFF)

    private fun assertSolidSamples(name: String, samples: List<Int>) {
        val r = samples.map { Color.red(it) }
        val g = samples.map { Color.green(it) }
        val b = samples.map { Color.blue(it) }
        assertTrue(
            "$name background samples differ (hit glyphs?): ${samples.map(::rgb)}",
            r.max() - r.min() <= 4 && g.max() - g.min() <= 4 && b.max() - b.min() <= 4
        )
    }

    @Test
    fun signOutLabelContrastIsAtLeast45UnfocusedAndFocusedOnDarkAndBrightPages() {
        val d = openAccount()
        try {
            idle()
            val decor = checkNotNull(d.window).decorView
            val other = d.requireViewById<View>(R.id.button_switch_account)
            val signOut = d.requireViewById<TextView>(R.id.button_sign_out)
            assertTrue(signOut.isShown)
            assertTrue(signOut.text.toString().isNotEmpty())
            val errors = mutableListOf<String>()
            for (page in listOf(Color.rgb(14, 14, 16), Color.WHITE)) {
                val pageHex = rgb(page)
                other.requestFocusFromTouch()
                idle()
                assertTrue("switch-account takes focus first", other.isFocused)
                assertFalse("sign-out not focused before sample", signOut.isFocused)
                val (normalBmp, normalWin) = render(d, page)
                val nr = rectOf(decor, signOut, normalWin)
                val margin = (nr.width() - signOut.paint.measureText(signOut.text.toString())) / 2
                val mx = (margin * 0.4).toInt().coerceAtLeast(6)
                val normalSamples = listOf(
                    normalBmp.getPixel(nr.left + mx, nr.centerY()),
                    normalBmp.getPixel(nr.right - mx, nr.centerY()),
                    normalBmp.getPixel(nr.centerX(), nr.top + 4)
                )
                assertSolidSamples("sign-out unfocused", normalSamples)
                val normalText = signOut.currentTextColor
                val normalRatio = normalSamples.minOf { contrast(normalText, it) }
                println(
                    "SIGN-OUT unfocused page=$pageHex bg=${normalSamples.map(::rgb)} " +
                        "text=${rgb(normalText)} ratio=${"%.2f".format(Locale.ROOT, normalRatio)}"
                )
                if (normalRatio < 4.5) {
                    errors.add(
                        "unfocused on page $pageHex: text ${rgb(normalText)} contrast " +
                            "%.2f < 4.5".format(Locale.ROOT, normalRatio)
                    )
                }

                signOut.requestFocusFromTouch()
                idle()
                assertTrue("sign-out takes focus", signOut.isFocused)
                val (focusBmp, focusWin) = render(d, page)
                val fr = rectOf(decor, signOut, focusWin)
                val focusSamples = listOf(
                    focusBmp.getPixel(fr.left + 12, fr.centerY()),
                    focusBmp.getPixel(fr.right - 12, fr.centerY())
                )
                assertSolidSamples("sign-out focused", focusSamples)
                val focusText = signOut.currentTextColor
                val focusRatio = focusSamples.minOf { contrast(focusText, it) }
                if (focusRatio < 4.5) {
                    errors.add(
                        "focused on page $pageHex: contrast %.2f < 4.5".format(
                            Locale.ROOT,
                            focusRatio
                        )
                    )
                }
            }
            assertTrue(errors.joinToString("\n"), errors.isEmpty())
        } finally {
            d.dismiss()
        }
    }

    @Test
    fun vipAndLevelBadgesHaveAtLeast45WhiteTextContrastAndKeepHueFamilies() {
        val d = openAccount()
        try {
            idle()
            val decor = checkNotNull(d.window).decorView
            val (bmp, win) = render(d, Color.rgb(14, 14, 16))
            val errors = mutableListOf<String>()
            for (id in listOf(R.id.text_vip, R.id.text_level)) {
                val tv = d.requireViewById<TextView>(id)
                assertTrue(
                    "badge $id shown with text",
                    tv.isShown && tv.text.toString().isNotEmpty()
                )
                val r = rectOf(decor, tv, win)
                val samples = listOf(
                    bmp.getPixel(r.left + 5, r.centerY()),
                    bmp.getPixel(r.right - 5, r.centerY())
                )
                assertSolidSamples("badge $id", samples)
                val textColor = tv.currentTextColor
                val ratio = samples.minOf { contrast(textColor, it) }
                val bg = samples.first()
                println(
                    "BADGE $id text=${tv.text} fg=${rgb(textColor)} bg=${samples.map(::rgb)} " +
                        "ratio=${"%.2f".format(Locale.ROOT, ratio)}"
                )
                if (ratio < 4.5) {
                    errors.add(
                        "badge $id contrast %.2f < 4.5 (bg ${rgb(bg)})".format(Locale.ROOT, ratio)
                    )
                }
                if (id == R.id.text_vip) {
                    val pink = Color.red(bg) > Color.blue(bg) && Color.blue(bg) > Color.green(bg)
                    if (!pink) errors.add("VIP badge bg ${rgb(bg)} lost pink hue")
                } else {
                    val red = Color.red(bg) > Color.green(bg) && Color.green(bg) > Color.blue(bg)
                    if (!red) errors.add("level badge bg ${rgb(bg)} lost red hue")
                }
            }
            val signOutText = d.requireViewById<TextView>(R.id.button_sign_out).currentTextColor
            assertTrue(
                "sign-out unfocused label keeps red hue: ${rgb(signOutText)}",
                Color.red(signOutText) > Color.green(signOutText) &&
                    Color.red(signOutText) > Color.blue(signOutText)
            )
            assertTrue(errors.joinToString("\n"), errors.isEmpty())
        } finally {
            d.dismiss()
        }
    }
}
