package com.sofatype.ime.hotword

import com.sofatype.ime.ImeTrace

data class DoubanCollectionOutcome(
    val collectionId: String,
    val titles: List<String>,
    val completed: Boolean,
)

class DoubanRoundResult(val collections: List<DoubanCollectionOutcome>) {

    val success: Boolean get() = collections.any { it.completed }

    val collectedTitles: List<String> get() = collections.filter { it.completed }.flatMap { it.titles }
}

class DoubanRoundFetcher(
    private val fetchBody: (String) -> String,
    private val parsePage: (String) -> DoubanPage,
    private val applyDelayMs: (Long) -> Unit,
    private val pageGapMs: () -> Long,
    private val collectionGapMs: () -> Long,
    private val collectionIds: List<String> = DoubanSource.COLLECTION_IDS,
) {

    fun fetchAll(): DoubanRoundResult {
        val outcomes = ArrayList<DoubanCollectionOutcome>(collectionIds.size)
        for (index in collectionIds.indices) {
            if (index > 0) applyDelayMs(collectionGapMs())
            outcomes.add(fetchCollection(collectionIds[index]))
        }
        return DoubanRoundResult(outcomes)
    }

    private fun fetchCollection(collectionId: String): DoubanCollectionOutcome {
        val titles = ArrayList<String>()
        var start = 0
        var completed = true
        for (page in 0 until DoubanSource.PAGE_LIMIT) {
            if (page > 0) applyDelayMs(pageGapMs())
            val data = fetchSinglePage(collectionId, start)
            if (data != null) titles.addAll(data.titles)
            if (data == null || reachedEnd(data, titles.size)) {
                completed = data != null
                break
            }
            start += DoubanSource.PAGE_SIZE
        }
        return DoubanCollectionOutcome(collectionId, titles.takeIf { completed } ?: emptyList(), completed)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun fetchSinglePage(collectionId: String, start: Int): DoubanPage? {
        val body = try {
            fetchBody(DoubanSource.pageUrl(collectionId, start))
        } catch (ignored: Exception) {
            return null
        }
        return try {
            parsePage(body)
        } catch (ignored: Exception) {
            ImeTrace.w("movie hotword page parse failed")
            null
        }
    }

    private fun reachedEnd(data: DoubanPage, fetchedCount: Int): Boolean =
        data.total?.let { fetchedCount >= it } == true ||
            data.titles.isEmpty()
}
