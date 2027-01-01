package com.xx.blbl.ui.playback

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.accessibility.CaptioningManager
import android.view.accessibility.CaptioningManager.CaptionStyle
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.xx.blbl.R
import com.xx.blbl.platform.Look

/** Default caption box on text_subtitle; the system caption style wins while it is enabled. */
internal object SubtitleStyle {
    /** App-side readability boost for the default look: 0 off, 1 outline, 2 bold. */
    const val EDGE = "subtitleEdge"

    fun apply(view: TextView) {
        val context = view.context
        val manager = context.getSystemService<CaptioningManager>()
        val style = manager?.takeIf { it.isEnabled }?.userStyle
        // NORMAL clears a fake bold left over from the bold option.
        view.setTypeface(
            style?.typeface ?: AppCompatTextView(view.context).typeface,
            Typeface.NORMAL
        )
        if (style == null) {
            view.setTextColor(ContextCompat.getColor(context, R.color.white))
            view.setBackgroundResource(R.drawable.subtitle_bg)
            view.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            when (Look.prefs(context).getInt(EDGE, 0)) {
                // The radius matches the system's EDGE_TYPE_OUTLINE mapping below.
                1 -> view.setShadowLayer(view.textSize / 6f, 0f, 0f, Color.BLACK)

                // The theme font has no bold face; fake bold paints the strokes wider.
                2 -> view.paint.isFakeBoldText = true
            }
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
}
