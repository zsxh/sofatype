package com.sofatype.ime.hotword

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubanRoundFetcherTest {

    private val requested = mutableListOf<String>()

    private val delays = mutableListOf<Long>()

    private fun fetcher(
        pages: Map<String, List<DoubanPage>>,
        collectionIds: List<String> = DoubanSource.COLLECTION_IDS,
    ): DoubanRoundFetcher {
        val cursor = HashMap<String, Int>()
        return DoubanRoundFetcher(
            fetchBody = { url ->
                requested.add(url)
                url
            },
            parsePage = { url ->
                val id = url.substringAfter("subject_collection/").substringBefore("/")
                val list = pages.getValue(id)
                val index = cursor[id] ?: 0
                if (index >= list.size) error("页序列已耗尽：$url")
                cursor[id] = index + 1
                list[index]
            },
            applyDelayMs = { delays.add(it) },
            pageGapMs = { 11L },
            collectionGapMs = { 22L },
            collectionIds = collectionIds,
        )
    }

    private fun page(total: Long?, vararg titles: String): DoubanPage =
        DoubanPage(total, titles.toList())

    private fun filledPage(total: Long?, count: Int, prefix: String = "词"): DoubanPage =
        DoubanPage(total, List(count) { index -> "$prefix$index" })

    private fun starts(): List<String> =
        requested.map { it.substringAfter("start=").substringBefore('&') }

    @Test
    fun `total用尽后不再请求下一页`() {
        val round = fetcher(
            mapOf("a" to listOf(filledPage(100L, 50), filledPage(100L, 50))),
            collectionIds = listOf("a"),
        ).fetchAll()
        assertEquals(listOf("0", "50"), starts())
        assertEquals(100, round.collections.single().titles.size)
        assertTrue(round.collections.single().completed)
    }

    @Test
    fun `空页终止翻页`() {
        val round = fetcher(
            mapOf("a" to listOf(filledPage(null, 50), page(null))),
            collectionIds = listOf("a"),
        ).fetchAll()
        assertEquals(listOf("0", "50"), starts())
        assertEquals(50, round.collections.single().titles.size)
        assertTrue(round.collections.single().completed)
    }

    @Test
    fun `短页不终止翻页`() {
        val round = fetcher(
            mapOf(
                "a" to listOf(
                    filledPage(null, 48),
                    filledPage(null, 50, "次"),
                    page(null),
                ),
            ),
            collectionIds = listOf("a"),
        ).fetchAll()
        assertEquals(listOf("0", "50", "100"), starts())
        assertEquals(98, round.collections.single().titles.size)
        assertTrue(round.collections.single().completed)
    }

    @Test
    fun `页数上限终止翻页`() {
        val pages = List(12) { filledPage(null, 50) }
        val round = fetcher(mapOf("a" to pages), collectionIds = listOf("a")).fetchAll()
        assertEquals((0..9).map { it * 50 }.map { it.toString() }, starts())
        assertEquals(500, round.collections.single().titles.size)
        assertTrue(round.collections.single().completed)
    }

    @Test
    fun `单页失败整跳残缺页弃用且后续合集继续`() {
        val round = fetcher(
            mapOf(
                "a" to listOf(filledPage(null, 50)),
                "b" to listOf(page(null, "甲"), page(null)),
            ),
            collectionIds = listOf("a", "b"),
        ).fetchAll()
        assertEquals(listOf("0", "50", "0", "50"), starts())
        assertEquals(false, round.collections.first().completed)
        assertEquals(0, round.collections.first().titles.size)
        assertEquals(listOf("甲"), round.collections.last().titles)
        assertTrue(round.collections.last().completed)
    }

    @Test
    fun `首页即空单请求完成`() {
        val round = fetcher(mapOf("a" to listOf(page(null))), collectionIds = listOf("a")).fetchAll()
        assertEquals(listOf("0"), starts())
        assertEquals(0, round.collections.single().titles.size)
        assertTrue(round.collections.single().completed)
    }

    @Test
    fun `延迟序列翻页间与合集间`() {
        fetcher(
            mapOf(
                "a" to listOf(filledPage(100L, 50), filledPage(100L, 50)),
                "b" to listOf(filledPage(50L, 50)),
            ),
            collectionIds = listOf("a", "b"),
        ).fetchAll()
        assertEquals(listOf(11L, 22L), delays)
    }

    @Test
    fun `延迟与分页常量符合口径`() {
        assertEquals(1000L..3000L, DoubanSource.PAGE_GAP_MS)
        assertEquals(2000L..5000L, DoubanSource.COLLECTION_GAP_MS)
        assertEquals(50, DoubanSource.PAGE_SIZE)
        assertEquals(10, DoubanSource.PAGE_LIMIT)
        assertEquals(7, DoubanSource.COLLECTION_IDS.size)
    }

    @Test
    fun `七合集串行顺序保持全部完成`() {
        val pages = DoubanSource.COLLECTION_IDS.associateWith { listOf(filledPage(50L, 50)) }
        val round = fetcher(pages).fetchAll()
        assertEquals(DoubanSource.COLLECTION_IDS, round.collections.map { it.collectionId })
        assertTrue(round.collections.all { it.completed })
        assertEquals(350, round.collectedTitles.size)
    }

    @Test
    fun `本轮成功判定与标题汇总只含完成合集`() {
        val pages = mapOf(
            "a" to listOf(filledPage(50L, 50)),
            "b" to listOf(filledPage(null, 50, "乙词")),
        )
        val round = fetcher(pages, collectionIds = listOf("a", "b")).fetchAll()
        assertTrue(round.success)
        assertEquals(50, round.collectedTitles.size)
        assertEquals(0, round.collectedTitles.count { it.startsWith("乙词") })
        assertFalse(round.collections.last().completed)
        val allFailed = fetcher(mapOf("a" to emptyList()), collectionIds = listOf("a")).fetchAll()
        assertFalse(allFailed.success)
    }
}
