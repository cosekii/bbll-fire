package com.xx.blbl.ui.view.exoplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.annotation.OptIn
import androidx.core.view.isVisible
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.TimeBar
import com.bumptech.glide.Glide
import com.xx.blbl.network.PlaybackLog
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.PublicHttp
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.json.JSONObject

private const val HEIGHT = 234
private const val GAP = 20

/** The frame under the knob while the time bar is being moved, from Bilibili's preview sheets. */
@OptIn(UnstableApi::class)
internal class SeekPreviewView(context: Context) :
    View(context),
    TimeBar.OnScrubListener {
    private class Sheets(
        val columns: Int,
        val rows: Int,
        val starts: IntArray,
        val urls: List<String>
    )

    /** One thread, gone after ten idle seconds. It alone touches the decoder. */
    private val worker = ThreadPoolExecutor(0, 1, 10, TimeUnit.SECONDS, LinkedBlockingQueue())
    private var decoder: BitmapRegionDecoder? = null
    private var decoderUrl: String? = null

    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = Look.px(26).toFloat()
        textAlign = Paint.Align.CENTER
        fontFeatureSettings = "tnum"
    }
    private val box = RectF()
    private val source = RectF()
    private val place = Matrix()
    private lateinit var controllerBar: RoundTimeBar
    private lateinit var bar: RoundTimeBar
    private lateinit var covered: List<View>

    @Volatile private var cid = 0L

    @Volatile private var sheets: Sheets? = null

    @Volatile private var released = false
    private var frame: Bitmap? = null
    private var position = 0L

    @Volatile private var wanted = -1

    var onVisibilityChange: () -> Unit = {}

    var scrubbing = false
        private set

    /** True from the start of a scrub until the preview layer closes, even before a frame decodes. */
    val active get() = scrubbing || isVisible

    init {
        isVisible = false
    }

    override fun setVisibility(visibility: Int) {
        super.setVisibility(visibility)
        onVisibilityChange()
    }

    /** Over the controller's bar, the preview takes the place of the [covered] views. */
    fun attach(bar: RoundTimeBar, covered: List<View>) {
        controllerBar = bar
        this.covered = covered
        bar.addListener(this)
    }

    fun load(aid: Long, cid: Long) {
        if (cid == this.cid || released) return
        this.cid = cid
        sheets = null
        end()
        work({ cid == this.cid }) {
            val found = ask(aid, cid)
            if (found.columns > 0 && found.rows > 0) {
                post {
                    if (cid == this.cid && !released) {
                        sheets = found
                        if (controllerBar.isShown) prepare()
                    }
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        released = true
        worker.shutdownNow()
    }

    private fun work(stillWanted: () -> Boolean = { true }, job: () -> Unit) {
        if (released) return
        try {
            worker.execute {
                val current = { !released && stillWanted() }
                try {
                    if (current()) job()
                } catch (error: Exception) {
                    if (current()) PlaybackLog.print("seek preview unavailable: $error")
                }
            }
        } catch (_: RejectedExecutionException) {
            // Released while the job was being queued.
        }
    }

    private fun ask(aid: Long, cid: Long): Sheets {
        val address = "https://api.bilibili.com/x/player/videoshot?index=1&aid=$aid&cid=$cid"
        val data = JSONObject(PublicHttp.get(address)).getJSONObject("data")
        val starts = data.getJSONArray("index")
        val urls = data.getJSONArray("image")
        return Sheets(
            data.getInt("img_x_len"),
            data.getInt("img_y_len"),
            IntArray(starts.length(), starts::getInt),
            List(urls.length(), urls::getString)
        )
    }

    override fun onScrubStart(bar: TimeBar, at: Long) {
        scrubbing = true
        onVisibilityChange()
        onScrubMove(bar, at)
    }

    override fun onScrubMove(bar: TimeBar, at: Long) {
        this.bar = bar as RoundTimeBar
        position = at
        invalidate()
        val from = sheets ?: return
        val index = frame(from.starts, at / 1000)
        if (index < 0 || index == wanted) return
        wanted = index
        work { decode(from, index) }
    }

    override fun onScrubStop(bar: TimeBar, at: Long, canceled: Boolean) = end()

    fun end() {
        scrubbing = false
        wanted = -1
        frame = null
        picture.shader = null
        isVisible = false
        alpha = 1f
        covered.forEach { it.alpha = 1f }
    }

    /** Fetches the sheet around the current position, so the first press already has a picture. */
    fun prepare() {
        val from = sheets ?: return
        val index = frame(from.starts, controllerBar.played / 1000)
        if (index >= 0) work { open(from, index) }
    }

    @Suppress("DEPRECATION") // The newer call needs Android 12.
    private fun open(from: Sheets, index: Int): BitmapRegionDecoder? {
        val url = from.urls.getOrNull(index / (from.columns * from.rows)) ?: return null
        if (url != decoderUrl) {
            val file = Glide.with(context.applicationContext).downloadOnly()
                .load(ImageLoader.sheetRequest(url)).submit().get(15, TimeUnit.SECONDS)
            if (released || from !== sheets) return null
            val opened = BitmapRegionDecoder.newInstance(file.path, false)
            decoder?.recycle()
            decoder = opened
            decoderUrl = url
        }
        return decoder
    }

    private fun decode(from: Sheets, index: Int) {
        if (index != wanted) return
        val sheet = open(from, index) ?: return
        // The answer gives the cell size too, but as 0 for some series.
        val width = sheet.width / from.columns
        val height = sheet.height / from.rows
        val cell = index % (from.columns * from.rows)
        val left = cell % from.columns * width
        val top = cell / from.columns * height
        // A whole sheet is 50 MB in memory; one cell is a quarter of one.
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = sheet.decodeRegion(Rect(left, top, left + width, top + height), options)
        post { show(from, decoded) }
    }

    private fun show(from: Sheets, decoded: Bitmap?) {
        if (wanted < 0 || from !== sheets || decoded == null) return
        frame = decoded
        picture.shader = BitmapShader(decoded, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        isVisible = true
        if (bar === controllerBar) covered.forEach { it.alpha = 0f }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val frame = frame ?: return
        val panel = bar.parent as View
        val height = Look.px(HEIGHT).toFloat()
        val width = height * frame.width / frame.height
        val start = (panel.left + bar.left).toFloat()
        // The skip bar keeps its labels, so the picture goes above them.
        val skipping = bar !== controllerBar
        val bottom = panel.top + panel.translationY - Look.px(GAP) +
            if (skipping) panel.paddingTop else bar.top
        val left =
            maxOf(start, minOf(start + bar.x(position) - width / 2, start + bar.width - width))
        box.set(left, bottom - height, left + width, bottom)
        source.set(0f, 0f, frame.width.toFloat(), frame.height.toFloat())
        place.setRectToRect(source, box, Matrix.ScaleToFit.FILL)
        picture.shader.setLocalMatrix(place)
        val radius = Look.radius.toFloat()
        canvas.drawRoundRect(box, radius, radius, picture)
        if (!skipping) canvas.drawTime(box.centerX(), bottom - Look.px(24))
    }

    private fun Canvas.drawTime(middle: Float, base: Float) {
        val time = DisplayFormat.time(position / 1000)
        val chapter = bar.chapterAt(position)?.content.orEmpty()
        val room = box.width() - Look.px(64)
        val text = TextUtils
            .ellipsize("$time  $chapter".trim(), paint, room, TextUtils.TruncateAt.END).toString()
        val half = paint.measureText(text) / 2 + Look.px(16)
        val round = Look.px(22).toFloat()
        paint.color = 0xB3000000.toInt()
        drawRoundRect(
            middle - half,
            base - Look.px(32),
            middle + half,
            base + Look.px(12),
            round,
            round,
            paint
        )
        paint.color = Color.WHITE
        drawText(text, middle, base, paint)
    }

    companion object {
        /** starts[0] is padding: picture i begins at starts[i + 1]. Negative without pictures. */
        fun frame(starts: IntArray, seconds: Long): Int {
            val found = starts.binarySearch(seconds.coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
            val last = if (found >= 0) found else -found - 2
            return minOf(maxOf(last, 1), starts.size - 1) - 1
        }
    }
}
