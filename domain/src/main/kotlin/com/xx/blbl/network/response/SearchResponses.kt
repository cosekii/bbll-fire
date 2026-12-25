package com.xx.blbl.network.response

import com.xx.blbl.model.search.HotWordModel
import com.xx.blbl.model.search.SearchItemModel
import com.xx.blbl.model.search.SearchSuggestModel
import java.io.Serializable

class SearchResponseWrapper : Serializable {
    var numPages: Int = 0
    var result: List<SearchItemModel>? = null
}

class SearchSuggestWrapper : Serializable {
    var tag: List<SearchSuggestModel>? = null
}

class HotWordWrapper : Serializable {
    var list: List<HotWordModel>? = null
}
