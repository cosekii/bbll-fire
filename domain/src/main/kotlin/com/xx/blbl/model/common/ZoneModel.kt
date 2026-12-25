package com.xx.blbl.model.common

import java.io.Serializable

class ZoneModel : Serializable {
    var addr: String? = ""
    var country: String? = ""
    var province: String? = ""
    var city: String? = ""

    override fun toString() = "$addr $country$province$city"
}
