package com.xx.blbl.model.interaction

import java.io.Serializable

/** One page of comments, or of replies to a comment, as Bilibili sends it. */
class CommentPage : Serializable {
    var page: Page? = null
    private val replies: List<Comment?>? = null
    private val upper: Upper? = null

    /** The pinned comment first, then the page. Empty when nothing is left. */
    fun comments(): List<Comment> {
        val top = upper?.top?.takeIf { (page ?: return@takeIf false).num <= 1 }
        top?.pinned = true
        return (listOf(top) + replies.orEmpty()).filterNotNull().distinctBy { it.rpid }
    }

    class Page : Serializable {
        var num = 0

        var count = 0

        var acount = 0
    }

    private class Upper : Serializable {
        val top: Comment? = null
    }

    class Comment : Serializable {
        var rpid = 0L

        var like = 0L

        /** 1 when this account likes the comment. */
        var action = 0

        var rcount = 0

        var ctime = 0L

        var member: Member? = null
        private val content: Content? = null

        @Transient
        var pinned = false

        fun name() = member?.uname.orEmpty()

        fun text() = content?.message.orEmpty().trim { it <= ' ' }

        /** The pictures of the emotes written in the text, such as "[大哭]". */
        fun emotes(): Map<String, Emote> = content?.emote.orEmpty()
            .filter { (name, emote) -> name.isNotEmpty() && emote?.url != null }
            .mapValues { checkNotNull(it.value) }

        fun pictures(): List<String> = content?.pictures.orEmpty().mapNotNull { it?.img_src }
    }

    class Member : Serializable {
        var uname: String? = null

        var avatar: String? = null

        var level_info: Level? = null
    }

    class Level : Serializable {
        var current_level = 0
    }

    private class Content : Serializable {
        val message: String? = null
        val pictures: List<Picture?>? = null
        val emote: Map<String, Emote?>? = null
    }

    class Emote : Serializable {
        var url: String? = null
        private val meta: Meta? = null

        /** A size of 1 fits a line of text, 2 is a sticker. */
        fun large() = meta?.size == 2
    }

    private class Meta : Serializable {
        val size = 0
    }

    private class Picture : Serializable {
        val img_src: String? = null
    }
}
