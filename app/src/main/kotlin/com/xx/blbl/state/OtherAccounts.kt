package com.xx.blbl.state

import android.content.Context
import androidx.core.content.edit
import com.franmontiel.persistentcookiejar.persistence.SharedPrefsCookiePersistor
import okhttp3.Cookie

/** Accounts that stay signed in while another is used. Each has a file of its own for its cookies. */
class OtherAccounts(private val context: Context) {
    private val names = context.getSharedPreferences("otherAccounts", 0)

    private fun stored(id: Long) =
        SharedPrefsCookiePersistor(context.getSharedPreferences("account_$id", 0))

    /** The number and the name of each. */
    fun all(): List<Pair<Long, String>> =
        names.all.map { (id, name) -> id.toLong() to "$name" }.sortedBy { it.first }

    fun cookies(id: Long): List<Cookie> = stored(id).loadAll()

    // At once, because the caller deletes the only other copy next.
    fun keep(id: Long, name: String, cookies: List<Cookie>) {
        stored(id).run {
            clear()
            saveAll(cookies)
        }
        names.edit(commit = true) { putString("$id", name) }
    }

    fun forget(id: Long) {
        if ("$id" !in names) return
        names.edit(commit = true) { remove("$id") }
        stored(id).clear()
    }
}
