package com.sofatype.ime.hotword

import com.sofatype.pinyin.DictData
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory

class MovieHistoryCoordinatorTest {

    private val tempDir = createTempDirectory().toFile()

    private val stateStore = MovieHistoryStateStore(File(tempDir, "history-state.txt"))

    private val poolFile = File(tempDir, "history-pool.txt")

    private val fetches = mutableListOf<Set<String>>()

    private val rebuilds = mutableListOf<Int>()

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun annotator(): MovieTitleAnnotator {
        val words = listOf(
            Triple("电影", listOf("dian", "ying"), 100.0),
            Triple("甲", listOf("jia"), 100.0),
            Triple("乙", listOf("yi"), 100.0),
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

    private fun successOutcome(categoryId: String): DoubanHistoryCategoryOutcome {
        val titles = if (categoryId == DoubanSource.HISTORY_TV_ID) {
            listOf("电影乙")
        } else {
            listOf("电影甲")
        }
        return DoubanHistoryCategoryOutcome(categoryId, titles, true)
    }

    private fun failureOutcome(categoryId: String): DoubanHistoryCategoryOutcome =
        DoubanHistoryCategoryOutcome(categoryId, emptyList(), false)

    private fun coordinator(
        fetch: (Set<String>) -> List<DoubanHistoryCategoryOutcome>,
        annotatorProvider: () -> MovieTitleAnnotator? = { annotator() },
        submit: (Runnable) -> Unit = { it.run() },
    ): MovieHistoryCoordinator =
        MovieHistoryCoordinator(
            stateStore = stateStore,
            fetchPending = { completed ->
                fetches.add(completed)
                fetch(completed)
            },
            refresher = {
                MovieHistoryRefresher(MoviePoolStore(poolFile), annotatorProvider)
            },
            rebuild = { rebuilds.add(1) },
            submit = submit,
        )

    private fun allSuccess(completed: Set<String>): List<DoubanHistoryCategoryOutcome> =
        DoubanSource.HISTORY_CATEGORY_IDS.filterNot(completed::contains).map(::successOutcome)

    private fun poolWords(): List<String> = MoviePoolStore(poolFile).read().map { it.word }

    @Test
    fun `全部类别成功后逐类落完成状态并重建`() {
        val coord = coordinator(::allSuccess)
        coord.maybeFetch()
        assertEquals(listOf(emptySet<String>()), fetches)
        assertEquals(DoubanSource.HISTORY_CATEGORY_IDS.toSet(), stateStore.readCompleted())
        assertEquals(listOf("电影甲", "电影乙"), poolWords())
        assertEquals(1, rebuilds.size)
    }

    @Test
    fun `四类完成后再次触发与新实例均零请求`() {
        coordinator(::allSuccess).maybeFetch()
        assertEquals(4, stateStore.readCompleted().size)
        fetches.clear()
        rebuilds.clear()
        coordinator(::allSuccess).maybeFetch()
        assertTrue(fetches.isEmpty())
        assertTrue(rebuilds.isEmpty())
        assertTrue(stateStore.readCompleted().size == 4)
    }

    @Test
    fun `完成但0条仍标记完成且再次触发零请求`() {
        val first = coordinator(fetch = { completed ->
            DoubanSource.HISTORY_CATEGORY_IDS.filterNot(completed::contains).map { id ->
                if (id == "movie_top250") {
                    DoubanHistoryCategoryOutcome(id, emptyList(), true)
                } else {
                    successOutcome(id)
                }
            }
        })
        first.maybeFetch()
        assertEquals(DoubanSource.HISTORY_CATEGORY_IDS.toSet(), stateStore.readCompleted())
        assertEquals(listOf("电影甲", "电影乙"), poolWords())
        assertEquals(1, rebuilds.size)
        fetches.clear()
        rebuilds.clear()
        coordinator(::allSuccess).maybeFetch()
        assertTrue(fetches.isEmpty())
        assertTrue(rebuilds.isEmpty())
    }

    @Test
    fun `失败类不置完成且成功类不再请求`() {
        val first = coordinator(fetch = { completed ->
            DoubanSource.HISTORY_CATEGORY_IDS.filterNot(completed::contains).map { id ->
                if (id == "movie_classic" || id == DoubanSource.HISTORY_TV_ID) {
                    failureOutcome(id)
                } else {
                    successOutcome(id)
                }
            }
        })
        first.maybeFetch()
        assertEquals(setOf("movie_top250", "movie_high_score"), stateStore.readCompleted())
        assertEquals(listOf("电影甲"), poolWords())
        assertEquals(1, rebuilds.size)
        fetches.clear()
        rebuilds.clear()
        coordinator(::allSuccess).maybeFetch()
        assertEquals(listOf(setOf("movie_top250", "movie_high_score")), fetches)
        assertEquals(DoubanSource.HISTORY_CATEGORY_IDS.toSet(), stateStore.readCompleted())
        assertEquals(listOf("电影甲", "电影乙"), poolWords())
        assertEquals(1, rebuilds.size)
    }

    @Test
    fun `注音器缺失不置完成且后续重试`() {
        var currentAnnotator: MovieTitleAnnotator? = null
        val coord = coordinator(::allSuccess, annotatorProvider = { currentAnnotator })
        coord.maybeFetch()
        assertTrue(stateStore.readCompleted().isEmpty())
        assertFalse(poolFile.exists())
        assertTrue(rebuilds.isEmpty())
        assertEquals(1, fetches.size)
        fetches.clear()
        currentAnnotator = annotator()
        coord.maybeFetch()
        assertEquals(listOf(emptySet<String>()), fetches)
        assertEquals(4, stateStore.readCompleted().size)
        assertEquals(1, rebuilds.size)
    }

    @Test
    fun `拉取异常静默可再次发起`() {
        var failing = true
        val coord = coordinator(fetch = { completed ->
            if (failing) throw IOException("boom")
            allSuccess(completed)
        })
        coord.maybeFetch()
        assertTrue(stateStore.readCompleted().isEmpty())
        assertTrue(rebuilds.isEmpty())
        failing = false
        coord.maybeFetch()
        assertEquals(4, stateStore.readCompleted().size)
        assertEquals(1, rebuilds.size)
        assertEquals(2, fetches.size)
    }

    @Test
    fun `排队任务依据完成状态去重`() {
        val queue = mutableListOf<Runnable>()
        val coord = coordinator(::allSuccess, submit = { queue.add(it) })
        coord.maybeFetch()
        coord.maybeFetch()
        coord.maybeFetch()
        assertEquals(3, queue.size)
        assertTrue(fetches.isEmpty())
        queue.removeAt(0).run()
        assertEquals(1, fetches.size)
        assertEquals(4, stateStore.readCompleted().size)
        queue.removeAt(0).run()
        queue.removeAt(0).run()
        assertEquals(1, fetches.size)
    }
}
