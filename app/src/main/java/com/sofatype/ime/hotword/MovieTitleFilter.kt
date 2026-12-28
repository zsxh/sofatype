package com.sofatype.ime.hotword

object MovieTitleFilter {

    const val MIN_TITLE_CHARS: Int = 2

    const val MAX_TITLE_CHARS: Int = 20

    private val CJK_CHARS: CharRange = '\u4E00'..'\u9FFF'

    fun normalize(title: String): String? {
        val chinese = StringBuilder(title.length)
        for (c in title) {
            if (c in CJK_CHARS) chinese.append(c)
        }
        if (chinese.length < MIN_TITLE_CHARS || chinese.length > MAX_TITLE_CHARS) return null
        return chinese.toString()
    }
}
