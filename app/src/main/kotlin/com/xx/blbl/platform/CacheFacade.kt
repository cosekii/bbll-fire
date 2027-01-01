package com.xx.blbl.platform

import android.util.Log
import java.io.File
import java.io.IOException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

private val ACCOUNT_LISTS = listOf(
    "historyCacheList", "watchLaterCacheList", "collectionCacheList", "subscriptionCacheList",
    "followingSeriesCacheList", "followingAnimationCacheList", "dynamicAllCacheList",
    "dynamicUserCacheList", "recommendCacheList", "laneCacheList1", "laneCacheList2"
)

/** Pages kept on disk, one file for each key. */
class CacheFacade(private val directory: File) {
    /** The names that the earlier versions used, so an update keeps the recent searches. */
    private fun file(key: String) = File(directory, key.hashCode().toString())

    /** Null when there is none, or when an earlier version of the app wrote it differently. */
    fun read(key: String): Any? = try {
        file(key).takeIf { it.exists() }
            ?.let {
                ObjectInputStream(it.inputStream().buffered()).use(ObjectInputStream::readObject)
            }
    } catch (unreadable: Exception) {
        Log.w("BBLL", "Could not read $key", unreadable)
        null
    }

    @Synchronized
    fun write(key: String, value: Serializable?, keep: () -> Boolean = { true }) {
        if (!keep()) return
        val next = File(directory, "${key.hashCode()}.new")
        try {
            directory.mkdirs()
            ObjectOutputStream(next.outputStream().buffered()).use { it.writeObject(value) }
            next.renameTo(file(key))
        } catch (unwritable: IOException) {
            Log.w("BBLL", "Could not keep $key", unwritable)
        }
    }

    /** Forgets the lists that belong to one account. */
    @Synchronized
    fun clearAccount() = ACCOUNT_LISTS.forEach { file(it).delete() }

    @Synchronized
    fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }
}
