package com.sofatype.ime.hotword

data class DoubanHistoryCategoryOutcome(
    val categoryId: String,
    val titles: List<String>,
    val completed: Boolean,
)

class DoubanHistoryRoundFetcher(
    private val fetchBody: (String) -> String,
    private val parseCollectionPage: (String) -> DoubanPage,
    private val parseSearchPage: (String) -> DoubanPage,
    private val applyDelayMs: (Long) -> Unit,
    private val requestGapMs: () -> Long,
    private val categoryGapMs: () -> Long,
    private val categoryIds: List<String> = DoubanSource.HISTORY_CATEGORY_IDS,
) {

    fun fetchPending(completedIds: Set<String>): List<DoubanHistoryCategoryOutcome> {
        val pending = categoryIds.filter { it !in completedIds }
        val outcomes = ArrayList<DoubanHistoryCategoryOutcome>(pending.size)
        for (index in pending.indices) {
            if (index > 0) applyDelayMs(categoryGapMs())
            outcomes.add(fetchCategory(pending[index]))
        }
        return outcomes
    }

    fun fetchCategory(categoryId: String): DoubanHistoryCategoryOutcome {
        val pageSize = DoubanSource.historyPageSize(categoryId)
        val pageLimit = DoubanSource.historyPageLimit(categoryId)
        val cap = DoubanSource.historyTitleCap(categoryId)
        val titles = ArrayList<String>(cap)
        for (page in 0 until pageLimit) {
            if (page > 0) applyDelayMs(requestGapMs())
            val data = fetchSinglePage(categoryId, page * pageSize) ?: return failed(categoryId)
            val pageEmpty = data.titles.isEmpty()
            if (!pageEmpty) titles.addAll(data.titles)
            val reachedCap = titles.size >= cap
            val total = data.total
            val reachedTotal = total != null && titles.size.toLong() >= total
            if (pageEmpty || reachedCap || reachedTotal) break
        }
        return DoubanHistoryCategoryOutcome(
            categoryId,
            titles.take(cap),
            completed = true,
        )
    }

    @Suppress("TooGenericExceptionCaught")
    private fun fetchSinglePage(categoryId: String, start: Int): DoubanPage? = try {
        val body = fetchBody(DoubanSource.historyPageUrl(categoryId, start))
        if (DoubanSource.isTvHistory(categoryId)) parseSearchPage(body) else parseCollectionPage(body)
    } catch (ignored: Exception) {
        null
    }

    private fun failed(categoryId: String): DoubanHistoryCategoryOutcome =
        DoubanHistoryCategoryOutcome(categoryId, emptyList(), completed = false)
}
