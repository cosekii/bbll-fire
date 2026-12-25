package com.xx.blbl.model

import com.google.gson.Gson
import com.xx.blbl.model.interaction.CommentPage
import org.junit.Assert.assertEquals
import org.junit.Test

class RepeatedCommentTest {
    @Test
    fun showsARepeatedCommentOnceWithItsIndent() {
        val page = Gson().fromJson(
            """{"replies":[{"rpid":5,"content":{"message":"\u3000x "}},{"rpid":5}]}""",
            CommentPage::class.java
        )
        assertEquals(listOf("\u3000x"), page.comments().map { it.text() })
    }
}
