package com.xx.blbl.ui.home

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.interaction.PostPage
import com.xx.blbl.model.interaction.PostPage.Post
import com.xx.blbl.model.user.UserInfoModel
import com.xx.blbl.model.user.following.BaseUserModel
import com.xx.blbl.model.user.following.FollowingProfileModel
import com.xx.blbl.model.user.following.FollowingProfileModelWrapper
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.ApiFailure
import com.xx.blbl.network.NetResultCallback
import com.xx.blbl.network.response.AllDynamicResponse
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.network.response.FollowingResponse
import com.xx.blbl.network.response.GetFollowUserWrapper
import com.xx.blbl.network.response.UserDynamicResponse
import com.xx.blbl.platform.ImageLoader
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.UiSupport
import com.xx.blbl.ui.adapter.CellPrefill
import com.xx.blbl.ui.card.Card
import com.xx.blbl.ui.card.CardAdapter
import com.xx.blbl.ui.card.PostCard
import com.xx.blbl.ui.card.VideoCard
import com.xx.blbl.ui.card.openVideo
import com.xx.blbl.ui.dialog.PostDialog
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenResult
import com.xx.blbl.ui.view.WrapContentGirdLayoutManager

private const val SAVED_AUTHORS = "dynamicUserCacheList"
private const val AHEAD = 12

/** The rows above the authors: the videos and the posts of everybody. */
private const val POSTS = 1
private const val FIRST_AUTHOR = 2

/** How many pages without a post to skip at once. */
private const val EMPTY_PAGES = 5

/** New videos or posts of everybody the user follows, or videos of the author chosen on the left. */
class DynamicFragment : BaseScreenFragment() {
    private val authors = CardAdapter({ AuthorCard(it, ::chosen) }) { _, _, after ->
        choose(authorCount() - after.size - 1)
    }
    private val videos = CardAdapter(::VideoCard, ::openVideo)
    private val posts = CardAdapter(::PostCard) { context, post, _ ->
        PostDialog(context, post).show()
    }
    private val cards get() = if (chosen == POSTS) posts else videos
    private var authorList: RecyclerView? = null
    private var videoList: RecyclerView? = null

    /** The position of the author whose videos show; the first one is everybody. */
    private var chosen = 0
    private var page = 1

    /** Where the next page of everybody starts; 0 is the newest. */
    private var offset = 0L
    private var postOffset: String? = null
    private var emptyPages = 0
    private var loadingVideos = false
    private var moreVideos = false

    private var authorPage = 0
    private var loadingAuthors = false
    private var moreAuthors = false

    /** Raised to drop the answers that are still on their way. */
    private var reloads = 0
    private var videoRequests = 0

    override fun layoutResource() = R.layout.fragment_dynamic

    override fun bindScreen(view: View) {
        chosen = 0
        moreVideos = false
        posts.setHasLoadMoreRow(false)
        showAuthors(emptyList())
        authorList = setUp(view.findViewById(R.id.recyclerViewLeft), 1, authors) {
            if (moreAuthors && !loadingAuthors) loadAuthors()
        }.apply { clipToOutline = true }
        videoList = setUp(view.findViewById(R.id.recyclerViewRight), 3, videos) {
            if (moreVideos && !loadingVideos) {
                page++
                loadVideos()
            }
        }.also(CellPrefill::start)
        reloadContent()
    }

    private fun setUp(list: RecyclerView, columns: Int, cards: CardAdapter<*>, more: () -> Unit) =
        list.apply {
            val grid = WrapContentGirdLayoutManager(context, columns)
            val nearEnd = {
                if (grid.itemCount <= grid.findLastVisibleItemPosition() + AHEAD) more()
            }
            grid.downAtEnd = Runnable(nearEnd)
            cards.setHasLoadMoreRow(false)
            adapter = cards
            layoutManager = grid
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) = nearEnd()
            })
        }

    override fun reloadContent() {
        reloads++
        videoRequests++
        loadingVideos = false
        loadingAuthors = false
        moreAuthors = false
        if (!applicationState().signedIn) return showSignIn()
        showContent()
        setLoading(true)
        if (authorCount() == FIRST_AUTHOR) showSavedAuthors()
        AppController.network().getFollowing(
            latest(
                { answer: BaseResponse<FollowingResponse> ->
                    val recent = answer.data?.items
                    if (recent == null) {
                        loadEveryAuthor()
                    } else {
                        showAuthors(recent)
                        val saved = ArrayList(recent)
                        runIo { applicationState().cache.write(SAVED_AUTHORS, saved) }
                        startAuthorPages()
                        loadNewest()
                    }
                },
                // The list of all follows may work when this one is refused.
                { if (it is ApiFailure) loadEveryAuthor() else failed(it, true) }
            )
        )
    }

    private fun <T> latest(shown: (T) -> Unit, failed: (Throwable?) -> Unit): NetResultCallback<T> {
        val reload = reloads
        val answer = ScreenResult.bind(this, shown, failed)
        return object : NetResultCallback<T> {
            override fun onResponse(value: T?) {
                if (reload == reloads) answer.onResponse(value)
            }

            override fun onFailure(error: Throwable?) {
                if (reload == reloads) answer.onFailure(error)
            }
        }
    }

    private fun authorCount(): Int = authors.items.size

    /** In place, so that the focus stays on its row. */
    private fun showAuthors(some: List<FollowingProfileModelWrapper>) {
        val before = authorCount()
        val everybody = List(FIRST_AUTHOR) {
            FollowingProfileModelWrapper().apply { defaultItem = it + 1 }
        }
        val rows = everybody + some
        authors.items.clear()
        authors.items.addAll(rows)
        authors.notifyItemRangeChanged(0, minOf(before, rows.size), "author")
        if (rows.size > before) {
            authors.notifyItemRangeInserted(before, rows.size - before)
        } else {
            authors.notifyItemRangeRemoved(rows.size, before - rows.size)
        }
    }

    private fun showSavedAuthors() {
        val request = reloads
        runIo {
            val saved = applicationState().cache.read(SAVED_AUTHORS) as? List<*> ?: return@runIo
            runOnMain {
                if (request == reloads && screenView != null && authorCount() == FIRST_AUTHOR) {
                    showAuthors(saved.filterIsInstance<FollowingProfileModelWrapper>())
                }
            }
        }
    }

    private fun startAuthorPages() {
        authorPage = 0
        moreAuthors = true
    }

    private fun loadEveryAuthor() {
        startAuthorPages()
        loadAuthors(::loadNewest)
    }

    /** The next page of all follows, below the few that posted something. */
    private fun loadAuthors(then: () -> Unit = {}) {
        loadingAuthors = true
        authorPage++
        AppController.network().getFollowing(
            "${applicationState().userId}",
            authorPage,
            latest(
                { answer: BaseResponse<GetFollowUserWrapper> ->
                    loadingAuthors = false
                    answer.data?.list?.let(::addAuthors)
                    then()
                },
                {
                    loadingAuthors = false
                    authorPage--
                    if (authorPage == 0 && !loadingVideos) failed(it, true) else say(it)
                }
            )
        )
    }

    private fun addAuthors(more: List<UserInfoModel>) {
        moreAuthors = more.isNotEmpty()
        val known = authors.items
            .mapNotNull { (it as FollowingProfileModelWrapper).user_profile?.info?.uid }.toSet()
        authors.appendItems(more.filter { it.mid !in known }.map(::author))
    }

    private fun author(user: UserInfoModel) = FollowingProfileModelWrapper().apply {
        user_profile = FollowingProfileModel().apply {
            info = BaseUserModel().apply {
                uid = user.mid
                uname = user.uname
                face = user.face
            }
        }
    }

    private fun choose(position: Int) {
        val before = chosen
        chosen = position
        for (row in listOf(before, position)) authors.notifyItemChanged(row, "chosen")
        if (videoList?.adapter !== cards) videoList?.adapter = cards
        loadNewest()
    }

    private fun loadNewest() {
        page = 1
        offset = 0
        postOffset = null
        emptyPages = 0
        loadVideos()
    }

    private fun loadVideos() {
        val request = ++videoRequests
        loadingVideos = true
        if (page == 1 || cards.items.isEmpty()) setLoading(true)

        fun <T> answer(rows: (T) -> List<Any>?) = latest<BaseResponse<T>>(
            { answer ->
                if (request == videoRequests) {
                    loadingVideos = false
                    setLoading(false)
                    answer.data?.let(rows)?.let(::showVideos)
                }
            },
            { if (request == videoRequests) videosFailed(it) }
        )
        if (chosen == 0) {
            AppController.network().getAllDynamic(
                page,
                offset.takeIf { it != 0L },
                answer<AllDynamicResponse> {
                    offset = it.offset
                    it.items
                }
            )
            return
        }
        if (chosen == POSTS) {
            AppController.network().getPosts(
                postOffset,
                null,
                answer<PostPage> {
                    postOffset = it.offset
                    moreVideos = it.has_more
                    it.posts()
                }
            )
            return
        }
        val author = authors.items.getOrNull(chosen) as FollowingProfileModelWrapper?
        val user = author?.user_profile?.info?.uid.orEmpty()
        if (user.isEmpty()) {
            loadingVideos = false
            setLoading(false)
        } else {
            AppController.network()
                .getUserDynamic(user, page, 20, answer<UserDynamicResponse> { it.archives })
        }
    }

    private fun showVideos(more: List<Any>) {
        if (chosen != POSTS) moreVideos = more.isNotEmpty()
        if (page == 1) {
            cards.replaceItems(more)
        } else {
            val known = cards.items.mapTo(HashSet(), ::key)
            cards.appendItems(more.filter { key(it) == 0L || known.add(key(it)) })
        }
        if (chosen == POSTS) skipEmptyPages(more.isEmpty())
    }

    private fun key(row: Any?) = (row as? VideoModel)?.aid ?: (row as? Post)?.id_str

    /** Followed uploaders may post only videos for a while. */
    private fun skipEmptyPages(empty: Boolean) {
        emptyPages = if (empty) emptyPages + 1 else 0
        if (empty && moreVideos && emptyPages < EMPTY_PAGES) {
            page++
            loadVideos()
        } else if (posts.items.isEmpty()) {
            UiSupport.toast(requireContext(), getString(R.string.no_posts))
        }
    }

    private fun videosFailed(error: Throwable?) {
        val first = page == 1
        // The next scroll asks for the same page again.
        if (!first) page--
        failed(error, first || cards.items.isEmpty())
    }

    private fun failed(error: Throwable?, first: Boolean) {
        loadingVideos = false
        setLoading(false)
        // Whatever the page already shows stays.
        if (first && cards.items.isEmpty()) {
            showError(RequestMessages.error(requireContext(), error))
        } else {
            say(error)
        }
    }

    private fun say(error: Throwable?) =
        UiSupport.toast(requireContext(), RequestMessages.error(requireContext(), error))

    override fun screenHiddenChanged(hidden: Boolean) {
        if (!hidden) cards.lastFocusedItem?.requestFocus()
    }

    override fun onMessageEvent(event: String) {
        val reloading = listOf("signIn", "updateUserInfo", "signOut", "clickTab2", "keyMenuPress")
        if (!isHidden && event in reloading) reloadContent()
    }

    override fun releaseScreenView() {
        authorList?.adapter = null
        videoList?.adapter = null
        authorList = null
        videoList = null
        authors.lastFocusedItem = null
        videos.lastFocusedItem = null
        videos.items.clear()
        posts.lastFocusedItem = null
        posts.items.clear()
        super.releaseScreenView()
    }
}

private class AuthorCard(parent: ViewGroup, private val chosen: () -> Int) :
    Card<FollowingProfileModelWrapper>(parent, R.layout.cell_following) {
    private val avatar: ImageView = itemView.findViewById(R.id.image_avatar)
    private val name: TextView = itemView.findViewById(R.id.text_name)

    override fun bind(item: FollowingProfileModelWrapper) {
        val author = item.user_profile?.info
        if (item.defaultItem != 0) {
            val posts = item.defaultItem == POSTS + 1
            name.setText(if (posts) R.string.all_posts else R.string.all_dynamic)
            Glide.with(avatar.context.applicationContext).load(R.mipmap.icon_dynamic).into(avatar)
        } else if (author != null) {
            name.text = author.uname
            ImageLoader.loadAvatar(author.face.orEmpty(), avatar)
        }
        val shows = bindingAdapterPosition == chosen()
        itemView.isSelected = shows
        itemView.findViewById<View>(R.id.indicator).isInvisible = !shows
    }
}
