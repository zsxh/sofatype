package com.sofatype.ime.hotword

object DoubanSource {

    const val REFERER: String = "https://m.douban.com/movie/"

    const val USER_AGENT: String = "sofatype-ime-hotword"

    const val PAGE_SIZE: Int = 50

    const val PAGE_LIMIT: Int = 10

    val PAGE_GAP_MS: LongRange = 1000L..3000L

    val COLLECTION_GAP_MS: LongRange = 2000L..5000L

    val COLLECTION_IDS: List<String> = listOf(
        "tv_hot",
        "movie_hot_gaia",
        "movie_showing",
        "tv_domestic",
        "tv_american",
        "tv_animation",
        "show_hot",
    )

    fun pageUrl(collectionId: String, start: Int): String =
        "https://m.douban.com/rexxar/api/v2/subject_collection/$collectionId/items?start=$start&count=$PAGE_SIZE"
}
