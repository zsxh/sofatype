package com.sofatype.ime.hotword

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubanHistoryRoundFetcherTest {

    private val requested = mutableListOf<String>()

    private val delays = mutableListOf<Long>()

    private val collectionPages = HashMap<String, List<DoubanPage>>()

    private val collectionCursor = HashMap<String, Int>()

    private val tvPages = ArrayList<DoubanPage>()

    private var tvCursor = 0

    private fun fetcher(): DoubanHistoryRoundFetcher = DoubanHistoryRoundFetcher(
        fetchBody = { url ->
            requested.add(url)
            url
        },
        parseCollectionPage = { url ->
            val id = url.substringAfter("subject_collection/").substringBefore("/")
            val pages = collectionPages.getValue(id)
            val index = collectionCursor[id] ?: 0
            collectionCursor[id] = index + 1
            pages.getOrNull(index) ?: error("页序列已耗尽：$url")
        },
        parseSearchPage = { url ->
            val page = tvPages.getOrNull(tvCursor) ?: error("页序列已耗尽：$url")
            tvCursor++
            page
        },
        applyDelayMs = { delays.add(it) },
        requestGapMs = { 11L },
        categoryGapMs = { 22L },
    )

    private fun numberedPage(start: Int, count: Int): DoubanPage =
        DoubanPage(null, List(count) { index -> "词${start + index}" })

    private fun collectionPageJson(start: Int, count: Int): String {
        val items = (0 until count).joinToString(",") { index ->
            "{\"title\":\"词${start + index}\"}"
        }
        return "{\"total\":500,\"subject_collection_items\":[$items]}"
    }

    private fun seedAllCategories() {
        for (id in DoubanSource.HISTORY_COLLECTION_IDS) {
            collectionPages[id] = List(DoubanSource.historyPageLimit(id)) { pageIndex ->
                numberedPage(pageIndex * 50, 50)
            }
        }
        tvPages.addAll(
            List(DoubanSource.historyPageLimit(DoubanSource.HISTORY_TV_ID)) { pageIndex ->
                numberedPage(pageIndex * 100, 100)
            },
        )
    }

    private fun startsOf(urls: List<String>): List<String> =
        urls.map { it.substringAfter("start=").substringBefore('&') }

    @Test
    fun `常量与URL符合口径`() {
        assertEquals(500, DoubanSource.HISTORY_TITLE_CAP)
        assertEquals(250, DoubanSource.HISTORY_TOP250_TITLE_CAP)
        assertEquals(250, DoubanSource.historyTitleCap("movie_top250"))
        assertEquals(500, DoubanSource.historyTitleCap("movie_classic"))
        assertEquals(500, DoubanSource.historyTitleCap("movie_high_score"))
        assertEquals(500, DoubanSource.historyTitleCap(DoubanSource.HISTORY_TV_ID))
        assertEquals(
            listOf("movie_top250", "movie_classic", "movie_high_score"),
            DoubanSource.HISTORY_COLLECTION_IDS,
        )
        assertEquals(4, DoubanSource.HISTORY_CATEGORY_IDS.size)
        assertEquals(2000L..5000L, DoubanSource.HISTORY_REQUEST_GAP_MS)
        assertEquals(5000L..10000L, DoubanSource.HISTORY_CATEGORY_GAP_MS)
        assertEquals(5, DoubanSource.historyPageLimit("movie_top250"))
        assertEquals(10, DoubanSource.historyPageLimit("movie_classic"))
        assertEquals(10, DoubanSource.historyPageLimit("movie_high_score"))
        assertEquals(5, DoubanSource.historyPageLimit(DoubanSource.HISTORY_TV_ID))
        assertEquals(50, DoubanSource.historyPageSize("movie_high_score"))
        assertEquals(100, DoubanSource.historyPageSize(DoubanSource.HISTORY_TV_ID))
        assertEquals(
            "https://m.douban.com/rexxar/api/v2/subject_collection/movie_top250/items?start=100&count=50",
            DoubanSource.historyPageUrl("movie_top250", 100),
        )
        assertEquals(
            "https://movie.douban.com/j/new_search_subjects?sort=S&range=0,10" +
                "&tags=%E7%94%B5%E8%A7%86%E5%89%A7&start=200&limit=100",
            DoubanSource.historyPageUrl(DoubanSource.HISTORY_TV_ID, 200),
        )
    }

    @Test
    fun `四类分别取250或500条原始标题且请求数封顶`() {
        seedAllCategories()
        val outcomes = fetcher().fetchPending(emptySet())
        assertEquals(DoubanSource.HISTORY_CATEGORY_IDS, outcomes.map { it.categoryId })
        assertTrue(outcomes.all { it.completed })
        assertEquals(250, outcomes[0].titles.size)
        assertTrue(outcomes.drop(1).all { it.titles.size == 500 })
        assertEquals(1750, outcomes.sumOf { it.titles.size })
        assertEquals(30, requested.size)
        assertEquals(30, requested.distinct().size)
        assertEquals(
            listOf("0", "50", "100", "150", "200"),
            startsOf(requested.filter { it.contains("/subject_collection/movie_top250/") }),
        )
        assertEquals(
            (0..9).map { (it * 50).toString() },
            startsOf(requested.filter { it.contains("/subject_collection/movie_classic/") }),
        )
        assertEquals(
            (0..9).map { (it * 50).toString() },
            startsOf(requested.filter { it.contains("/subject_collection/movie_high_score/") }),
        )
        val tvRequests = requested.filter { it.contains("new_search_subjects") }
        assertEquals(listOf("0", "100", "200", "300", "400"), startsOf(tvRequests))
        assertTrue(tvRequests.all { it.contains("limit=100") })
        assertEquals((0..249).map { "词$it" }, outcomes[0].titles)
        assertEquals((0..499).map { "词$it" }, outcomes[1].titles)
        assertEquals((0..499).map { "词$it" }, outcomes[2].titles)
        assertEquals((0..499).map { "词$it" }, outcomes.last().titles)
    }

    @Test
    fun `请求间与类别间延迟序列`() {
        seedAllCategories()
        fetcher().fetchPending(emptySet())
        val expected = ArrayList<Long>()
        for ((index, id) in DoubanSource.HISTORY_CATEGORY_IDS.withIndex()) {
            if (index > 0) expected.add(22L)
            repeat(DoubanSource.historyPageLimit(id) - 1) { expected.add(11L) }
        }
        assertEquals(expected, delays)
    }

    @Test
    fun `单页失败该类别整类失败且其余类别继续`() {
        collectionPages["movie_top250"] = listOf(numberedPage(0, 50), numberedPage(50, 50))
        collectionPages["movie_classic"] = List(10) { index -> numberedPage(index * 50, 50) }
        collectionPages["movie_high_score"] = List(10) { index -> numberedPage(index * 50, 50) }
        tvPages.addAll(List(5) { index -> numberedPage(index * 100, 100) })
        val outcomes = fetcher().fetchPending(emptySet())
        assertEquals(DoubanSource.HISTORY_CATEGORY_IDS, outcomes.map { it.categoryId })
        assertFalse(outcomes.first().completed)
        assertTrue(outcomes.first().titles.isEmpty())
        assertTrue(outcomes.drop(1).all { it.completed })
        assertTrue(outcomes.drop(1).all { it.titles.size == 500 })
        assertEquals(3 + 10 + 10 + 5, requested.size)
    }

    @Test
    fun `有效空页按已取条数完成`() {
        collectionPages["movie_classic"] = listOf(
            numberedPage(0, 50),
            numberedPage(50, 50),
            DoubanPage(null, emptyList()),
        )
        val outcome = fetcher().fetchCategory("movie_classic")
        assertTrue(outcome.completed)
        assertEquals(100, outcome.titles.size)
        assertEquals(3, requested.size)
        assertEquals(listOf(11L, 11L), delays)
    }

    @Test
    fun `movie_classic六页后空页按300条完成`() {
        collectionPages["movie_classic"] = List(6) { index -> numberedPage(index * 50, 50) } +
            DoubanPage(null, emptyList())
        val outcome = fetcher().fetchCategory("movie_classic")
        assertTrue(outcome.completed)
        assertEquals(300, outcome.titles.size)
        assertEquals(7, requested.size)
        assertEquals(List(6) { 11L }, delays)
    }

    @Test
    fun `movie_top250两页后空页按实际条数完成`() {
        collectionPages["movie_top250"] = listOf(
            numberedPage(0, 50),
            numberedPage(50, 50),
            DoubanPage(null, emptyList()),
        )
        val outcome = fetcher().fetchCategory("movie_top250")
        assertTrue(outcome.completed)
        assertEquals(100, outcome.titles.size)
        assertEquals(3, requested.size)
    }

    @Test
    fun `电视剧200条后空页按实际条数完成`() {
        tvPages.addAll(
            listOf(
                numberedPage(0, 100),
                numberedPage(100, 100),
                DoubanPage(null, emptyList()),
            ),
        )
        val outcome = fetcher().fetchCategory(DoubanSource.HISTORY_TV_ID)
        assertTrue(outcome.completed)
        assertEquals(200, outcome.titles.size)
        assertEquals(3, requested.size)
        assertEquals(listOf(11L, 11L), delays)
    }

    @Test
    fun `首页即有效空页按0条完成且不请求后续页`() {
        collectionPages["movie_top250"] = listOf(DoubanPage(null, emptyList()))
        val outcome = fetcher().fetchCategory("movie_top250")
        assertTrue(outcome.completed)
        assertTrue(outcome.titles.isEmpty())
        assertEquals(1, requested.size)
        assertTrue(delays.isEmpty())
    }

    @Test
    fun `合集响应total到达后停止翻页`() {
        collectionPages["movie_classic"] = listOf(
            DoubanPage(100L, List(50) { index -> "词$index" }),
            DoubanPage(100L, List(50) { index -> "词${50 + index}" }),
        )
        val outcome = fetcher().fetchCategory("movie_classic")
        assertTrue(outcome.completed)
        assertEquals(100, outcome.titles.size)
        assertEquals(2, requested.size)
        assertEquals(listOf(11L), delays)
    }

    @Test
    fun `响应空响应体解析失败整类失败且不返回半截数据`() {
        val validPage = collectionPageJson(0, 50)
        val realParserFetcher = DoubanHistoryRoundFetcher(
            fetchBody = { url ->
                requested.add(url)
                if (requested.size == 1) validPage else ""
            },
            parseCollectionPage = DoubanPageParser::parse,
            parseSearchPage = DoubanSearchParser::parse,
            applyDelayMs = { delays.add(it) },
            requestGapMs = { 11L },
            categoryGapMs = { 22L },
        )
        val outcome = realParserFetcher.fetchCategory("movie_classic")
        assertFalse(outcome.completed)
        assertTrue(outcome.titles.isEmpty())
        assertEquals(2, requested.size)
        assertEquals(listOf(11L), delays)
    }

    @Test
    fun `网络异常整类失败且不返回半截数据`() {
        collectionPages["movie_classic"] = listOf(numberedPage(0, 50))
        val failingFetcher = DoubanHistoryRoundFetcher(
            fetchBody = { url ->
                requested.add(url)
                if (requested.size == 1) url else throw java.io.IOException("HTTP 429")
            },
            parseCollectionPage = { url ->
                val pages = collectionPages.getValue("movie_classic")
                pages[0]
            },
            parseSearchPage = DoubanSearchParser::parse,
            applyDelayMs = { delays.add(it) },
            requestGapMs = { 11L },
            categoryGapMs = { 22L },
        )
        val outcome = failingFetcher.fetchCategory("movie_classic")
        assertFalse(outcome.completed)
        assertTrue(outcome.titles.isEmpty())
        assertEquals(2, requested.size)
        assertEquals(listOf(11L), delays)
    }

    @Test
    fun `电视剧尾页不足仍按实际条数完成`() {
        tvPages.addAll(
            listOf(
                numberedPage(0, 100),
                numberedPage(100, 100),
                numberedPage(200, 100),
                numberedPage(300, 100),
                numberedPage(400, 40),
            ),
        )
        val outcome = fetcher().fetchCategory(DoubanSource.HISTORY_TV_ID)
        assertTrue(outcome.completed)
        assertEquals(440, outcome.titles.size)
        assertEquals(5, requested.size)
        assertEquals(listOf(11L, 11L, 11L, 11L), delays)
    }

    @Test
    fun `movie_classic十页合计497条不足上限仍按实际条数完成`() {
        val sizes = listOf(50, 50, 50, 50, 50, 50, 50, 49, 49, 49)
        collectionPages["movie_classic"] = sizes.mapIndexed { index, count ->
            numberedPage(index * 50, count)
        }
        val outcome = fetcher().fetchCategory("movie_classic")
        assertTrue(outcome.completed)
        assertEquals(497, outcome.titles.size)
        assertEquals(10, requested.size)
        assertEquals(
            (0..9).map { (it * 50).toString() },
            startsOf(requested),
        )
        assertEquals(List(9) { 11L }, delays)
    }

    @Test
    fun `movie_top250尾页不足仍按实际条数完成`() {
        val sizes = listOf(50, 50, 50, 50, 48)
        collectionPages["movie_top250"] = sizes.mapIndexed { index, count ->
            numberedPage(index * 50, count)
        }
        val outcome = fetcher().fetchCategory("movie_top250")
        assertTrue(outcome.completed)
        assertEquals(248, outcome.titles.size)
        assertEquals(5, requested.size)
    }

    @Test
    fun `已完成类别跳过请求且首个待采类别前无间隔`() {
        seedAllCategories()
        val completed = setOf("movie_top250", "movie_high_score")
        val outcomes = fetcher().fetchPending(completed)
        assertEquals(
            listOf("movie_classic", DoubanSource.HISTORY_TV_ID),
            outcomes.map { it.categoryId },
        )
        assertEquals(10 + 5, requested.size)
        assertEquals(
            List(9) { 11L } + 22L + List(4) { 11L },
            delays,
        )
    }
}
