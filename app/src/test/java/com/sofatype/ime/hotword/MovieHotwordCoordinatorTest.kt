package com.sofatype.ime.hotword

import com.sofatype.pinyin.DictData
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory

class MovieHotwordCoordinatorTest {

    private val tempDir = createTempDirectory().toFile()

    private val clock = longArrayOf(100L * HOUR)

    private val fetches = mutableListOf<Int>()

    private val rebuilds = mutableListOf<Int>()

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun successResult(vararg titles: String): DoubanRoundResult =
        DoubanRoundResult(listOf(DoubanCollectionOutcome("tv_hot", titles.toList(), true)))

    private fun failedResult(): DoubanRoundResult =
        DoubanRoundResult(listOf(DoubanCollectionOutcome("tv_hot", emptyList(), false)))

    private fun annotator(): MovieTitleAnnotator {
        val words = listOf(
            Triple("电影", listOf("dian", "ying"), 100.0),
            Triple("甲", listOf("jia"), 100.0),
        )
        val syllableTable = words.flatMap { it.second }.distinct().sorted()
        val wordList = words.map { it.first }
        val entries = words.map { (word, syllables, freq) ->
            DictData.Entry(
                syllables.map { syllableTable.indexOf(it) }.toIntArray(),
                wordList.indexOf(word),
                freq,
            )
        }
        return MovieTitleAnnotator(DictData(syllableTable, wordList, entries))
    }

    private fun coordinator(
        fetchResult: DoubanRoundResult? = null,
        fetchThrows: Boolean = false,
        annotator: MovieTitleAnnotator? = annotator(),
        submit: (Runnable) -> Unit = { it.run() },
    ): MovieHotwordCoordinator =
        MovieHotwordCoordinator(
            stateStore = MovieHotwordStateStore(File(tempDir, "state.txt")),
            scheduler = MovieHotwordScheduler(12) { clock[0] },
            fetchRound = {
                fetches.add(1)
                if (fetchThrows) throw IOException("boom")
                fetchResult ?: error("未配置拉取结果")
            },
            refresher = { MovieHotwordRefresher(MoviePoolStore(File(tempDir, "pool.txt")), { annotator }) },
            rebuild = { rebuilds.add(1) },
            submit = submit,
            nowMs = { clock[0] },
        )

    private fun state(): MovieHotwordState = MovieHotwordStateStore(File(tempDir, "state.txt")).read()

    @Test
    fun `到期成功写成功时间戳并重建`() {
        coordinator(fetchResult = successResult("电影甲")).maybeFetch()
        assertEquals(1, fetches.size)
        assertEquals(1, rebuilds.size)
        assertEquals(MovieHotwordState(clock[0], clock[0]), state())
        assertEquals(listOf("电影甲"), MoviePoolStore(File(tempDir, "pool.txt")).read().map { it.word })
        clock[0] += HOUR
        coordinator(fetchResult = successResult("电影甲")).maybeFetch()
        assertEquals(1, fetches.size)
    }

    @Test
    fun `未到期不发起`() {
        MovieHotwordStateStore(File(tempDir, "state.txt")).write(MovieHotwordState(clock[0] - HOUR, 0L))
        coordinator(fetchResult = successResult()).maybeFetch()
        assertEquals(0, fetches.size)
        assertEquals(0, rebuilds.size)
    }

    @Test
    fun `全失败只记尝试不重建`() {
        coordinator(fetchResult = failedResult()).maybeFetch()
        assertEquals(1, fetches.size)
        assertEquals(0, rebuilds.size)
        assertEquals(MovieHotwordState(0L, clock[0]), state())
    }

    @Test
    fun `注音器缺失按失败处理`() {
        coordinator(fetchResult = successResult("电影甲"), annotator = null).maybeFetch()
        assertEquals(1, fetches.size)
        assertEquals(0, rebuilds.size)
        assertEquals(MovieHotwordState(0L, clock[0]), state())
    }

    @Test
    fun `排队任务依据新鲜时间戳去重`() {
        val queue = mutableListOf<Runnable>()
        val coord = coordinator(fetchResult = successResult("电影甲"), submit = { queue.add(it) })
        coord.maybeFetch()
        coord.maybeFetch()
        coord.maybeFetch()
        assertEquals(3, queue.size)
        assertEquals(0, fetches.size)
        queue.removeAt(0).run()
        assertEquals(1, fetches.size)
        queue.removeAt(0).run()
        queue.removeAt(0).run()
        assertEquals(1, fetches.size)
    }

    @Test
    fun `拉取异常静默可再次发起`() {
        coordinator(fetchThrows = true).maybeFetch()
        assertEquals(0, rebuilds.size)
        clock[0] += 12 * HOUR
        coordinator(fetchResult = successResult("电影甲")).maybeFetch()
        assertEquals(2, fetches.size)
        assertEquals(1, rebuilds.size)
    }

    private companion object {

        const val HOUR = 3_600_000L
    }
}
