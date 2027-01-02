package com.xx.blbl.ui.screen

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.ui.MainActivity
import java.io.Serializable
import java.util.concurrent.Executors

/** One thread, so that an older list never replaces a newer one. */
private val cacheIo = Executors.newSingleThreadExecutor()

/** A page: a title, the content or a message with a button, and a list kept for the next start. */
abstract class BaseScreenFragment :
    Fragment(),
    ScreenEvents.Listener {
    /** What every page has around its own layout. */
    private class Frame(root: View) {
        val content: ViewGroup = root.findViewById(R.id.contentContainer)
        val status: View = root.findViewById(R.id.view_error)
        val statusText: TextView = root.findViewById(R.id.text_error)
        val statusImage: ImageView = root.findViewById(R.id.image_error)
        val retry: TextView = root.findViewById(R.id.button_retry)
        val toolbar: View = root.findViewById(R.id.top_bar)
        val park: View = root.findViewById(R.id.view_park)
        val title: TextView = root.findViewById(R.id.text_main_title)
        val loading: View = root.findViewById(R.id.loading_progress_bar)
    }

    private var frame: Frame? = null

    var screenView: View? = null

    protected val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var cacheEpoch = -1
    private var viewGeneration = 0

    abstract fun layoutResource(): Int

    abstract fun bindScreen(view: View)

    open fun hasToolbar() = false

    open fun reloadContent() = Unit

    /** Where the list is kept for the next start; null for a page that keeps nothing. */
    open fun cacheKey(): String? = null

    open fun renderCachedData(value: Any) = Unit

    internal open fun cachedDataRendered() = Unit

    override fun onMessageEvent(event: String) = Unit

    fun applicationState() = AppController.state()

    fun runIo(action: Runnable) = cacheIo.execute(action)

    fun runOnMain(action: Runnable) {
        if (Looper.myLooper() == Looper.getMainLooper()) action.run() else mainHandler.post(action)
    }

    fun cacheData(value: Serializable) {
        val key = cacheKey() ?: return
        val epoch = applicationState().accountEpoch
        runIo {
            applicationState().cache.write(key, value) {
                epoch == applicationState().accountEpoch
            }
        }
    }

    fun loadCachedData() {
        val epoch = applicationState().accountEpoch
        if (cacheEpoch == epoch) return
        val key = cacheKey() ?: return
        val generation = viewGeneration
        runIo {
            val cached = applicationState().cache.read(key)
            if (epoch == applicationState().accountEpoch) cacheEpoch = epoch
            if (cached != null) {
                runOnMain {
                    val current = epoch == applicationState().accountEpoch
                    if (generation == viewGeneration && current && isAdded && screenView != null) {
                        renderCachedData(cached)
                        cachedDataRendered()
                    }
                }
            }
        }
    }

    private fun shownFrame() = frame.takeIf { isAdded }

    fun setScreenTitle(text: String?) {
        shownFrame()?.title?.text = text
    }

    fun setLoading(loading: Boolean) {
        shownFrame()?.loading?.isVisible = loading
    }

    fun showContent() {
        shownFrame()?.run {
            val refocus = status.hasFocus() || focusIsParked()
            content.isVisible = true
            if (refocus) {
                // Park before hiding the status: hiding a focused view would otherwise send
                // the focus to an arbitrary view of the window.
                parkFocus()
                focusFirstContent()
            }
            status.isVisible = false
        }
    }

    fun showsStatus() = frame?.status?.isVisible == true

    /** Where the focus waits while a secondary page loads. Remote BACK stays unhandled by it. */
    fun parkFocus() {
        shownFrame()?.park?.run {
            isFocusableInTouchMode = true
            if (!requestFocus()) {
                isFocusableInTouchMode = false
                isFocusable = false
            }
        }
    }

    /** True while the focus has not been moved to anything the user could choose. */
    protected fun focusIsParked(): Boolean {
        val view = screenView ?: return false
        return frame?.park?.isFocused == true ||
            (isResumed && view.rootView.findFocus() == null)
    }

    private fun focusFirstContent() {
        if (focusFirstContentNow()) return
        val content = frame?.content ?: return
        val observer = content.viewTreeObserver
        val listener = object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                val parked = isAdded && screenView != null && frame?.park?.isFocused == true
                if (!parked || focusFirstContentNow()) {
                    if (observer.isAlive) observer.removeOnGlobalLayoutListener(this)
                }
            }
        }
        observer.addOnGlobalLayoutListener(listener)
    }

    private fun focusFirstContentNow(): Boolean {
        val content = frame?.content ?: return false
        val target = firstFocusable(content) ?: return false
        return target.requestFocus()
    }

    private fun firstFocusable(view: View): View? {
        if (!view.isShown || view is EditText) return null
        if (view is ViewGroup &&
            view.descendantFocusability != ViewGroup.FOCUS_BLOCK_DESCENDANTS
        ) {
            for (i in 0 until view.childCount) {
                firstFocusable(view.getChildAt(i))?.let { return it }
            }
        }
        return if (view.isFocusable && view !is RecyclerView &&
            view.id != R.id.view_park
        ) {
            view
        } else {
            null
        }
    }

    fun showStatus(image: Int, message: String) {
        shownFrame()?.run {
            status.isVisible = true
            statusImage.setImageResource(image)
            statusText.text = message
            retry.setText(R.string.retry)
            retry.setOnClickListener { reloadContent() }
            // Not from behind or beside the page on screen. Without a view it is just being opened.
            if (view == null || (isResumed && retry.isShown)) retry.requestFocus()
            content.isVisible = false
        }
    }

    fun showError(error: String?) = showStatus(R.mipmap.net_error, error.orEmpty())

    fun showNetworkError() {
        if (isAdded) showError(getString(R.string.net_error))
    }

    fun showEmptyState() {
        if (isAdded) showStatus(R.mipmap.empty, getString(R.string.empty))
    }

    fun showSignIn() {
        showStatus(R.mipmap.empty, getString(R.string.need_sign_in))
        frame?.retry?.run {
            setText(R.string.sign_in)
            setOnClickListener {
                if (applicationState().signedIn) reloadContent() else hostActivity()?.showLogin()
            }
        }
    }

    fun hostActivity() = activity as? MainActivity

    fun requireHostActivity() = requireActivity() as MainActivity

    open fun initializeScreen(state: Bundle?) = Unit

    open fun screenViewCreated(view: View) = Unit

    open fun screenHiddenChanged(hidden: Boolean) = Unit

    open fun screenStarted() = ScreenEvents.register(this)

    open fun screenResumed() = Unit

    open fun screenStopped() = ScreenEvents.unregister(this)

    open fun saveScreenState(state: Bundle) = Unit

    open fun releaseScreenView() {
        viewGeneration++
        screenView = null
        frame?.content?.removeAllViews()
        frame = null
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        initializeScreen(state)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        state: Bundle?
    ): View {
        val root = inflater.inflate(R.layout.fragment_base, container, false)
        // Before the page's own layout, which may use the same ids.
        val views = Frame(root)
        screenView = root
        frame = views
        views.toolbar.isVisible = hasToolbar()
        views.park.setOnFocusChangeListener { view, focused ->
            if (!focused) {
                view.isFocusableInTouchMode = false
                view.isFocusable = false
            }
        }
        bindScreen(inflater.inflate(layoutResource(), views.content, true))
        return root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)
        // Secondary pages opened by the activity have no parent page and no "tab" tag.
        // Tabs, pages inside a tab and pages inside a dialog choose their own focus.
        if (state == null && parentFragment == null &&
            this !is TabScreenFragment && tag?.startsWith("tab") != true
        ) {
            // Posted past the transition's initial visibility change, which clears focus.
            view.post {
                if (!isAdded || view.visibility != View.VISIBLE) return@post
                val focused = view.findFocus()
                if (focused == null || focused === frame?.park || focused is RecyclerView) {
                    parkFocus()
                }
            }
        }
        screenViewCreated(view)
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        screenHiddenChanged(hidden)
    }

    override fun onStart() {
        super.onStart()
        screenStarted()
    }

    override fun onResume() {
        super.onResume()
        screenResumed()
    }

    override fun onStop() {
        screenStopped()
        super.onStop()
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        saveScreenState(state)
    }

    override fun onDestroyView() {
        releaseScreenView()
        super.onDestroyView()
    }

    override fun onDestroy() {
        ScreenEvents.unregister(this)
        super.onDestroy()
    }
}

internal fun View.applySettingsScrim() {
    val colors = context.obtainStyledAttributes(intArrayOf(R.attr.tvSettingsScrim))
    val scrim = colors.getColor(0, 0)
    colors.recycle()
    background = scrim.toDrawable()
}
