package com.sofatype.ime.hotword

import java.io.File

class MovieHistoryStateStore(private val file: File) {

    fun readCompleted(): Set<String> {
        if (!file.exists()) return emptySet()
        val completed = LinkedHashSet<String>()
        for (raw in file.readLines()) {
            val line = raw.trim()
            val separator = line.indexOf('=')
            if (separator <= 0) continue
            val categoryId = line.substring(0, separator)
            if (categoryId in DoubanSource.HISTORY_CATEGORY_IDS &&
                line.substring(separator + 1) == COMPLETED_VALUE
            ) {
                completed.add(categoryId)
            }
        }
        return completed
    }

    fun writeCompleted(completedIds: Set<String>) {
        val ordered = DoubanSource.HISTORY_CATEGORY_IDS.filter { it in completedIds }
        val content = if (ordered.isEmpty()) {
            ""
        } else {
            ordered.joinToString(separator = NEWLINE, postfix = NEWLINE) { "$it=$COMPLETED_VALUE" }
        }
        val temp = File(file.parentFile, file.name + TEMP_SUFFIX)
        temp.writeText(content)
        if (!temp.renameTo(file)) {
            file.writeText(content)
            temp.delete()
        }
    }

    fun markCompleted(categoryId: String) {
        val completed = LinkedHashSet(readCompleted())
        completed.add(categoryId)
        writeCompleted(completed)
    }

    private companion object {

        const val COMPLETED_VALUE = "1"

        const val TEMP_SUFFIX = ".tmp"

        const val NEWLINE = "\n"
    }
}
