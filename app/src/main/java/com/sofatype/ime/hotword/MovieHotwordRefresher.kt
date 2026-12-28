package com.sofatype.ime.hotword

data class MovieHotwordRefreshOutcome(
    val poolSize: Int,
    val addedCount: Int,
    val evictedCount: Int,
)

class MovieHotwordRefresher(
    private val store: MoviePoolStore,
    private val annotatorProvider: () -> MovieTitleAnnotator?,
    private val maxPoolSize: Int = MAX_POOL_SIZE,
) {

    @Suppress("TooGenericExceptionCaught")
    fun refresh(roundTitles: List<String>): MovieHotwordRefreshOutcome? {
        val annotator = annotatorProvider() ?: return null
        val existing = try {
            store.read()
        } catch (ignored: Exception) {
            emptyList()
        }
        val merged = LinkedHashMap<String, List<String>>(existing.size)
        for (entry in existing) {
            merged[entry.word] = entry.syllables
        }
        var addedCount = 0
        for (raw in roundTitles) {
            val word = MovieTitleFilter.normalize(raw)
            val syllables = if (word != null && !merged.containsKey(word)) annotator.annotate(word) else null
            if (word != null && syllables != null) {
                merged[word] = syllables
                addedCount++
            }
        }
        var evictedCount = 0
        var excess = merged.size - maxPoolSize
        if (excess > 0) {
            val eldest = merged.keys.iterator()
            while (excess > 0 && eldest.hasNext()) {
                eldest.next()
                eldest.remove()
                evictedCount++
                excess--
            }
        }
        val entries = merged.map { (word, syllables) ->
            MoviePoolEntry(word, syllables, MovieHotwordTier.WORD_FREQ)
        }
        store.write(entries)
        return MovieHotwordRefreshOutcome(entries.size, addedCount, evictedCount)
    }

    private companion object {

        const val MAX_POOL_SIZE = 5000
    }
}
