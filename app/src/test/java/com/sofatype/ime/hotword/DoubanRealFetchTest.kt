package com.sofatype.ime.hotword

import org.junit.Assert.assertTrue
import org.junit.Test

class DoubanRealFetchTest {

    private val fetcher = DoubanPageFetcher()

    private fun assertValid(page: DoubanPage, label: String) {
        assertTrue("$label 标题为空", page.titles.isNotEmpty())
        assertTrue("$label 含空标题", page.titles.all { it.isNotBlank() })
        println("$label titles=${page.titles.size} total=${page.total}")
    }

    @Test
    fun `T115七个热榜合集首页真实拉取解析`() {
        for (collectionId in DoubanSource.COLLECTION_IDS) {
            val page = DoubanPageParser.parse(fetcher.fetch(DoubanSource.pageUrl(collectionId, 0)))
            assertValid(page, "collection:$collectionId")
        }
    }

    @Test
    fun `T122三个电影历年高分合集首页真实拉取解析`() {
        for (collectionId in DoubanSource.HISTORY_COLLECTION_IDS) {
            val page = DoubanPageParser.parse(fetcher.fetch(DoubanSource.historyPageUrl(collectionId, 0)))
            assertValid(page, "history:$collectionId")
        }
    }

    @Test
    fun `T122电视剧评分检索首页真实拉取解析`() {
        val page = DoubanSearchParser.parse(
            fetcher.fetch(DoubanSource.historyPageUrl(DoubanSource.HISTORY_TV_ID, 0)),
        )
        assertValid(page, "history:${DoubanSource.HISTORY_TV_ID}")
    }
}
