package com.sofatype.ime.hotword

import com.sofatype.ime.remote.MinimalJson
import com.sofatype.ime.remote.MinimalJson.Value

object DoubanSearchParser {

    private const val FIELD_DATA = "data"

    private const val FIELD_TITLE = "title"

    fun parse(body: String): DoubanPage {
        val fields = try {
            MinimalJson.parseTopLevelObjectTyped(body)
        } catch (e: MinimalJson.JsonParseException) {
            throw IllegalArgumentException("豆瓣电视剧评分响应解析失败", e)
        }
        val titles = (fields[FIELD_DATA] as? Value.Arr)?.items
            ?.mapNotNull { item ->
                ((item as? Value.Obj)?.fields?.get(FIELD_TITLE) as? Value.Str)?.value
            }
            ?: emptyList()
        return DoubanPage(null, titles)
    }
}
