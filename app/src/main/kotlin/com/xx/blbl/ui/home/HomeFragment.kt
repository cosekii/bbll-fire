package com.xx.blbl.ui.home

import android.os.Parcelable
import android.view.View
import android.view.View.OnFocusChangeListener
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.viewpager.widget.ViewPager
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.CategoryModel
import com.xx.blbl.platform.ContinueWatching
import com.xx.blbl.platform.DisplayFormat
import com.xx.blbl.platform.TvMotion
import com.xx.blbl.ui.MainActivity
import com.xx.blbl.ui.navigation.ScreenNavigator
import com.xx.blbl.ui.screen.PagedListFragment
import com.xx.blbl.ui.screen.TabScreenFragment
import com.xx.blbl.ui.screen.applySettingsScrim

private val PAGES =
    listOf(R.string.recommend, R.string.hot, R.string.animation, R.string.film_and_television)

/** The first page of the app: four lists, below an offer to go on with the last video. */
class HomeFragment :
    TabScreenFragment(),
    MainActivity.BackHandler {
    private var requestedPage = -1
    private var offer: View? = null

    /** The offer was chosen, so coming back leads to it and not to the list. */
    private var offerTaken = false

    /** Where each list was when another page covered it. */
    private val places = HashMap<PagedListFragment<*>, Parcelable?>()

    fun currentPage() = pager?.currentItem ?: requestedPage

    /** Before the view exists, this is the page it opens with. */
    fun showPage(page: Int) {
        requestedPage = page
        pager?.currentItem = page
    }

    private fun showInBar(page: Int) = hostActivity()?.tabBar?.setHomePage(page)

    override fun layoutResource() = R.layout.fragment_home

    /** A scrim under the transparent list keeps card and offer text off bright covers and wallpaper. */
    override fun screenViewCreated(view: View) = view.applySettingsScrim()

    override fun bindScreen(view: View) {
        offer = view.findViewById<View>(R.id.tv_resume).also {
            it.setOnClickListener { takeOffer() }
            it.onFocusChangeListener = OnFocusChangeListener(TvMotion::focus)
        }
        showOffer()
        val pages = PAGES.mapIndexed { page, name -> CategoryModel(page, getString(name)) }
        val pager = showPages(view, 1, pages)
        pager.currentItem = if (requestedPage == -1) startPage() else requestedPage
        pager.addOnPageChangeListener(
            object : ViewPager.SimpleOnPageChangeListener() {
                override fun onPageSelected(position: Int) {
                    showInBar(position)
                }
            }
        )
        showInBar(pager.currentItem)
    }

    private fun startPage(): Int {
        val settings = AppController.instance().getSharedPreferences("BLBL", 0)
        return if (settings.all["defaultStartPage"] == 0) 0 else 1
    }

    private fun takeOffer() {
        val video = ContinueWatching.load() ?: return
        offerTaken = true
        ScreenNavigator.openVideo(context, video, false)
    }

    private fun showOffer() {
        val card = offer ?: return
        val video = ContinueWatching.load()
        card.isVisible = video != null
        if (video == null) return
        val position = DisplayFormat.time(video.progress / 1000)
        card.findViewById<TextView>(R.id.tv_resume_title).text = video.title
        card.findViewById<TextView>(R.id.tv_resume_label).text =
            getString(R.string.resume_at, position)
        card.contentDescription = "继续观看：${video.title}，已播放 $position"
    }

    override fun screenResumed() = showOffer()

    /** The list on screen; the pages beside it are not resumed. */
    private fun lists() = childFragmentManager.fragments.filterIsInstance<PagedListFragment<*>>()
        .filter { it.isResumed }

    /** BACK leads from the list to the tabs, before the app asks whether to leave. */
    override fun handleBack(): Boolean {
        // The focus goes first: a list that still waits to focus a card then gives up.
        val bar = requireHostActivity().tabBar
        if (bar.hasFocus() || !bar.focusSelected()) return false
        places.clear()
        lists().forEach { it.returnToTopNavigation() }
        return true
    }

    override fun screenHiddenChanged(hidden: Boolean) {
        if (hidden) {
            places.clear()
            for (page in lists()) {
                page.recyclerView?.stopScroll()
                places[page] = page.listLayout?.let { page.listAdapter?.captureViewportState(it) }
            }
        } else {
            showOffer()
            pager?.post { if (!isHidden && pager != null) comeBack() }
        }
    }

    private fun comeBack() {
        val toOffer = offer?.takeIf { offerTaken && it.isVisible }
        offerTaken = false
        for (page in lists()) {
            val adapter = page.listAdapter ?: continue
            if (toOffer == null) adapter.restoreFocus()
            // Hiding the tabs resized the list, so its place is restored after its focus.
            val place = places.remove(page) ?: continue
            page.recyclerView?.stopScroll()
            page.listLayout?.let { adapter.restoreViewportState(place, it) }
        }
        toOffer?.requestFocus()
    }

    override fun releaseScreenView() {
        offer = null
        offerTaken = false
        places.clear()
        super.releaseScreenView()
    }
}
