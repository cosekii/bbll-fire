package com.xx.blbl.ui.dialog

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams
import android.widget.FrameLayout.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatDialog
import androidx.core.view.isVisible
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.request.target.DrawableImageViewTarget
import com.bumptech.glide.request.target.Target
import com.bumptech.glide.request.transition.Transition
import com.xx.blbl.R
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.Look

/** The largest texture that some old sticks can draw. */
private const val LARGEST = 4096

/** Full screen pictures. LEFT and RIGHT turn the page, CENTER enlarges a tall one to read it. */
internal class PictureViewer(context: Context, private val urls: List<String>) :
    AppCompatDialog(context, R.style.DialogTheme) {
    private val whole = ImageView(context)
    private val enlarged = ImageView(context).apply { adjustViewBounds = true }
    private val scroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        setBackgroundColor(Color.BLACK)
        addView(
            enlarged,
            LayoutParams(Look.px(1100), WRAP_CONTENT, Gravity.CENTER_HORIZONTAL)
        )
    }

    /** Always dark: it lies on the picture, whatever the theme. */
    private val caption = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, Look.px(29).toFloat())
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(0xB3000000.toInt())
            cornerRadius = Look.px(40).toFloat()
        }
        setPadding(Look.px(28), Look.px(12), Look.px(28), Look.px(12))
    }
    private var at = 0
    private var tall = false

    init {
        val bottom =
            LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        bottom.bottomMargin = Look.px(60)
        setContentView(
            FrameLayout(context).apply {
                setBackgroundColor(Color.BLACK)
                addView(whole, MATCH_PARENT, MATCH_PARENT)
                addView(scroll, MATCH_PARENT, MATCH_PARENT)
                addView(caption, bottom)
            }
        )
        window?.setLayout(MATCH_PARENT, MATCH_PARENT)
        @Suppress("DEPRECATION")
        window?.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        setOnKeyListener { _, key, event ->
            event.action == KeyEvent.ACTION_DOWN && press(key, event.repeatCount > 0)
        }
        turnTo(0)
    }

    private fun press(key: Int, held: Boolean): Boolean {
        val reading = scroll.isVisible
        when (key) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (at > 0) turnTo(at - 1)

            KeyEvent.KEYCODE_DPAD_RIGHT -> if (at < urls.lastIndex) turnTo(at + 1)

            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (!reading) return false
                caption.isVisible = false
                val step = scroll.height / 2
                scroll.smoothScrollBy(0, if (key == KeyEvent.KEYCODE_DPAD_DOWN) step else -step)
            }

            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> when {
                held -> Unit
                reading -> turnTo(at)
                tall -> enlarge()
            }

            KeyEvent.KEYCODE_BACK -> if (reading) turnTo(at) else return false

            else -> return false
        }
        return true
    }

    private fun turnTo(page: Int) {
        at = page
        tall = false
        scroll.isVisible = false
        Glide.with(enlarged).clear(enlarged)
        load(whole, ImageLoader.pictureRequest(urls[at]), Target.SIZE_ORIGINAL) {
            tall = it.intrinsicHeight > it.intrinsicWidth * 3 / 2
            say(if (tall) "按确定键放大" else "")
        }
    }

    private fun enlarge() = load(enlarged, ImageLoader.tallPictureRequest(urls[at]), LARGEST) {
        scroll.scrollTo(0, 0)
        scroll.isVisible = true
        say("上下键滚动，确定键还原")
    }

    private fun load(view: ImageView, url: GlideUrl, size: Int, shown: (Drawable) -> Unit) {
        say("正在加载…")
        val target = object : DrawableImageViewTarget(view) {
            override fun onResourceReady(picture: Drawable, transition: Transition<in Drawable>?) {
                super.onResourceReady(picture, transition)
                shown(picture)
            }

            override fun onLoadFailed(error: Drawable?) {
                super.onLoadFailed(error)
                say("图片加载失败")
            }
        }
        Glide.with(view).load(url).override(size).centerInside().into(target)
    }

    private fun say(text: String) {
        val page = if (urls.size > 1) "${at + 1} / ${urls.size}" else ""
        val line = "$page  $text".trim()
        caption.text = line
        caption.isVisible = caption.text.isNotEmpty()
    }
}
