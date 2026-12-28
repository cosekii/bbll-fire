package com.xx.blbl.ui

import android.app.Dialog
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.xx.blbl.R
import com.xx.blbl.model.interaction.PostPage
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.dialog.CommentsPanel
import com.xx.blbl.ui.dialog.PostDialog
import com.xx.blbl.ui.home.DynamicFragment
import com.xx.blbl.ui.user.PostsFragment
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode

private const val POSTS = "getPosts"

/** Text and pictures of the uploaders one follows. */
class PostsTest : ListTest() {
    private val video = """{"id_str":"9","modules":{"module_dynamic":{"major":{"archive":{}}}}}"""

    private fun post(id: Int, title: String = "", text: String = "text $id", pictures: Int = 0) =
        """{"id_str":"$id","basic":{"comment_id_str":"${id + 100}","comment_type":11},
        "modules":{"module_author":{"name":"author $id","pub_ts":1},"module_dynamic":{"major":{
        "opus":{"title":"$title","summary":{"text":"$text"},
        "pics":${List(pictures) { """{"url":"//i0.hdslb.com/$it.jpg"}""" }}}}}}}"""

    /** What [original] says, or a major of its own, passed on by "fan". */
    private fun forward(original: String, text: String = "look") =
        """{"id_str":"8","basic":{"comment_id_str":"8","comment_type":17},"orig":$original,
        "modules":{"module_author":{"name":"fan","pub_ts":1},
        "module_dynamic":{"desc":{"text":"$text"}}}}"""

    private fun original(major: String) =
        """{"modules":{"module_author":{"name":"maker"},"module_dynamic":{"major":$major}}}"""

    private fun page(vararg items: String, offset: String = "77", more: Boolean = true) {
        val data = """{"data":{"items":${items.toList()},"offset":"$offset","has_more":$more}}"""
        answer(POSTS, json<BaseResponse<PostPage>>(data))
        idle()
    }

    private fun open(): DynamicFragment = show(DynamicFragment()).apply {
        requireView().findViewById<RecyclerView>(R.id.recyclerViewLeft).row(1).performClick()
        idle()
    }

    private val DynamicFragment.cards: RecyclerView
        get() = requireView().findViewById(R.id.recyclerViewRight)

    private fun DynamicFragment.count() = checkNotNull(cards.adapter).itemCount

    private fun offsets() = asked(POSTS).map { it.first() }

    private fun Dialog.press(id: Int) {
        findViewById<View>(id).performClick()
        idle()
    }

    @Test
    fun showsTextAndPictures() = signedIn {
        val page = open()
        assertEquals(listOf<Any?>(null), offsets())
        page(video, post(1), post(2, pictures = 3), post(3, title = "title", pictures = 1))
        assertEquals("videos have their own list", 3, page.count())
        val words = page.cards.row(0)
        assertEquals("text 1", words.label(R.id.text_desc))
        assertEquals("not twice", null, words.label(R.id.textView))
        assertEquals(null, words.label(R.id.text_picture_count))
        val pictures = page.cards.row(1)
        assertEquals(null, pictures.label(R.id.text_desc))
        assertEquals("text 2", pictures.label(R.id.textView))
        assertEquals("3 图", pictures.label(R.id.text_picture_count))
        assertTrue(checkNotNull(pictures.label(R.id.textView_owner)).startsWith("author 2"))
        assertEquals("title", page.cards.row(2).label(R.id.textView))
    }

    @Test
    fun opensAPost() = signedIn {
        val page = open()
        page(post(1), post(2, pictures = 2))
        page.cards.row(0).performClick()
        idle()
        val words = dialog() as PostDialog
        assertEquals("text 1", words.findViewById<TextView>(R.id.text_description)?.text)
        assertFalse(checkNotNull(words.findViewById<View>(R.id.button_pictures)).isShown)
        words.press(R.id.button_comments)
        assertTrue(dialog() is CommentsPanel)
        assertEquals(listOf<Any?>(11, 101L, 0L, 1, 1), asked("comments").last().dropLast(1))
        dialog()?.dismiss()
        words.press(R.id.button_close)
        assertFalse(words.isShowing)
        page.cards.row(1).performClick()
        idle()
        val pictures = dialog() as PostDialog
        pictures.press(R.id.button_pictures)
        assertTrue("the pictures lie on it", dialog() !== pictures)
    }

    @Test
    fun showsAForwardedPost() = signedIn {
        val page = open()
        page(forward(post(1, title = "title", pictures = 2)))
        val card = page.cards.row(0)
        assertEquals("look\n转发 @author 1：title\ntext 1", card.label(R.id.textView))
        assertTrue(checkNotNull(card.label(R.id.textView_owner)).startsWith("fan"))
        assertEquals("2 图", card.label(R.id.text_picture_count))
        val post = page.openCard(0)
        assertEquals("看图片（2）", post.findViewById<TextView>(R.id.button_pictures).text)
        post.press(R.id.button_comments)
        assertEquals("not those of the original", 17, asked("comments").last().first())
    }

    @Test
    @Suppress("DEPRECATION")
    fun playsAForwardedVideo() = signedIn {
        val page = open()
        val archive = """{"archive":{"aid":"5","bvid":"BV5","title":"film","cover":"//c.jpg",
            "stat":{"play":"1.2万"}}}"""
        page(forward(original(archive)))
        val card = page.cards.row(0)
        assertEquals("look\n转发 @maker：film", card.label(R.id.textView))
        assertEquals(null, card.label(R.id.text_picture_count))
        val post = page.openCard(0)
        assertEquals(text(R.string.play), post.findViewById<TextView>(R.id.button_pictures).text)
        post.press(R.id.button_pictures)
        assertFalse("does not lie on the video", post.isShowing)
        val opened = activity.supportFragmentManager.fragments.last()
        val video = opened.arguments?.getSerializable("model") as VideoModel
        assertEquals(listOf(5L, "BV5", "film"), listOf(video.aid, video.bvid, video.title))
    }

    @Test
    fun saysThatTheOriginalIsGone() = signedIn {
        val page = open()
        page(forward("""{"modules":{"module_dynamic":{"major":{"none":{"tips":"gone"}}}}}"""))
        assertEquals("look\n转发：gone", page.cards.row(0).label(R.id.text_desc))
        assertFalse(page.openCard(0).findViewById<View>(R.id.button_pictures).isShown)
    }

    private fun DynamicFragment.openCard(position: Int): Dialog {
        cards.row(position).performClick()
        idle()
        return checkNotNull(dialog())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theRemoteReadsALongPost() = signedIn {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val page = open()
        page(post(1, title = "title"), post(2, text = "长文".repeat(400), pictures = 1))
        val short = page.openCard(0)
        assertEquals(R.id.button_comments, short.currentFocus?.id)
        val words = short.findViewById<TextView>(R.id.text_description).text.toString()
        assertTrue("who wrote it", words.startsWith("author 1") && words.endsWith("text 1"))
        short.dismiss()
        val long = page.openCard(1)
        val text = long.findViewById<View>(R.id.scrollView)
        assertTrue(text.isFocused)
        repeat(60) {
            for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                long.dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_DPAD_DOWN))
            }
            idle()
            if (it == 0) assertTrue(text.scrollY > 0)
        }
        assertFalse("reads to the end", text.canScrollVertically(1))
    }

    @Test
    fun loadsMore() = signedIn {
        val page = open()
        page(*Array(30) { post(it) })
        page.cards.row(29)
        assertEquals(listOf(null, "77"), offsets())
        fail(POSTS, IOException())
        idle()
        page.cards.row(0)
        page.cards.row(29)
        assertEquals("the same page again", listOf(null, "77", "77"), offsets())
        page(post(29), post(30), offset = "88", more = false)
        assertEquals("one post once", 31, page.count())
        page.cards.row(0)
        page.cards.row(30)
        assertEquals("that was the end", 3, offsets().size)
    }

    @Test
    fun skipsPagesWithoutPosts() = signedIn {
        val page = open()
        page(video, offset = "1")
        page(video, offset = "2")
        assertEquals(listOf(null, "1", "2"), offsets())
        page(post(1), more = false)
        assertEquals(1, page.count())
    }

    @Test
    fun aFailureWhileSkippingCanBeRetried() = signedIn {
        val page = open()
        page(video, offset = "1")
        val loading = page.requireView().findViewById<View>(R.id.loading_progress_bar)
        assertTrue("still looking", loading.isShown)
        fail(POSTS, IOException())
        idle()
        assertFalse(loading.isShown)
        assertTrue("not an empty page", page.showsStatus())
    }

    @Test
    fun aPostWithoutAuthor() = signedIn {
        val page = open()
        page(post(1, title = "title").replace(""""name":"author 1",""", ""))
        val words = page.openCard(0).findViewById<TextView>(R.id.text_description)
        assertFalse(words.text.toString(), "null" in words.text)
    }

    @Test
    fun givesUpAfterFivePages() = signedIn {
        open()
        repeat(5) { page(video, offset = "$it") }
        assertEquals(5, offsets().size)
        assertEquals(text(R.string.no_posts), lastToast())
    }

    @Test
    fun showsThePostsOfOneUploader() = signedIn {
        val page = show(PostsFragment().apply { arguments = bundleOf("userId" to "5") })
        assertEquals(listOf<Any?>(null, "5"), asked(POSTS).last().dropLast(1))
        page(video)
        assertEquals(
            "goes past the videos",
            listOf<Any?>("77", "5"),
            asked(POSTS).last().dropLast(1)
        )
        page(post(1), post(2), offset = "88")
        assertEquals(2, page.rows.size)
        assertEquals(listOf<Any?>("88", "5"), asked(POSTS).last().dropLast(1))
        page(post(3), more = false)
        assertEquals(3, page.rows.size)
        assertFalse(page.hasMore())
        page.list().row(0).performClick()
        idle()
        assertTrue(dialog() is PostDialog)
        page.refresh()
        assertEquals("from the newest", null, asked(POSTS).last().first())
        val sent = offsets().size
        repeat(5) { page(video) }
        assertEquals("gives up", sent + 4, offsets().size)
        assertTrue(page.showsStatus())
    }
}
