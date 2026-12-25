package com.xx.blbl.model.user

import java.io.Serializable

class ScanQrModel : Serializable {
    var url: String? = ""
    var qrcode_key: String? = ""
}

class SignInResultModel : Serializable {
    var code: Int = 0
    var message: String? = ""
}

class SignOutModel : Serializable
