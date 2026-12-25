package com.xx.blbl.platform

import java.io.File
import java.io.Serializable
import org.afinal.simplecache.ACache

private val ACCOUNT_LISTS = listOf(
    "historyCacheList", "watchLaterCacheList", "collectionCacheList",
    "followingSeriesCacheList", "followingAnimationCacheList", "dynamicAllCacheList",
    "dynamicUserCacheList", "recommendCacheList", "laneCacheList1", "laneCacheList2"
)

/** Pages kept on disk, opened with the first one. */
class CacheFacade(directory: File) {
    private val cache by lazy { ACache.get(directory) }

    fun a(key: String): Any? = cache.getAsObject(key)

    fun b(key: String, value: Serializable?) = cache.put(key, value)

    /** Forgets the lists that belong to one account. */
    fun clearAccount() = ACCOUNT_LISTS.forEach { cache.remove(it) }

    fun clear() = cache.clear()
}
