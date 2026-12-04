package com.sofatype.pinyin.tools

import com.sofatype.pinyin.DictData

object DictBuilder {

    class Stats(
        val lineCount: Int,
        val entryCount: Int,
        val skippedLineCount: Int,
        val syllableCount: Int,
        val wordCount: Int,
    )

    fun build(lines: Sequence<String>): Pair<DictData, Stats> {
        val acc = DictAccumulator()
        for (raw in lines) {
            acc.accept(raw)
        }

        val syllables = acc.syllableSet.sorted()
        val syllableId = HashMap<String, Int>(syllables.size)
        syllables.forEachIndexed { i, s -> syllableId[s] = i }

        val entries = ArrayList<DictData.Entry>(acc.entrySyllableTexts.size)
        for (i in acc.entrySyllableTexts.indices) {
            val texts = acc.entrySyllableTexts[i]
            val ids = IntArray(texts.size) { j -> syllableId[texts[j]]!! }
            entries.add(DictData.Entry(ids, acc.entryWordIds[i], acc.entryFreqs[i]))
        }

        return Pair(
            DictData(syllables, acc.words, entries),
            Stats(acc.lineCount, entries.size, acc.skipped, syllables.size, acc.words.size),
        )
    }

    private class DictAccumulator {
        var lineCount = 0
        var skipped = 0
        val syllableSet = HashSet<String>(512)
        val wordIndex = HashMap<String, Int>(65_105)
        val words = ArrayList<String>(65_105)
        val entrySyllableTexts = ArrayList<List<String>>(65_105)
        val entryWordIds = ArrayList<Int>(65_105)
        val entryFreqs = ArrayList<Double>(65_105)

        fun accept(raw: String) {
            val line = raw.trim()
            if (line.isEmpty()) return
            lineCount++
            val t = line.split(' ').filter { it.isNotEmpty() }
            if (t.size < 4) {
                skipped++
                return
            }
            val word = t[0]
            val freq = t[1].toDoubleOrNull()
            if (freq == null) {
                skipped++
                return
            }
            val sylTexts = t.subList(3, t.size)
            if (sylTexts.size != word.length || sylTexts.any { s -> s.isEmpty() || s.any { c -> c !in 'a'..'z' } }) {
                skipped++
                return
            }

            val wordId = wordIndex.getOrPut(word) {
                words.add(word)
                words.size - 1
            }
            syllableSet.addAll(sylTexts)
            entrySyllableTexts.add(sylTexts.toList())
            entryWordIds.add(wordId)
            entryFreqs.add(freq)
        }
    }
}
