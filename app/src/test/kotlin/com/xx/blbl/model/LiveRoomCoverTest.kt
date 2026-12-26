package com.xx.blbl.model

import com.google.gson.Gson
import com.xx.blbl.model.live.LiveRoomItem
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveRoomCoverTest {
    @Test
    fun aRoomWithoutACoverShowsItsStream() {
        val covers = mapOf(
            """{"cover":"a","keyframe":"b"}""" to "a",
            """{"cover":"","keyframe":"b"}""" to "b",
            """{"cover":null,"keyframe":null}""" to "",
            "{}" to ""
        )
        for ((json, cover) in covers) {
            assertEquals(json, cover, Gson().fromJson(json, LiveRoomItem::class.java).cover)
        }
    }
}
