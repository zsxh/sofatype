package com.sofatype.ime.hotword

import com.sofatype.ime.remote.MinimalJson
import com.sofatype.ime.remote.MinimalJson.Value

data class DoubanPage(
    val total: Long?,
    val titles: List<String>,
)

object DoubanPageParser {

    private const val FIELD_TOTAL = "total"

    private const val FIELD_ITEMS = "subject_collection_items"

    private const val FIELD_TITLE = "title"

    fun parse(body: String): DoubanPage {
        val fields = try {
            MinimalJson.parseTopLevelObjectTyped(body)
        } catch (e: MinimalJson.JsonParseException) {
            throw IllegalArgumentException("豆瓣合集响应解析失败", e)
        }
        val total = (fields[FIELD_TOTAL] as? Value.Raw)?.literal?.toLongOrNull()
        val titles = (fields[FIELD_ITEMS] as? Value.Arr)?.items
            ?.mapNotNull { item ->
                ((item as? Value.Obj)?.fields?.get(FIELD_TITLE) as? Value.Str)?.value
            }
            ?: emptyList()
        return DoubanPage(total, titles)
    }
}
