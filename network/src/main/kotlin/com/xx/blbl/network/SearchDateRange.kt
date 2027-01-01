package com.xx.blbl.network

import com.xx.blbl.model.search.SearchType
import com.xx.blbl.network.response.SearchResponseWrapper

/** Video search in a publish time window given in epoch seconds. */
internal fun NetworkManager.searchVideoBetween(
    type: SearchType,
    keyword: String,
    page: Int,
    order: String,
    duration: Int,
    begin: Long,
    end: Long,
    tids: Int,
    callback: Answer<SearchResponseWrapper>
) {
    api.searchByTypeWbi(
        signed(
            "search_type" to type.value,
            "keyword" to keyword,
            "order" to order,
            "web_location" to "1430654",
            "duration" to duration,
            "pubtime_begin_s" to begin,
            "pubtime_end_s" to end,
            "tids" to tids,
            "page" to page,
            "page_size" to 42,
            "platform" to "pc",
            "highlight" to 0
        )
    ).answer(callback)
}
