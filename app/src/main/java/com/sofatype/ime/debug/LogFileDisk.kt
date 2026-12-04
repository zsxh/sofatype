package com.sofatype.ime.debug

import java.io.File
import java.io.FileOutputStream

internal object LogFileDisk {

    fun writeLines(logFile: File, lines: List<String>) {
        FileOutputStream(logFile, true).use { out ->
            val sb = StringBuilder()
            for (line in lines) {
                sb.append(line).append('\n')
            }
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }
}
