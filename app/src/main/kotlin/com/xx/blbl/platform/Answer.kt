package com.xx.blbl.platform

import com.xx.blbl.network.NetResultCallback

/** A callback made of two functions; a failure nobody names is silent. */
internal fun <T> answer(failed: (Throwable?) -> Unit = {}, shown: (T?) -> Unit) =
    object : NetResultCallback<T> {
        override fun onResponse(value: T?) = shown(value)

        override fun onFailure(error: Throwable?) = failed(error)
    }
