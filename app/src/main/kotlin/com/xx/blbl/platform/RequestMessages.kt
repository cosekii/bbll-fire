package com.xx.blbl.platform

import android.content.Context
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.network.ApiFailure
import java.io.IOException
import java.net.SocketTimeoutException

/** What to tell the viewer about a failed request. */
object RequestMessages {
    fun error(context: Context, failure: Throwable?): String {
        val code = (failure as? ApiFailure)?.code
        return when {
            limited(failure) -> {
                val signedIn = AppController.state().signedIn
                context.getString(
                    if (signedIn) {
                        R.string.request_limited_message
                    } else {
                        R.string.request_limited_signed_out
                    },
                    code
                )
            }

            code == -101 -> context.getString(R.string.expired)

            code == Int.MIN_VALUE -> context.getString(R.string.net_error)

            code != null -> "${text(context, failure.message)}（$code）"

            failure is SocketTimeoutException -> context.getString(R.string.request_timeout)

            failure is IOException -> context.getString(R.string.no_connection)

            failure?.message == "No cookies" || failure?.message == "Missing bilibili csrf" ->
                context.getString(R.string.need_sign_in)

            else -> context.getString(R.string.net_error)
        }
    }

    /** Bilibili turned the request away, which says nothing about the content itself. */
    fun limited(failure: Throwable?) =
        failure is ApiFailure && failure.code in listOf(-351, -352, -412)

    /** What Bilibili said, or a general sentence when it said nothing. */
    fun text(context: Context, message: String?): String =
        if (message.isNullOrBlank()) context.getString(R.string.net_error) else message
}
