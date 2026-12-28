package com.sofatype.ime.hotword

import com.sofatype.pinyin.DictData

class MovieTitleAnnotator(
    mainDict: DictData,
    private val overrides: Map<String, List<String>> = MoviePolyphoneTable.OVERRIDES,
) {

    private val wordReadings: Map<String, WordReading>

    private val maxDictWordLength: Int

    private val maxOverrideLength: Int

    init {
        require(
            overrides.entries.all { (key, syllables) ->
                key.isNotEmpty() && syllables.size == key.length && syllables.isValidSyllableText()
            },
        ) { "影视多音字覆盖表条目非法" }
        val best = HashMap<String, WordReading>(mainDict.entryCount)
        for (index in mainDict.entries.indices) {
            val entry = mainDict.entries[index]
            val word = mainDict.words[entry.wordId]
            val syllables = entry.syllableIds.map { mainDict.syllables[it] }
            val previous = best[word]
            if (previous == null || entry.freq > previous.freq) {
                best[word] = WordReading(syllables, entry.freq)
            }
        }
        wordReadings = best
        maxDictWordLength = best.keys.maxOfOrNull { it.length } ?: 0
        maxOverrideLength = overrides.keys.maxOfOrNull { it.length } ?: 0
    }

    fun annotate(word: String): List<String>? {
        if (word.isEmpty()) return null
        val syllables = ArrayList<String>(word.length)
        var position = 0
        while (position < word.length) {
            val segment = matchSegment(word, position) ?: return null
            syllables.addAll(segment.syllables)
            position += segment.charCount
        }
        return syllables.takeIf { it.size == word.length }
    }

    private fun matchSegment(word: String, position: Int): Segment? {
        val remaining = word.length - position
        for (length in minOf(maxOverrideLength, remaining) downTo 1) {
            val candidate = word.substring(position, position + length)
            val overridden = overrides[candidate]
            if (overridden != null) return Segment(length, overridden)
        }
        for (length in minOf(maxDictWordLength, remaining) downTo 1) {
            val candidate = word.substring(position, position + length)
            val reading = wordReadings[candidate]
            if (reading != null) return Segment(length, reading.syllables)
        }
        return null
    }

    private class Segment(val charCount: Int, val syllables: List<String>)

    private class WordReading(val syllables: List<String>, val freq: Double)
}

private fun List<String>.isValidSyllableText(): Boolean =
    all { it.isNotEmpty() && it.all { c -> c in 'a'..'z' } }
