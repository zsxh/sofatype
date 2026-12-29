package com.sofatype.ime.hotword

data class MovieHistoryRefreshOutcome(
    val poolSize: Int,
    val addedCount: Int,
)

class MovieHistoryRefresher(
    private val store: MoviePoolStore,
    private val annotatorProvider: () -> MovieTitleAnnotator?,
) {

    @Suppress("TooGenericExceptionCaught")
    fun refresh(roundTitles: List<String>): MovieHistoryRefreshOutcome? {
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
            if (word != null && !merged.containsKey(word)) {
                val syllables = annotator.annotate(word)
                if (syllables != null) {
                    merged[word] = syllables
                    addedCount++
                }
            }
        }
        val entries = merged.map { (word, syllables) ->
            MoviePoolEntry(word, syllables, MovieHotwordTier.WORD_FREQ)
        }
        store.write(entries)
        return MovieHistoryRefreshOutcome(entries.size, addedCount)
    }
}
