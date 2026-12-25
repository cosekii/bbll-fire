package com.xx.blbl.platform

import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.ui.view.CoverView

/** By the picture quality of the settings, from the smallest; the next one is the original. */
private val COVERS = listOf("@240w_135h_1c.webp", "@480w_270h_1c.webp", "@672w_378h.webp")
private val POSTERS = listOf("@160w_213h_1c.webp", "@320w_426h_1c.webp", "@466w_622h.webp", "")

/** Loads pictures of Bilibili in the size that the screen needs. */
object ImageLoader {
    @JvmField val f736a = lazy { AppController.state() }
    private val network by lazy { AppController.network() }
    private val quality get() = f736a.value.imageQuality

    private val coverOutline = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) =
            outline.setRoundRect(0, 0, view.width, view.height, Look.radius.toFloat())
    }

    private fun prepareCover(view: ImageView) {
        view.scaleType = ImageView.ScaleType.CENTER_CROP
        if (view.parent is CoverView) return
        view.outlineProvider = coverOutline
        view.clipToOutline = true
    }

    private fun request(url: String, size: String): GlideUrl {
        val address = when {
            url.startsWith("https") -> url
            url.startsWith("http") -> url.replace("http", "https")
            else -> "https:$url"
        }
        val headers = LazyHeaders.Builder()
            .addHeader("Referer", "https://www.bilibili.com/")
            .addHeader("User-Agent", network.currentUA)
        return GlideUrl(address + size, headers.build())
    }

    @JvmStatic
    fun avatarRequest(url: String, small: Boolean) =
        request(url, if (small) "@96w_96h_1c_1s.webp" else "@240w_240h_1c_1s.webp")

    /** A [large] cover is one step above the chosen quality. */
    @JvmStatic
    fun thumbnailRequest(url: String, large: Boolean): GlideUrl {
        val step = (if (quality in 0..3) quality else 1) + if (large) 1 else 0
        return request(url, COVERS.getOrElse(step) { "" })
    }

    /** A comment picture, no larger than the screen. */
    @JvmStatic
    fun pictureRequest(url: String) = request(url, "@1920w_1080h.webp")

    /** Wide enough to read a phone's screenshot. */
    @JvmStatic
    fun tallPictureRequest(url: String) = request(url, "@1200w_4096h.webp")

    @JvmStatic
    fun emoteRequest(url: String) = request(url, "@96w_96h.webp")

    /** A sheet of seek previews at its own size, because its cells are cut out by pixel. */
    @JvmStatic
    fun sheetRequest(url: String) = request(url, "")

    private fun ImageView.load(request: GlideUrl?, placeholder: Int) =
        Glide.with(this).load(request).placeholder(placeholder)

    @JvmStatic
    @JvmOverloads
    fun loadAvatar(url: String, imageView: ImageView, small: Boolean = false) {
        val request = if (url.isEmpty()) null else avatarRequest(url, small)
        imageView.load(request, R.mipmap.default_avatar).circleCrop().into(imageView)
    }

    @JvmStatic
    fun loadDefaultAvatar(imageView: ImageView) {
        if (imageView.getTag(R.id.glide_custom_view_target_tag) != null) {
            Glide.with(imageView.context.applicationContext).clear(imageView)
        }
        imageView.setImageResource(R.mipmap.default_avatar)
    }

    @JvmStatic
    fun loadThumbnail(url: String, imageView: ImageView) =
        loadCover(imageView, if (url.isEmpty()) null else thumbnailRequest(url, false))

    @JvmStatic
    fun loadPoster(url: String, imageView: ImageView) {
        val size = POSTERS.getOrElse(quality) { "@480w_640h_1c.webp" }
        loadCover(imageView, if (url.isEmpty()) null else request(url, size))
    }

    private fun loadCover(view: ImageView, request: GlideUrl?) {
        prepareCover(view)
        view.load(request, R.mipmap.default_video).dontTransform().into(view)
    }
}
