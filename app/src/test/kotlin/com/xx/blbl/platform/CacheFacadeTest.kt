package com.xx.blbl.platform

import com.xx.blbl.playback.AppTest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheFacadeTest : AppTest() {
    private val folder by lazy { File(app.cacheDir, "pages") }
    private val cache by lazy { CacheFacade(folder) }

    @Test
    fun keepsPagesForTheNextStart() {
        cache.write("recent", arrayListOf("猫", "cat"))
        assertEquals(listOf("猫", "cat"), CacheFacade(folder).read("recent"))
        assertNull(cache.read("other"))
        cache.write("recent", arrayListOf("dog"))
        assertEquals(listOf("dog"), cache.read("recent"))
        assertEquals("nothing else stays", 1, folder.list()?.size)
    }

    @Test
    fun findsThePagesOfEarlierVersions() {
        cache.write("recent", "kept")
        // ASimpleCache named the file after the hash of the key, up to version 0.3.8.
        assertTrue(File(folder, "recent".hashCode().toString()).isFile)
    }

    @Test
    fun aDamagedPageIsMissing() {
        cache.write("recent", "kept")
        File(folder, "recent".hashCode().toString()).writeText("damaged")
        assertNull(cache.read("recent"))
        cache.write("recent", "again")
        assertEquals("again", cache.read("recent"))
    }

    @Test
    fun aFailedSaveKeepsTheLastPage() {
        cache.write("recent", "kept")
        cache.write("recent", arrayListOf(Any()))
        assertEquals("kept", cache.read("recent"))
        folder.deleteRecursively()
        folder.writeText("not a folder")
        cache.write("recent", "lost")
        assertNull(cache.read("recent"))
        folder.delete()
    }

    @Test
    fun forgetsTheListsOfAnAccount() {
        cache.write("historyCacheList", "mine")
        cache.write("hotCacheList", "everyone's")
        cache.clearAccount()
        assertNull(cache.read("historyCacheList"))
        assertEquals("everyone's", cache.read("hotCacheList"))
        cache.clear()
        assertNull(cache.read("hotCacheList"))
    }
}
