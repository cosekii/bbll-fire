package com.xx.blbl.ui.dialog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.widget.TextView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.xx.blbl.model.interaction.CommentPage.Emote
import com.xx.blbl.platform.ImageLoader
import kotlin.math.roundToInt

/** Shows Bilibili's emotes, "[大哭]" in the text, as pictures. One that fails to load stays text. */
internal fun TextView.showWithEmotes(message: String, emotes: Map<String, Emote>) {
    val content = SpannableStringBuilder(message)
    // The row may show another comment by the time a picture arrives.
    tag = content
    for ((name, emote) in emotes) {
        val pictures = Regex.fromLiteral(name).findAll(message).map { found ->
            EmotePicture(if (emote.large()) 2.4f else 1.35f).also {
                val end = found.range.last + 1
                content.setSpan(it, found.range.first, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }.toList()
        if (pictures.isNotEmpty()) load(content, pictures, emote.url.orEmpty())
    }
    text = content
}

private fun TextView.load(
    content: SpannableStringBuilder,
    pictures: List<EmotePicture>,
    url: String
) {
    val target = object : CustomTarget<Bitmap>() {
        override fun onResourceReady(bitmap: Bitmap, transition: Transition<in Bitmap>?) {
            for (picture in pictures) picture.bitmap = bitmap
            if (tag === content) invalidate()
        }

        override fun onLoadFailed(error: Drawable?) {
            pictures.forEach(content::removeSpan)
            if (tag === content) text = content
        }

        override fun onLoadCleared(placeholder: Drawable?) {
            for (picture in pictures) picture.bitmap = null
        }
    }
    Glide.with(this).asBitmap().load(ImageLoader.emoteRequest(url)).into(target)
}

private class EmotePicture(private val scale: Float) : ReplacementSpan() {
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    var bitmap: Bitmap? = null

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        line: Paint.FontMetricsInt?
    ): Int {
        val size = (paint.textSize * scale).roundToInt()
        if (line != null) {
            paint.getFontMetricsInt(line)
            val extra = maxOf(0, size - (line.descent - line.ascent))
            line.ascent -= extra / 2
            line.descent += extra - extra / 2
            line.top = minOf(line.top, line.ascent)
            line.bottom = maxOf(line.bottom, line.descent)
        }
        return size
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        val size = paint.textSize * scale
        val middle = y + (paint.ascent() + paint.descent()) / 2
        box.set(x, middle - size / 2, x + size, middle + size / 2)
        bitmap?.let { canvas.drawBitmap(it, null, box, smooth) }
    }
}
