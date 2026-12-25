package com.xx.blbl.model.common

import java.io.Serializable

class TripleActionResultModel : Serializable {
    var coin: Boolean = false
    var fav: Boolean = false
    var like: Boolean = false
}

class GiveCoinResultModel : Serializable

class CollectionResultModel : Serializable

class CheckGiveCoinModel : Serializable {
    var multiply: Int = 0
}

class CheckFavoriteModel : Serializable {
    var favoured: Boolean = false
}
