package com.xx.blbl.network

import com.xx.blbl.network.response.Base2Response
import com.xx.blbl.network.response.BaseResponse

interface NetResultCallback<T> {
    fun onFailure(error: Throwable?)

    fun onResponse(value: T?)
}

internal typealias Answer<T> = NetResultCallback<BaseResponse<T>>
internal typealias SeriesAnswer<T> = NetResultCallback<Base2Response<T>>
