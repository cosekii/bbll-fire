package com.xx.blbl.ui.view.keyboard

import android.content.Context
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.view.isInvisible
import androidx.core.view.isNotEmpty
import androidx.core.view.isVisible
import com.xx.blbl.R
import com.xx.blbl.platform.Look
import com.xx.blbl.platform.TvMotion

private const val T9_MODE = "isT9Keyboard"
private val T9_LABELS = listOf(
    "0/1", "2\nABC", "3\nDEF", "4\nGHI", "5\nJKL", "6\nMNO", "7\nPQRS", "8\nTUV", "9\nWXYZ"
)

/** In the order of [KeyboardInput.t9Keys]. */
private val CHOICES = listOf(
    R.id.button_center,
    R.id.button_top,
    R.id.button_left,
    R.id.button_right,
    R.id.button_bottom
)

/** The keyboard of the search page, as an alphabet or as the nine keys of a phone. */
class KeyboardView(context: Context, attributes: AttributeSet?) :
    LinearLayout(context, attributes),
    ViewTreeObserver.OnGlobalLayoutListener {
    interface KeySelectListener {
        fun onCharacter(character: String)

        fun onDelete()

        fun onClear()

        fun onSearch()
    }

    private val preferences = context.getSharedPreferences("BLBL", 0)
    private val inflater = LayoutInflater.from(context)
    private var listener: KeySelectListener? = null
    private val grid = column()

    /** Closes the choices of the open T9 key. */
    private var collapse: (() -> Unit)? = null

    init {
        orientation = VERTICAL
        clipChildren = false
        viewTreeObserver.addOnGlobalLayoutListener(this)
    }

    fun setKeySelectListener(listener: KeySelectListener?) {
        this.listener = listener
    }

    private fun column() = LinearLayout(context).apply {
        orientation = VERTICAL
        clipChildren = false
    }

    private fun onClick(id: Int, action: () -> Unit) =
        findViewById<View>(id).setOnClickListener { action() }

    /** The keys come after the first layout of the page. */
    override fun onGlobalLayout() {
        viewTreeObserver.removeOnGlobalLayoutListener(this)
        if (isNotEmpty()) return
        inflater.inflate(R.layout.layout_keybord_header, this)
        grid.elevation = Look.px(20).toFloat()
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        inflater.inflate(R.layout.layout_keybord_footer, this)
        onClick(R.id.button_back) { listener?.onDelete() }
        onClick(R.id.button_clear) { listener?.onClear() }
        onClick(R.id.button_search) { listener?.onSearch() }
        onClick(R.id.button_qwe) { chooseMode(false) }
        onClick(R.id.button_t9) { chooseMode(true) }
        showKeys(preferences.getBoolean(T9_MODE, true))
    }

    private fun chooseMode(t9: Boolean) {
        preferences.edit { putBoolean(T9_MODE, t9) }
        showKeys(t9)
    }

    private fun showKeys(t9: Boolean) {
        collapse = null
        grid.removeAllViews()
        val columns = if (t9) 3 else 6
        repeat(columns) { row ->
            val line = column().apply { orientation = HORIZONTAL }
            grid.addView(line, share(Look.px(4), Look.px(12)))
            repeat(columns) { column ->
                val index = row * columns + column
                line.addView(
                    if (t9) t9Key(index, line) else letterKey(index, line),
                    share(Look.px(6), 0)
                )
            }
        }
        findViewById<View>(R.id.button_qwe).isSelected = !t9
        findViewById<View>(R.id.button_t9).isSelected = t9
    }

    /** The same part of the row or column for each. */
    private fun share(side: Int, top: Int) =
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, 1f)
            .apply { setMargins(side, top, side, 0) }

    private fun letterKey(index: Int, line: ViewGroup): View {
        val key = inflater.inflate(R.layout.layout_key_qwe, line, false) as TextView
        key.text = KeyboardInput.alphabetKey(index)
        key.setOnFocusChangeListener(TvMotion::focus)
        key.setOnClickListener {
            listener?.onCharacter(KeyboardInput.alphabetKey(index))
            key.requestFocus()
        }
        return key
    }

    private fun t9Key(index: Int, line: ViewGroup): View {
        val root = inflater.inflate(R.layout.layout_key, line, false)
        val key = root.findViewById<TextView>(R.id.button_key)
        val choices = root.findViewById<View>(R.id.view_select)
        choices.isVisible = false
        key.text = T9_LABELS[index]
        key.setOnFocusChangeListener(TvMotion::focus)
        key.setOnClickListener { expand(key, choices, index) }
        return root
    }

    private fun expand(key: TextView, choices: View, index: Int) {
        collapse?.invoke()
        val observer = viewTreeObserver
        var watcher: ViewTreeObserver.OnGlobalFocusChangeListener? = null
        val dismiss = {
            choices.isVisible = false
            key.text = T9_LABELS[index]
            key.isFocusable = true
            collapse = null
            val current = watcher
            if (current != null && observer.isAlive) {
                observer.removeOnGlobalFocusChangeListener(current)
            }
            watcher = null
        }
        val close: () -> Unit = {
            dismiss()
            key.requestFocus()
        }
        // 方向键没有对应选项时焦点会直接落到别的键上，离开选项层就收起，别留下挡住按键的残影。
        val focusWatcher = ViewTreeObserver.OnGlobalFocusChangeListener { _, now ->
            if (choices.isVisible && (now == null || !choices.hasFocus())) dismiss()
        }
        watcher = focusWatcher
        observer.addOnGlobalFocusChangeListener(focusWatcher)
        collapse = close
        // The key stays as the plate behind the choices.
        key.text = ""
        key.isFocusable = false
        choices.isVisible = true
        CHOICES.zip(KeyboardInput.t9Keys(index)).forEachIndexed { position, (id, label) ->
            val choice = choices.findViewById<TextView>(id)
            choice.isInvisible = label == null
            if (label == null) return@forEachIndexed
            choice.text = label
            if (position == 0) {
                choice.setOnClickListener {
                    listener?.onCharacter(label)
                    close()
                }
                choice.requestFocus()
            } else {
                choice.setOnFocusChangeListener { _, focused ->
                    if (focused) {
                        listener?.onCharacter(label)
                        close()
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.keyCode == KeyEvent.KEYCODE_DEL) listener?.onDelete()
            val close = collapse
            if (event.keyCode == KeyEvent.KEYCODE_BACK && close != null) {
                close()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
