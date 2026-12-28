package com.sofatype.ime.hotword

import com.sofatype.pinyin.DictData
import com.sofatype.pinyin.tools.DictBuilder
import java.io.File

data class MoviePoolEntry(val word: String, val syllables: List<String>, val freq: Double)

class MoviePoolStore(private val file: File) {

    fun read(): List<MoviePoolEntry> {
        if (!file.exists()) return emptyList()
        val entries = ArrayList<MoviePoolEntry>()
        for (raw in file.readLines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            entries.add(parseLine(line))
        }
        return entries
    }

    fun readAsDictData(): DictData? {
        if (!file.exists()) return null
        return toDictData(read())
    }

    fun write(entries: List<MoviePoolEntry>) {
        val temp = File(file.parentFile, file.name + TEMP_SUFFIX)
        temp.writeText(serialize(entries))
        if (!temp.renameTo(file)) {
            file.writeText(serialize(entries))
            temp.delete()
        }
    }

    fun toDictData(entries: List<MoviePoolEntry>): DictData {
        val (data, stats) = DictBuilder.build(entries.asSequence().map { line(it) })
        require(stats.skippedLineCount == 0 && stats.entryCount == entries.size) {
            "影视热词池行转换出现跳过：skipped=${stats.skippedLineCount} entries=${entries.size}"
        }
        return data
    }

    private fun serialize(entries: List<MoviePoolEntry>): String {
        if (entries.isEmpty()) return ""
        return entries.joinToString(separator = NEWLINE, postfix = NEWLINE) { line(it) }
    }

    private fun line(entry: MoviePoolEntry): String =
        "${entry.word} ${entry.freq} 0 ${entry.syllables.joinToString(separator = " ")}"

    private fun parseLine(line: String): MoviePoolEntry {
        val columns = line.split(' ').filter { it.isNotEmpty() }
        require(columns.size >= 4) { "影视热词池行列数不足：$line" }
        val word = columns[0]
        val freq = columns[1].toDoubleOrNull()
            ?: throw IllegalArgumentException("影视热词池行频次非法：$line")
        require(columns[2] == PLACEHOLDER_COLUMN) { "影视热词池行占位列非法：$line" }
        val syllables = columns.drop(3)
        require(syllables.size == word.length) { "影视热词池行音节数与字数不符：$line" }
        require(syllables.all { it.isNotEmpty() && it.all { c -> c in 'a'..'z' } }) {
            "影视热词池行音节非法：$line"
        }
        return MoviePoolEntry(word, syllables, freq)
    }

    private companion object {

        const val TEMP_SUFFIX = ".tmp"

        const val PLACEHOLDER_COLUMN = "0"

        const val NEWLINE = "\n"
    }
}
