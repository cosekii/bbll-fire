package com.xx.blbl.model.interaction

import java.io.Serializable

/** One page of comments, or of replies to a comment, as Bilibili sends it. */
class CommentPage : Serializable {
    @JvmField
    var page: Page? = null
    private val replies: List<Comment?>? = null
    private val upper: Upper? = null

    /** The pinned comment first, then the page. Empty when nothing is left. */
    fun comments(): List<Comment> {
        val top = upper?.top?.takeIf { (page ?: return@takeIf false).num <= 1 }
        top?.pinned = true
        return listOfNotNull(top) +
            replies.orEmpty().filterNotNull().filter { it.rpid != top?.rpid }
    }

    class Page : Serializable {
        @JvmField
        var num = 0

        @JvmField
        var count = 0

        @JvmField
        var acount = 0
    }

    private class Upper : Serializable {
        val top: Comment? = null
    }

    class Comment : Serializable {
        @JvmField
        var rpid = 0L

        @JvmField
        var like = 0L

        /** 1 when this account likes the comment. */
        @JvmField
        var action = 0

        @JvmField
        var rcount = 0

        @JvmField
        var ctime = 0L

        @JvmField
        var member: Member? = null
        private val content: Content? = null

        @JvmField
        @Transient
        var pinned = false

        fun name() = member?.uname.orEmpty()

        fun text() = content?.message.orEmpty().trim()

        /** The pictures of the emotes written in the text, such as "[大哭]". */
        fun emotes(): Map<String, Emote> = content?.emote.orEmpty()
            .filter { (name, emote) -> name.isNotEmpty() && emote?.url != null }
            .mapValues { checkNotNull(it.value) }

        fun pictures(): List<String> = content?.pictures.orEmpty().mapNotNull { it?.img_src }
    }

    class Member : Serializable {
        @JvmField
        var uname: String? = null

        @JvmField
        var avatar: String? = null

        @JvmField
        var level_info: Level? = null
    }

    class Level : Serializable {
        @JvmField
        var current_level = 0
    }

    private class Content : Serializable {
        val message: String? = null
        val pictures: List<Picture?>? = null
        val emote: Map<String, Emote?>? = null
    }

    class Emote : Serializable {
        @JvmField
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
