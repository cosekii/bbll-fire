package com.xx.blbl.model.interaction

import java.io.Serializable

/** One page of what the followed uploaders posted, as Bilibili sends it. */
class PostPage : Serializable {
    private val items: List<Post?>? = null

    /** Where the next page starts. */
    var offset: String? = null

    var has_more = false

    /** Only text and pictures: videos have a list of their own. */
    fun posts(): List<Post> = items.orEmpty().filterNotNull()
        .filter { it.text().isNotEmpty() || it.pictures().isNotEmpty() }

    class Post : Serializable {
        var id_str: String? = null

        /** Where its comments are. */
        var basic: Basic? = null
        private val modules: Modules? = null
        private val opus get() = modules?.module_dynamic?.major?.opus

        fun author() = modules?.module_author?.name

        fun time() = modules?.module_author?.pub_ts ?: 0

        fun title() = opus?.title.orEmpty()

        /** Of an article only the beginning. */
        fun text() = opus?.summary?.text.orEmpty().trim()

        fun pictures(): List<String> = opus?.pics.orEmpty().mapNotNull { it?.url }
    }

    class Basic : Serializable {
        var comment_id_str: String? = null

        var comment_type = 0
    }

    private class Modules : Serializable {
        val module_author: Author? = null
        val module_dynamic: Content? = null
    }

    private class Author : Serializable {
        val name: String? = null
        val pub_ts = 0L
    }

    private class Content : Serializable {
        val major: Major? = null
    }

    private class Major : Serializable {
        val opus: Opus? = null
    }

    private class Opus : Serializable {
        val title: String? = null
        val summary: Summary? = null
        val pics: List<Picture?>? = null
    }

    private class Summary : Serializable {
        val text: String? = null
    }

    private class Picture : Serializable {
        val url: String? = null
    }
}
