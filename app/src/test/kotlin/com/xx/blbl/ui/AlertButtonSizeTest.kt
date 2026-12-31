package com.xx.blbl.ui

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.R
import com.xx.blbl.ui.dialog.askForText
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Every AlertDialog button (TvAlertButton) is U1 body size and neither wraps nor clips. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlertButtonSizeTest : ScreenTest() {
    @Test
    fun everyAlertDialogButtonIs30pxAndNeitherWrapsNorClips() {
        val expected = activity.resources.getDimension(R.dimen.px30)
        val cases: List<Pair<String, () -> Dialog>> = listOf(
            "removal" to {
                AlertDialog.Builder(activity)
                    .setTitle("从列表移除这一条？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("移除", null)
                    .show()
            },
            "forget_search" to {
                AlertDialog.Builder(activity)
                    .setTitle("删除搜索记录「影视飓风」？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("删除", null)
                    .show()
            },
            "agreement" to {
                AlertDialog.Builder(activity)
                    .setTitle(R.string.user_agree_title)
                    .setMessage(R.string.user_agree)
                    .setNegativeButton(R.string.reject, null)
                    .setPositiveButton(R.string.accept, null)
                    .show()
            },
            "text_prompt_plain" to Dialog@{
                activity.askForText("搜索影视飓风的视频", "") {}
                return@Dialog checkNotNull(dialog())
            },
            "text_prompt_danmaku" to Dialog@{
                activity.askForText("发送弹幕", "", "样式：滚动、橙色" to {}) {}
                return@Dialog checkNotNull(dialog())
            },
            "verification" to {
                AlertDialog.Builder(activity)
                    .setTitle(R.string.playback_verification_title)
                    .setMessage(R.string.playback_verification_message)
                    .setNegativeButton(R.string.playback_back_to_list, null)
                    .setNeutralButton(R.string.playback_try_again, null)
                    .setPositiveButton(R.string.playback_open_bilibili, null)
                    .show()
            },
            "coins_choice" to {
                AlertDialog.Builder(activity)
                    .setTitle(R.string.give_coin)
                    .setSingleChoiceItems(R.array.give_coin_number, 1) { _, _ -> }
                    .setPositiveButton(R.string.confirm, null)
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            },
            "phone_page" to {
                AlertDialog.Builder(activity)
                    .setTitle("手机投放与输入")
                    .setPositiveButton("知道了", null)
                    .show()
            }
        )
        val outDir = File("build/dialog_renders")
        outDir.mkdirs()
        val errors = mutableListOf<String>()
        val table =
            mutableListOf("case\tstate\tid\ttext\ttextSize\tlineCount\tw\th\ttextW\tavail\tink")

        for ((name, open) in cases) {
            ShadowDialog.reset()
            val d = open()
            idle()
            val root = checkNotNull(d.window).decorView
            val specW = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.AT_MOST)
            val specH = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST)
            root.measure(specW, specH)
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
            savePng(root, File(outDir, "$name.png"))

            val buttons = buttonsOf(root)
            if (buttons.isEmpty()) errors.add("$name: no buttons")
            for (button in buttons) {
                val label = button.text.toString()
                if (kotlin.math.abs(button.textSize - expected) > 0.01f) {
                    errors.add(
                        "$name '$label' textSize expected:<$expected> but was:<${button.textSize}>"
                    )
                }
                checkFit(name, button, "normal", errors)
                val ink = inkBox(button)?.joinToString(",") ?: ""
                table.add(
                    "$name\tnormal\t${button.id}\t$label\t${button.textSize}\t" +
                        "${button.lineCount}\t${button.width}\t${button.height}\t" +
                        "${button.paint.measureText(label)}\t" +
                        "${button.width - button.paddingLeft - button.paddingRight}\t$ink"
                )
            }
            // Focused button turns white with dark text; its width must still fit on one line.
            buttons.lastOrNull()?.requestFocus()
            idle()
            for (button in buttons) {
                checkFit(name, button, "focused", errors)
                val label = button.text.toString()
                table.add(
                    "$name\tfocused\t${button.id}\t$label\t${button.textSize}\t" +
                        "${button.lineCount}\t${button.width}\t${button.height}\t" +
                        "${button.paint.measureText(label)}\t" +
                        "${button.width - button.paddingLeft - button.paddingRight}\t"
                )
            }
            savePng(root, File(outDir, "${name}_focused.png"))
            d.dismiss()
        }
        File(outDir, "sizes.tsv").writeText(table.joinToString("\n") + "\n")
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    private fun buttonsOf(root: View): List<Button> =
        listOf(android.R.id.button3, android.R.id.button2, android.R.id.button1)
            .mapNotNull { id -> root.findViewById<Button>(id) }
            .filter { it.visibility == View.VISIBLE && it.text.isNotEmpty() }

    private fun checkFit(name: String, button: Button, state: String, errors: MutableList<String>) {
        val label = button.text.toString()
        if (button.lineCount != 1) {
            errors.add("$name [$state] '$label' lineCount=${button.lineCount}")
        }
        val avail = button.width - button.paddingLeft - button.paddingRight
        val textW = button.paint.measureText(label)
        if (textW > avail + 0.5f) {
            errors.add("$name [$state] '$label' textW=$textW > avail=$avail")
        }
        if (button.height < 72) {
            errors.add("$name [$state] '$label' height=${button.height} < 72")
        }
        if (state == "normal") {
            val ink = inkBox(button)
            if (ink == null) {
                errors.add("$name '$label' no ink")
            } else {
                val (x0, y0, x1, y1) = ink
                if (x0 < 8 || x1 >= button.width - 8 || y0 < 2 || y1 >= button.height - 2) {
                    errors.add(
                        "$name '$label' ink [$x0,$y0,$x1,$y1] touches edge of ${button.width}x${button.height}"
                    )
                }
            }
        }
    }

    private fun inkBox(button: Button): IntArray? {
        val bmp = Bitmap.createBitmap(button.width, button.height, Bitmap.Config.ARGB_8888)
        button.draw(Canvas(bmp))
        var x0 = bmp.width
        var y0 = bmp.height
        var x1 = -1
        var y1 = -1
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                if (Color.alpha(bmp.getPixel(x, y)) > 128) {
                    if (x < x0) x0 = x
                    if (y < y0) y0 = y
                    if (x > x1) x1 = x
                    if (y > y1) y1 = y
                }
            }
        }
        return if (x1 >= x0) intArrayOf(x0, y0, x1, y1) else null
    }

    private fun savePng(view: View, file: File) {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
