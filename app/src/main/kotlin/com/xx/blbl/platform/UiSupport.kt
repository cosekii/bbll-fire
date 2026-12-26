package com.xx.blbl.platform

import android.content.Context
import android.content.res.ColorStateList
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import com.xx.blbl.R

/** Small view helpers. */
object UiSupport {
    /** Pink for an action already taken, otherwise the text colour that follows focus. */
    @JvmStatic
    fun tint(view: ImageView, active: Boolean) {
        val context = view.context
        view.imageTintList = if (active) {
            ColorStateList.valueOf(ContextCompat.getColor(context, R.color.pink))
        } else {
            AppCompatResources.getColorStateList(context, R.color.tv_text)
        }
    }

    @JvmStatic
    fun toast(context: Context, message: String?) =
        Toasts.makeText(context, message, Toast.LENGTH_SHORT).show()
}
