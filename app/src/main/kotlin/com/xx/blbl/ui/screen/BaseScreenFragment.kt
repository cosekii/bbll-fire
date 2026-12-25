package com.xx.blbl.ui.screen

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.ui.MainActivity
import java.io.Serializable
import java.util.concurrent.Executors

private val cacheIo = Executors.newFixedThreadPool(2)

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
        val back: View = root.findViewById(R.id.button_back)
        val title: TextView = root.findViewById(R.id.text_main_title)
        val loading: View = root.findViewById(R.id.loading_progress_bar)
    }

    private var frame: Frame? = null

    @JvmField var activityHost: MainActivity? = null

    @JvmField var screenView: View? = null

    @JvmField protected val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var cacheLoaded = false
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
        runIo { applicationState().cache.b(key, value) }
    }

    fun loadCachedData() {
        if (cacheLoaded) return
        val key = cacheKey() ?: return
        val generation = viewGeneration
        runIo {
            val cached = applicationState().cache.a(key)
            cacheLoaded = true
            if (cached != null) {
                runOnMain {
                    if (generation == viewGeneration && isAdded && screenView != null) {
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
            status.isVisible = false
            content.isVisible = true
        }
    }

    fun showsStatus() = frame?.status?.isVisible == true

    fun showStatus(image: Int, message: String) {
        shownFrame()?.run {
            status.isVisible = true
            statusImage.setImageResource(image)
            statusText.text = message
            retry.setText(R.string.retry)
            retry.setOnClickListener { reloadContent() }
            retry.requestFocus()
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

    // Other names of Fragment's own methods, for the Java pages.
    fun hostActivity() = activity as? MainActivity

    fun requireHostActivity() = requireActivity() as MainActivity

    fun childFragments() = childFragmentManager

    fun contextOrNull() = context

    fun resources() = resources

    fun stringResource(resource: Int) = getString(resource)

    fun isAttachedToHost() = isAdded

    fun isScreenHidden() = isHidden

    open fun initializeScreen(state: Bundle?) {
        activityHost = hostActivity()
    }

    open fun screenViewCreated(view: View) = Unit

    open fun screenHiddenChanged(hidden: Boolean) = Unit

    open fun screenStarted() = ScreenEvents.register(this)

    open fun screenResumed() = Unit

    open fun screenStopped() = ScreenEvents.unregister(this)

    open fun saveScreenState(state: Bundle) = Unit

    open fun releaseScreenView() {
        viewGeneration++
        activityHost = null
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
        views.back.setOnClickListener { hostActivity()?.onBackPressed() }
        bindScreen(inflater.inflate(layoutResource(), views.content, true))
        return root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)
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

    companion object {
        /** The back button leaves with the page header instead of covering the rows below. */
        @JvmStatic
        protected fun scrollWithHeader(back: View, list: RecyclerView) = list.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) {
                    val header = view.findViewHolderForAdapterPosition(0)?.itemView
                    val top = header?.top ?: -back.bottom
                    back.translationY = minOf(0, top).toFloat()
                    // Off the screen it must not take the focus.
                    back.isInvisible = top <= -back.bottom
                }
            }
        )
    }
}
