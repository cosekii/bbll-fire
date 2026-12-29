package com.xx.blbl.ui.view

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import com.xx.blbl.R
import com.xx.blbl.platform.ImageLoader

/** The top bar: six tabs, where home has one item for each of its pages, account and settings. */
class TabBarView(context: Context, attributes: AttributeSet?) : FrameLayout(context, attributes) {
    interface OnTabClick {
        fun onTabSelected(position: Int)

        fun onHomePage(page: Int)
    }

    interface ActionListener {
        fun onSettings()

        /** Opens the account when signed in, and the login otherwise. */
        fun onAccount(signedIn: Boolean)
    }

    /** The focus came from the content, or the app was just opened. */
    var onFocusEnters: () -> Unit = {}

    private val tabs: List<View>
    private val homePages: List<View>
    private val avatar: ImageView
    private var selected = 0
    private var homePage = 0
    private var onTabClick: OnTabClick? = null
    private var actionListener: ActionListener? = null
    private var signedIn = false

    init {
        inflate(context, R.layout.view_tab_bar, this)
        tabs = listOf(
            R.id.button_home,
            R.id.button_category,
            R.id.button_dynamic,
            R.id.button_live,
            R.id.button_me,
            R.id.button_search
        ).map(::findViewById)
        homePages = listOf(
            R.id.button_home,
            R.id.button_home_hot,
            R.id.button_home_series,
            R.id.button_home_movie
        ).map(::findViewById)
        tabs.forEachIndexed { position, tab ->
            tab.setOnClickListener {
                select(position)
                onTabClick?.onTabSelected(position)
            }
        }
        // After the tabs, as the first of these is one of them.
        homePages.forEachIndexed { page, item ->
            item.setOnClickListener { onTabClick?.onHomePage(page) }
        }
        findViewById<View>(R.id.button_setting).setOnClickListener { actionListener?.onSettings() }
        avatar = findViewById(R.id.image_avatar)
        avatar.setOnClickListener { actionListener?.onAccount(signedIn) }
        showSelection()
        ImageLoader.loadDefaultAvatar(avatar)
    }

    override fun requestChildFocus(child: View?, focused: View?) {
        if (!hasFocus()) onFocusEnters()
        super.requestChildFocus(child, focused)
    }

    fun setOnTabClick(listener: OnTabClick) {
        onTabClick = listener
    }

    fun setActionListener(listener: ActionListener) {
        actionListener = listener
    }

    /** Marks a tab: home, category, dynamic, live, me or search. */
    fun select(position: Int) {
        selected = position
        showSelection()
    }

    /** The home page on screen, or the one that home will open with. */
    fun setHomePage(page: Int) {
        homePage = page
        showSelection()
    }

    private fun selectedItem() = if (selected == 0) homePages[homePage] else tabs[selected]

    private fun showSelection() =
        (tabs + homePages).forEach { it.isSelected = it === selectedItem() }

    /** Coming from the content, focus lands on the current tab and not on the nearest one. */
    fun focusSelected() = isShown && selectedItem().requestFocusFromTouch()

    fun setAccount(signedIn: Boolean, avatarUrl: String?) {
        this.signedIn = signedIn
        if (!signedIn) {
            ImageLoader.loadDefaultAvatar(avatar)
        } else if (!avatarUrl.isNullOrEmpty()) {
            ImageLoader.loadAvatar(avatarUrl, avatar, small = true)
        }
    }
}
