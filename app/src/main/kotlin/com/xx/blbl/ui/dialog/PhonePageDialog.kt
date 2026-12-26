package com.xx.blbl.ui.dialog

import android.util.TypedValue
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.Toasts
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.auth.QrLoginFragment

/** Shows where a phone on the same network can send links and text. */
object PhonePageDialog {
    @JvmStatic
    fun show(activity: MainActivity) {
        val address = activity.castReceiver()?.address()
        if (address == null) {
            Toasts.makeText(activity, "电视没有连上局域网", Toast.LENGTH_SHORT).show()
            return
        }
        val code = ImageView(activity).apply {
            setBackgroundResource(R.drawable.cover_shape)
            clipToOutline = true
            setImageBitmap(QrLoginFragment.qrCode("$address/"))
        }
        val help = "手机连同一个 Wi-Fi，扫码后可以打字搜索、投视频、换画质\n$address"
        val text = TextView(activity).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_PX, Look.px(26).toFloat())
            setTextColor(0xFFD1D1D6.toInt())
            setLineSpacing(Look.px(8).toFloat(), 1f)
            setPadding(0, Look.px(28), 0, 0)
            text = help
        }
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Look.px(40), Look.px(32), Look.px(40), Look.px(8))
            val size = resources.displayMetrics.heightPixels * 2 / 5
            addView(code, size, size)
            addView(text)
        }
        AlertDialog.Builder(activity)
            .setTitle("手机投放与输入")
            .setView(panel)
            .setPositiveButton("知道了", null)
            .show()
    }
}
