package com.xx.blbl.ui.playback

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.network.response.SuperChatModel
import com.xx.blbl.playback.SuperChatQueue

/** Shows up to two SuperChat cards in a corner of the player. Never takes remote focus. */
internal class SuperChatOverlay(
    private val container: LinearLayout,
    private val dmEnabled: () -> Boolean
) {
    private val queue = SuperChatQueue()
    private val handler = Handler(Looper.getMainLooper())
    private val boundIds = mutableListOf<Long>()
    private val ticker = object : Runnable {
        override fun run() = render()
    }

    fun add(item: SuperChatModel?) {
        queue.add(item, nowMs(), System.currentTimeMillis())
        render()
    }

    fun addHistory(items: List<SuperChatModel?>?) {
        queue.addAll(items, nowMs(), System.currentTimeMillis())
        render()
    }

    fun remove(ids: List<Long>) {
        queue.remove(ids, nowMs())
        render()
    }

    fun refresh() = render()

    fun clear() {
        handler.removeCallbacks(ticker)
        queue.clear()
        boundIds.clear()
        container.removeAllViews()
        container.isVisible = false
    }

    private fun render() {
        val cards = queue.tick(nowMs())
        handler.removeCallbacks(ticker)
        if (queue.showing.isNotEmpty() || queue.waiting.isNotEmpty()) {
            handler.postDelayed(ticker, TICK_MS)
        }
        if (!dmEnabled()) {
            container.isVisible = false
            return
        }
        // Keep child slots in place and only rebind slots whose message changed.
        while (container.childCount > cards.size) {
            container.removeViewAt(container.childCount - 1)
            boundIds.removeAt(boundIds.lastIndex)
        }
        while (container.childCount < cards.size) {
            container.addView(cardView(), slotParams(container.childCount))
            boundIds.add(0L)
        }
        cards.forEachIndexed { index, card ->
            if (boundIds[index] != card.item.id) {
                bind(container.getChildAt(index), card.item)
                boundIds[index] = card.item.id
            }
        }
        container.isVisible = cards.isNotEmpty()
    }

    private fun slotParams(index: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = if (index == 0) 0 else dimen(R.dimen.px16) }

    private fun cardView(): LinearLayout {
        val context = container.context
        val name = TextView(context).apply {
            id = R.id.super_chat_name
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_PX, dimen(R.dimen.px30).toFloat())
            setTextColor(ContextCompat.getColor(context, R.color.white))
            typeface = ResourcesCompat.getFont(context, R.font.tv_text)
            plain(this)
        }
        val price = TextView(context).apply {
            id = R.id.super_chat_price
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_PX, dimen(R.dimen.px30).toFloat())
            setTextColor(ContextCompat.getColor(context, R.color.pink))
            typeface = ResourcesCompat.getFont(context, R.font.tv_text)
            plain(this)
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            plain(this)
            addView(
                name,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dimen(R.dimen.px16)
                }
            )
            addView(
                price,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val message = TextView(context).apply {
            id = R.id.super_chat_message
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_PX, dimen(R.dimen.px30).toFloat())
            setTextColor(ContextCompat.getColor(context, R.color.white))
            typeface = ResourcesCompat.getFont(context, R.font.tv_text)
            plain(this)
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.player_clock_bg)
            setPadding(
                dimen(R.dimen.px24),
                dimen(R.dimen.px16),
                dimen(R.dimen.px24),
                dimen(R.dimen.px16)
            )
            plain(this)
            addView(
                header,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            addView(
                message,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dimen(R.dimen.px8) }
            )
        }
    }

    private fun bind(view: View, item: SuperChatModel) {
        view.findViewById<TextView>(R.id.super_chat_name).text = item.user_info?.uname.orEmpty()
        view.findViewById<TextView>(R.id.super_chat_price).text =
            container.context.getString(R.string.super_chat_price, item.price)
        view.findViewById<TextView>(R.id.super_chat_message).text = item.message.orEmpty()
    }

    private fun plain(view: View) {
        view.isFocusable = false
        view.isClickable = false
        view.isFocusableInTouchMode = false
    }

    private fun dimen(id: Int) = container.resources.getDimensionPixelSize(id)

    private fun nowMs() = SystemClock.elapsedRealtime()

    private companion object {
        const val TICK_MS = 300L
    }
}
