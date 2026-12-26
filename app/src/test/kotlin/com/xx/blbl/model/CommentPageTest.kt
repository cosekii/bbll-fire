package com.xx.blbl.model

import com.google.gson.Gson
import com.xx.blbl.model.interaction.CommentPage
import org.junit.Assert.assertEquals
import org.junit.Test

class CommentPageTest {
    private fun comments(json: String) = Gson().fromJson(json, CommentPage::class.java).comments()

    @Test
    fun showsARepeatedCommentOnceWithItsIndent() {
        val comments =
            comments("""{"replies":[{"rpid":5,"content":{"message":"\u3000x "}},{"rpid":5}]}""")
        assertEquals(listOf("\u3000x"), comments.map { it.text() })
    }

    @Test
    fun showsThePinnedCommentOnTheFirstPageOnly() {
        val pinned = (1..2).map { page ->
            comments(
                """{"page":{"num":$page},"upper":{"top":{"rpid":7}},
                    "replies":[{"rpid":7},{"rpid":8}]}"""
            ).map { it.pinned }
        }
        assertEquals(listOf(listOf(true, false), listOf(false, false)), pinned)
        assertEquals(0, comments("""{"replies":null}""").size)
    }

    @Test
    fun knowsThePicturesOfEmotes() {
        val comment = comments(
            """{"replies":[{"content":{"message":"[a][b]","emote":{
                "[a]":{"url":"u","meta":{"size":2}},"[b]":{}}}}]}"""
        ).single()
        assertEquals(mapOf("[a]" to true), comment.emotes().mapValues { it.value.large() })
        assertEquals(0, comments("""{"replies":[{"rpid":8}]}""").single().emotes().size)
    }
}
