package com.xx.blbl.ui.user

import android.view.View
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.interaction.PostPage
import com.xx.blbl.model.interaction.PostPage.Post
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.PostCard
import com.xx.blbl.ui.dialog.PostDialog
import com.xx.blbl.ui.screen.PagedListFragment

/** How many pages without a post to skip at once. */
private const val EMPTY_PAGES = 5

/** The text and pictures of one uploader whom the account follows. */
class PostsFragment : PagedListFragment<Post>() {
    private var offset: String? = null

    override fun hasToolbar() = true

    override fun createAdapter() = CardAdapter(::PostCard) { context, post, _ ->
        PostDialog(context, post).show()
    }

    override fun bindScreen(view: View) {
        super.bindScreen(view)
        setScreenTitle(getString(R.string.all_posts))
    }

    override fun loadPage(page: Int) {
        if (page == 1) {
            offset = null
            setLoading(true)
        }
        ask(page, EMPTY_PAGES)
    }

    /** The uploader may post only videos for a while. */
    private fun ask(page: Int, tries: Int) {
        val user = arguments?.getString("userId")
        load(page, { AppController.network().getPosts(offset, user, it) }) { answer: PostPage? ->
            offset = answer?.offset
            val posts = answer?.posts().orEmpty()
            val more = answer?.has_more == true
            if (posts.isEmpty() && more && tries > 1) {
                if (page == 1) setLoading(true)
                ask(page, tries - 1)
            } else {
                showItems(page, posts, more)
                if (page == 1) focusFirst()
            }
        }
    }
}
