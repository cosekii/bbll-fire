package com.xx.blbl.ui.dialog

import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.R
import com.xx.blbl.model.interaction.CommentPage.Comment
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.Look

/** Text whose colour follows the focus of its row. */
internal fun panelText(context: Context, size: Int, color: Int) = TextView(context).apply {
    setTextSize(TypedValue.COMPLEX_UNIT_PX, Look.px(size).toFloat())
    setTextColor(AppCompatResources.getColorStateList(context, color))
}

/** A comment: who wrote it, the text, and the numbers. */
internal class CommentRow(context: Context) : RecyclerView.ViewHolder(LinearLayout(context)) {
    private val avatar = ImageView(context)
    private val name = panelText(context, 24, R.color.tv_on_dark_sub)
    private val message = panelText(context, 29, R.color.tv_on_dark)
    private val numbers = panelText(context, 23, R.color.tv_on_dark_sub)

    init {
        message.setPadding(0, Look.px(8), 0, Look.px(8))
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Look.px(18), 0, 0, 0)
            isDuplicateParentStateEnabled = true
            for (part in listOf(name, message, numbers)) {
                part.isDuplicateParentStateEnabled = true
                addView(part)
            }
        }
        (itemView as LinearLayout).run {
            setPadding(Look.px(24), Look.px(18), Look.px(24), Look.px(18))
            isFocusable = true
            setBackgroundResource(R.drawable.tv_setting_row)
            layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                .apply { topMargin = Look.px(14) }
            addView(avatar, Look.px(60), Look.px(60))
            addView(column, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
    }

    /** The list stays scannable; among replies the text is [whole]. */
    fun bind(comment: Comment, whole: Boolean) {
        val author = comment.member
        val picture = author?.avatar.orEmpty()
        if (picture.isEmpty()) {
            ImageLoader.loadDefaultAvatar(avatar)
        } else {
            ImageLoader.loadAvatar(picture, avatar, true)
        }
        val pinned = if (comment.pinned) "置顶 · " else ""
        val level = author?.level_info?.current_level ?: 0
        val title = "$pinned${comment.name()}  LV$level"
        name.text = title
        message.showWithEmotes(comment.text(), comment.emotes())
        message.maxLines = if (whole) Int.MAX_VALUE else 6
        message.ellipsize = if (whole) null else TextUtils.TruncateAt.END
        val pictures = comment.pictures().size
        numbers.text = listOfNotNull(
            DisplayFormat.relative(comment.ctime, System.currentTimeMillis()),
            (if (comment.action == 1) "已赞 " else "赞 ") + DisplayFormat.count(comment.like),
            "回复 ${comment.rcount}".takeIf { comment.rcount > 0 },
            "图片 $pictures".takeIf { pictures > 0 }
        ).joinToString("　")
    }
}
