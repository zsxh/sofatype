package com.sofatype.ime.hotword

import java.io.File

class MovieHotwordStateStore(private val file: File) {

    fun read(): MovieHotwordState {
        if (!file.exists()) return MovieHotwordState(UNSET_MS, UNSET_MS)
        var lastSuccessMs = UNSET_MS
        var lastAttemptMs = UNSET_MS
        for (raw in file.readLines()) {
            val line = raw.trim()
            val separator = if (line.isEmpty()) -1 else line.indexOf('=')
            val value = if (separator > 0) line.substring(separator + 1).toLongOrNull() else null
            if (value != null) {
                when (line.substring(0, separator)) {
                    KEY_LAST_SUCCESS -> lastSuccessMs = value
                    KEY_LAST_ATTEMPT -> lastAttemptMs = value
                }
            }
        }
        return MovieHotwordState(lastSuccessMs, lastAttemptMs)
    }

    fun write(state: MovieHotwordState) {
        val content = "${KEY_LAST_SUCCESS}=${state.lastSuccessMs}\n${KEY_LAST_ATTEMPT}=${state.lastAttemptMs}\n"
        val temp = File(file.parentFile, file.name + TEMP_SUFFIX)
        temp.writeText(content)
        if (!temp.renameTo(file)) {
            file.writeText(content)
            temp.delete()
        }
    }

    private companion object {

        const val KEY_LAST_SUCCESS = "lastSuccessMs"

        const val KEY_LAST_ATTEMPT = "lastAttemptMs"

        const val TEMP_SUFFIX = ".tmp"

        const val UNSET_MS = 0L
    }
}
