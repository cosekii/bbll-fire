package com.xx.blbl.platform

import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import com.xx.blbl.R
import com.xx.blbl.ui.adapter.ItemClickCallback
import com.xx.blbl.ui.adapter.ItemFocusCallback
import com.xx.blbl.ui.holder.SeriesCardViewHolder
import com.xx.blbl.ui.holder.VideoCardViewHolder

/** Small view helpers of the recovered Java. */
object UiSupport {
    @JvmStatic
    fun inflate(
        parent: ViewGroup,
        @Suppress("unused") parameter: String,
        layout: Int,
        root: ViewGroup?,
        attach: Boolean
    ): View = (if (attach) null else CellStash.take(parent.context, layout))
        ?: LayoutInflater.from(parent.context).inflate(layout, root, attach)

    @JvmStatic
    fun videoHolder(view: View, click: ItemClickCallback?, focus: ItemFocusCallback?) =
        VideoCardViewHolder(view, click, false, focus)

    @JvmStatic
    fun seriesHolder(view: View, click: ItemClickCallback?, focus: ItemFocusCallback?) =
        SeriesCardViewHolder(view, click, focus)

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
