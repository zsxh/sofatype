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

    const val HISTORY_TITLE_CAP: Int = 500

    const val HISTORY_TOP250_TITLE_CAP: Int = 250

    const val HISTORY_TOP250_ID: String = "movie_top250"

    const val HISTORY_TV_ID: String = "tv_high_score"

    val HISTORY_COLLECTION_IDS: List<String> = listOf(
        HISTORY_TOP250_ID,
        "movie_classic",
        "movie_high_score",
    )

    val HISTORY_CATEGORY_IDS: List<String> = HISTORY_COLLECTION_IDS + HISTORY_TV_ID

    val HISTORY_REQUEST_GAP_MS: LongRange = 2000L..5000L

    val HISTORY_CATEGORY_GAP_MS: LongRange = 5000L..10000L

    const val HISTORY_TV_PAGE_SIZE: Int = 100

    const val HISTORY_TV_PAGE_LIMIT: Int = 5

    private const val HISTORY_TV_SEARCH_URL: String =
        "https://movie.douban.com/j/new_search_subjects?sort=S&range=0,10&tags=%E7%94%B5%E8%A7%86%E5%89%A7"

    fun pageUrl(collectionId: String, start: Int): String =
        "https://m.douban.com/rexxar/api/v2/subject_collection/$collectionId/items?start=$start&count=$PAGE_SIZE"

    fun historyPageUrl(categoryId: String, start: Int): String =
        if (isTvHistory(categoryId)) {
            "$HISTORY_TV_SEARCH_URL&start=$start&limit=$HISTORY_TV_PAGE_SIZE"
        } else {
            pageUrl(categoryId, start)
        }

    fun historyPageSize(categoryId: String): Int =
        if (isTvHistory(categoryId)) HISTORY_TV_PAGE_SIZE else PAGE_SIZE

    fun historyTitleCap(categoryId: String): Int =
        if (categoryId == HISTORY_TOP250_ID) HISTORY_TOP250_TITLE_CAP else HISTORY_TITLE_CAP

    fun historyPageLimit(categoryId: String): Int =
        if (isTvHistory(categoryId)) HISTORY_TV_PAGE_LIMIT else historyTitleCap(categoryId) / PAGE_SIZE

    fun isTvHistory(categoryId: String): Boolean = categoryId == HISTORY_TV_ID
}
