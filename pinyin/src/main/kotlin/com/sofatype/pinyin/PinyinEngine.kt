package com.sofatype.pinyin

import java.io.InputStream
import kotlin.math.ln

data class Candidate(val word: String, val freq: Double)

@Suppress("TooManyFunctions")
class PinyinEngine private constructor(
    private val data: DictData,
    private val segmenter: PinyinSegmenter,
    private val incompletePenalty: Double,
) {

    private val quanpins: Array<String> = Array(data.entryCount) { i ->
        val e = data.entries[i]
        buildString(e.syllableIds.size * 4) {
            for (id in e.syllableIds) append(data.syllables[id])
        }
    }

    private val initials: Array<String> = Array(data.entryCount) { i ->
        val e = data.entries[i]
        buildString(e.syllableIds.size) {
            for (id in e.syllableIds) append(data.syllables[id][0])
        }
    }

    private val buckets: HashMap<String, IntArray>

    private val initialBuckets: HashMap<Char, IntArray>

    init {
        val grouped = HashMap<String, MutableList<Int>>()
        val byInitial = HashMap<Char, MutableList<Int>>()
        for (i in 0 until data.entryCount) {
            val first = data.syllables[data.entries[i].syllableIds[0]]
            grouped.getOrPut(first) { ArrayList() }.add(i)
            byInitial.getOrPut(initials[i][0]) { ArrayList() }.add(i)
        }
        buckets = HashMap(grouped.size)
        for ((k, v) in grouped) buckets[k] = v.toIntArray()
        initialBuckets = HashMap(byInitial.size)
        for ((k, v) in byInitial) initialBuckets[k] = v.toIntArray()
    }

    fun query(input: String, limit: Int = DEFAULT_LIMIT): List<Candidate> {
        if (limit <= 0 || input.length > MAX_INPUT_LEN) return emptyList()
        if (!PinyinSegmenter.isValidInput(input)) return emptyList()

        val pool = HashMap<Int, Match>()
        if (input.length == 1) {
            collectAbbr(input, pool)
        } else {
            collectFull(input, pool)
            collectAbbr(input, pool)
            collectMixed(input, pool)
        }
        return sortMatches(pool)
            .take(limit)
            .map { (wordId, match) -> Candidate(data.words[wordId], match.freq) }
    }

    private fun collectFull(input: String, pool: HashMap<Int, Match>) {
        for (head in segmenter.firstSyllables(input)) {
            val bucket = buckets[head] ?: continue
            for (i in bucket) {
                if (!quanpins[i].startsWith(input)) continue
                absorbMatch(pool, data.entries[i], i, fullIncomplete(data.entries[i], input))
            }
        }
    }

    private fun collectAbbr(input: String, pool: HashMap<Int, Match>) {
        if (input.isEmpty()) return
        val bucket = initialBuckets[input[0]] ?: return
        for (i in bucket) {
            if (!initials[i].startsWith(input)) continue
            val entry = data.entries[i]
            absorbMatch(pool, entry, i, (entry.syllableIds.size - input.length).toDouble())
        }
    }

    private fun collectMixed(input: String, pool: HashMap<Int, Match>) {
        if (input.isEmpty()) return
        val bucket = initialBuckets[input[0]] ?: return
        for (i in bucket) {
            val entry = data.entries[i]
            val incomplete = mixedIncomplete(input, entry) ?: continue
            absorbMatch(pool, entry, i, incomplete)
        }
    }

    private fun absorbMatch(pool: HashMap<Int, Match>, entry: DictData.Entry, entryIndex: Int, incomplete: Double) {
        val prev = pool[entry.wordId]
        if (prev == null || beatsMatch(prev, entry, entryIndex, incomplete)) {
            pool[entry.wordId] = Match(incomplete, entry.freq, entryIndex, scoreOf(entry.freq, incomplete))
        }
    }

    private fun beatsMatch(prev: Match, entry: DictData.Entry, entryIndex: Int, incomplete: Double): Boolean =
        incomplete < prev.incomplete || (incomplete == prev.incomplete && beatsOnTie(prev, entry, entryIndex))

    private fun beatsOnTie(prev: Match, entry: DictData.Entry, entryIndex: Int): Boolean =
        entry.freq > prev.freq || (entry.freq == prev.freq && entryIndex < prev.entryIndex)

    private fun scoreOf(freq: Double, incomplete: Double): Double =
        if (freq > 0.0) ln(freq) - incompletePenalty * incomplete else Double.NEGATIVE_INFINITY

    private fun fullIncomplete(entry: DictData.Entry, input: String): Double {
        var covered = 0
        for (j in entry.syllableIds.indices) {
            val len = data.syllables[entry.syllableIds[j]].length
            val next = covered + len
            if (next == input.length) return (entry.syllableIds.size - j - 1).toDouble()
            if (next > input.length) {
                return entry.syllableIds.size - j - (input.length - covered).toDouble() / len
            }
            covered = next
        }
        return 0.0
    }

    private fun mixedIncomplete(input: String, entry: DictData.Entry): Double? {
        val n = entry.syllableIds.size
        val len = input.length
        val reach = Array(len + 1) { BooleanArray(n) }
        reach[0][0] = true
        var best = Double.POSITIVE_INFINITY
        for (p in 0 until len) {
            for (i in 0 until n) {
                if (!reach[p][i]) continue
                best = minOf(best, advanceMixed(input, entry, p, i, reach))
            }
        }
        return if (best.isInfinite()) null else best
    }

    private fun advanceMixed(
        input: String,
        entry: DictData.Entry,
        p: Int,
        i: Int,
        reach: Array<BooleanArray>,
    ): Double {
        val len = input.length
        val n = entry.syllableIds.size
        val syl = data.syllables[entry.syllableIds[i]]
        var best = Double.POSITIVE_INFINITY

        if (len - p >= syl.length && input.regionMatches(p, syl, 0, syl.length)) {
            best = consume(len, p + syl.length, n, i, reach, best)
        }

        if (hasRetroflexShape(syl) && len - p >= 2 && input.regionMatches(p, syl, 0, 2)) {
            best = consume(len, p + 2, n, i, reach, best)
        }

        if (input[p] == syl[0]) {
            best = consume(len, p + 1, n, i, reach, best)
        }

        if (len - p < syl.length && syl.regionMatches(0, input, p, len - p)) {
            best = minOf(best, n - i - (len - p).toDouble() / syl.length)
        }
        return best
    }

    private fun consume(len: Int, next: Int, n: Int, i: Int, reach: Array<BooleanArray>, best: Double): Double =
        if (next == len) {
            minOf(best, (n - i - 1).toDouble())
        } else {
            if (i + 1 < n) reach[next][i + 1] = true
            best
        }

    private fun hasRetroflexShape(syllable: String): Boolean =
        syllable.length >= 2 && isRetroflexInitial(syllable)

    private fun isRetroflexInitial(syllable: String): Boolean =
        syllable[1] == 'h' && (syllable[0] == 'z' || syllable[0] == 'c' || syllable[0] == 's')

    private fun sortMatches(pool: HashMap<Int, Match>): List<Pair<Int, Match>> {
        if (pool.isEmpty()) return emptyList()
        return pool.entries
            .sortedWith(
                compareByDescending<Map.Entry<Int, Match>> { if (it.value.incomplete == 0.0) 1 else 0 }
                    .thenByDescending { it.value.score }
                    .thenBy { it.value.entryIndex },
            )
            .map { it.key to it.value }
    }

    private class Match(
        val incomplete: Double,
        val freq: Double,
        val entryIndex: Int,
        val score: Double,
    )

    val entryCount: Int get() = data.entryCount

    val syllableCount: Int get() = data.syllables.size

    companion object {

        const val DEFAULT_LIMIT: Int = 20

        const val MAX_INPUT_LEN: Int = 20

        const val INCOMPLETE_PENALTY: Double = 2.5

        fun load(input: InputStream): PinyinEngine = fromData(DictFormat.read(input))

        fun fromData(data: DictData): PinyinEngine =
            PinyinEngine(data, PinyinSegmenter(data.syllables.toSet()), INCOMPLETE_PENALTY)

        fun fromData(data: DictData, incompletePenalty: Double): PinyinEngine =
            PinyinEngine(data, PinyinSegmenter(data.syllables.toSet()), incompletePenalty)
    }
}
