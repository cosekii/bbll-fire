package com.xx.blbl.ui

import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import com.xx.blbl.R
import com.xx.blbl.model.common.CheckFavoriteModel
import com.xx.blbl.model.common.CheckGiveCoinModel
import com.xx.blbl.model.video.VideoModel
import com.xx.blbl.model.video.detail.VideoDetailModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.ui.catalog.VideoDetailFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DETAIL = "getVideoDetail"

/** The text label under the three icon actions of a video page. */
class VideoHeaderCaptionTest : ListTest() {
    private val known = video(more = ""","pic":"//known"""")

    private fun open(vararg arguments: Pair<String, Any?> = arrayOf("model" to known)) =
        show(VideoDetailFragment().apply { this.arguments = bundleOf(*arguments) })

    private fun shown(): VideoDetailFragment {
        val page = open()
        val body = """{"code":0,"data":{"View":{"aid":1,"title":"Title"}}}"""
        answer(DETAIL, json<BaseResponse<VideoDetailModel>>(body))
        idle()
        return page
    }

    private fun VideoDetailFragment.line0(): View {
        list().scrollToPosition(0)
        idle()
        return checkNotNull(list().findViewHolderForAdapterPosition(0)).itemView
    }

    private fun VideoDetailFragment.caption(): TextView? = line0().findViewById(R.id.action_caption)

    private fun state(code: Int): BaseResponse<Any> =
        json("""{"code":$code,"message":"refused","data":null}""")

    private fun answerStates(liked: Int, coins: Int, kept: Boolean) {
        answer("hasLike", json<BaseResponse<Int>>("""{"data":$liked}"""))
        answer(
            "hasGiveCoin",
            json<BaseResponse<CheckGiveCoinModel>>("""{"data":{"multiply":$coins}}""")
        )
        answer(
            "hasCollection",
            json<BaseResponse<CheckFavoriteModel>>("""{"data":{"favoured":$kept}}""")
        )
        idle()
    }

    @Test
    fun captionsTheActionIconsSignedOut() {
        account.signedIn = false
        val page = shown()
        val head = page.line0()
        val caption = checkNotNull(page.caption()) { "header has a caption label" }
        val cases = listOf(
            R.id.button_like to R.string.like,
            R.id.button_coin to R.string.give_coin,
            R.id.button_favorite to R.string.collection
        )
        for ((id, label) in cases) {
            val icon = head.findViewById<View>(id)
            icon.requestFocus()
            idle()
            assertTrue("caption shows on $id", caption.isShown)
            assertEquals(text(label), caption.text.toString())
            assertEquals(text(label), icon.contentDescription?.toString())
            val iconCentre = icon.left + icon.width / 2.0
            val captionCentre = caption.left + caption.translationX + caption.width / 2.0
            assertEquals("caption centred under $id", iconCentre, captionCentre, 1.0)
            assertTrue("caption below button $id", caption.top >= icon.bottom)
            assertTrue("caption inside header, not clipped", caption.bottom <= head.height)
        }
        head.findViewById<View>(R.id.button_play).requestFocus()
        idle()
        assertFalse("hidden when a non-action button is focused", caption.isShown)
        head.findViewById<View>(R.id.button_like).requestFocus()
        idle()
        assertTrue(caption.isShown)
        head.findViewById<View>(R.id.button_uploader).requestFocus()
        idle()
        assertFalse("hidden when focus leaves the three icons", caption.isShown)
        assertEquals(0, asked("hasLike").size)
        assertEquals(0, asked("hasGiveCoin").size)
        assertEquals(0, asked("hasCollection").size)

        val like = head.findViewById<View>(R.id.button_like)
        val coin = head.findViewById<View>(R.id.button_coin)
        val likeGlyph = (like.width - like.paddingLeft - like.paddingRight) * (15.942f / 20f)
        val coinGlyph = (coin.width - coin.paddingLeft - coin.paddingRight) * (23.636f / 24f)
        assertEquals("like glyph drawn the size of coin", coinGlyph, likeGlyph, 2f)
    }

    @Test
    fun captionsTheStateOfWhatTheUserDid() = signedIn {
        val page = shown()
        answerStates(1, 2, true)
        val head = page.line0()
        val caption = checkNotNull(page.caption())
        val cases = listOf(
            Triple(R.id.button_like, R.string.liked_, R.string.like),
            Triple(R.id.button_coin, R.string.give_coin_, R.string.give_coin),
            Triple(R.id.button_favorite, R.string.collection_, R.string.collection)
        )
        for ((id, done, plain) in cases) {
            val icon = head.findViewById<View>(id)
            icon.requestFocus()
            idle()
            assertTrue(caption.isShown)
            assertEquals(text(done), caption.text.toString())
            assertEquals(text(done), icon.contentDescription?.toString())
            answerStates(0, 0, false)
            idle()
            assertEquals(
                "caption follows state change while focused",
                text(plain),
                caption.text.toString()
            )
            assertEquals(text(plain), icon.contentDescription?.toString())
            answerStates(1, 2, true)
            idle()
        }
        answerStates(0, 0, false)
        head.findViewById<View>(R.id.button_like).requestFocus()
        idle()
        assertEquals(text(R.string.like), caption.text.toString())
        head.findViewById<View>(R.id.button_like).performClick()
        idle()
        answer("like", state(0))
        idle()
        assertEquals("caption follows a like press", text(R.string.liked_), caption.text.toString())
    }
}
