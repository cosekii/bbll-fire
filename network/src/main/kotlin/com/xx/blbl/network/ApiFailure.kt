package com.xx.blbl.network

import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseBaseResponse
import com.xx.blbl.network.response.BaseResponse
import java.io.IOException

/** A refusal of Bilibili. The negative codes are its own, or an HTTP status such as -412. */
class ApiFailure private constructor(@JvmField val code: Int, message: String?) :
    IOException(message) {
    companion object {
        internal fun fromStatus(status: Int) = ApiFailure(-status, "HTTP $status")

        /** The refusal in an answer that arrived, or null if there is none. */
        @JvmStatic
        fun fromResponse(response: Any?): ApiFailure? {
            val (code, message) = when (response) {
                null -> Int.MIN_VALUE to "Empty response"
                is BaseResponse<*> -> response.code to response.message
                is Base2Response<*> -> response.code to response.message
                is BaseBaseResponse -> response.code to response.message
                else -> return null
            }
            return if (code == 0) null else ApiFailure(code, message)
        }
    }
}
