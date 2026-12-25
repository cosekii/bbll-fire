package com.xx.blbl.network.response

class BaseResponse<T> {
    var code: Int = 0
    var data: T? = null
    var message: String? = ""
}

class Base2Response<T> {
    var code: Int = 0
    var message: String? = ""
    var result: T? = null
}

class BaseBaseResponse {
    var code: Int = 0
    var message: String? = ""
}
