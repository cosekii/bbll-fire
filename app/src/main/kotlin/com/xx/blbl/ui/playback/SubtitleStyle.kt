package com.xx.blbl.ui.playback

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.accessibility.CaptioningManager
import android.view.accessibility.CaptioningManager.CaptionStyle
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.content.res.ResourcesCompat
import com.xx.blbl.R

/** Default caption box on text_subtitle; the system caption style wins while it is enabled. */
internal object SubtitleStyle {
    fun apply(view: TextView) {
        val context = view.context
        val manager = context.getSystemService<CaptioningManager>()
        val style = manager?.takeIf { it.isEnabled }?.userStyle
        view.typeface = style?.typeface ?: themeTypeface(context)
        if (style == null) {
            view.setTextColor(ContextCompat.getColor(context, R.color.white))
            view.setBackgroundResource(R.drawable.subtitle_bg)
            view.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            return
        }
        view.setTextColor(style.foregroundColor)
        val background =
            if (Color.alpha(style.windowColor) > 0) style.windowColor else style.backgroundColor
        view.background = GradientDrawable().apply {
            setColor(background)
            cornerRadius = view.resources.getDimension(R.dimen.px15)
        }
        val unit = view.textSize / 24f
        val shadow = when (style.edgeType) {
            CaptionStyle.EDGE_TYPE_OUTLINE -> Triple(unit * 4, 0f, 0f)
            CaptionStyle.EDGE_TYPE_DROP_SHADOW -> Triple(unit * 2, unit * 2, unit * 2)
            CaptionStyle.EDGE_TYPE_RAISED -> Triple(unit * 2, -unit * 2, -unit * 2)
            CaptionStyle.EDGE_TYPE_DEPRESSED -> Triple(unit * 2, unit * 2, -unit * 2)
            else -> Triple(0f, 0f, 0f)
        }
        view.setShadowLayer(shadow.first, shadow.second, shadow.third, style.edgeColor)
    }

    private fun themeTypeface(context: Context): Typeface? {
        val attrs = context.obtainStyledAttributes(intArrayOf(android.R.attr.fontFamily))
        val value = attrs.peekValue(0)
        val loaded = when {
            value == null -> null

            Build.VERSION.SDK_INT >= 26 -> attrs.getFont(0)

            value.type == TypedValue.TYPE_REFERENCE && value.resourceId != 0 ->
                ResourcesCompat.getFont(context, value.resourceId)

            else -> null
        }
        val family = attrs.getString(0)
        attrs.recycle()
        return loaded ?: family?.let { Typeface.create(it, Typeface.NORMAL) } ?: Typeface.DEFAULT
    }
}
