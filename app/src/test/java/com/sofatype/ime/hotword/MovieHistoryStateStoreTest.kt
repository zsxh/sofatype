package com.sofatype.ime.hotword

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class MovieHistoryStateStoreTest {

    private val tempDir = createTempDirectory().toFile()

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun store(): MovieHistoryStateStore =
        MovieHistoryStateStore(File(tempDir, "history-state.txt"))

    @Test
    fun `无文件读出空完成集`() {
        assertTrue(store().readCompleted().isEmpty())
    }

    @Test
    fun `每类独立标记并跨实例读回`() {
        val first = store()
        first.markCompleted("movie_top250")
        first.markCompleted(DoubanSource.HISTORY_TV_ID)
        assertEquals(setOf("movie_top250", DoubanSource.HISTORY_TV_ID), store().readCompleted())
        assertFalse("movie_classic" in store().readCompleted())
        first.markCompleted("movie_classic")
        assertEquals(
            setOf("movie_top250", "movie_classic", DoubanSource.HISTORY_TV_ID),
            store().readCompleted(),
        )
    }

    @Test
    fun `write_read往返保持规范顺序`() {
        val file = File(tempDir, "history-state.txt")
        val store = MovieHistoryStateStore(file)
        store.writeCompleted(setOf(DoubanSource.HISTORY_TV_ID, "movie_classic"))
        assertEquals(setOf("movie_classic", DoubanSource.HISTORY_TV_ID), store.readCompleted())
        assertEquals(
            "movie_classic=1\n${DoubanSource.HISTORY_TV_ID}=1\n",
            file.readText(),
        )
        store.writeCompleted(emptySet())
        assertTrue(store.readCompleted().isEmpty())
        assertFalse(File(tempDir, "history-state.txt.tmp").exists())
    }

    @Test
    fun `未知键坏值与非1标记忽略`() {
        val file = File(tempDir, "history-state.txt")
        file.writeText(
            "movie_top250=1\nunknown=1\nmovie_classic=0\nmovie_high_score=yes\n${DoubanSource.HISTORY_TV_ID}=1\n",
        )
        assertEquals(
            setOf("movie_top250", DoubanSource.HISTORY_TV_ID),
            MovieHistoryStateStore(file).readCompleted(),
        )
    }
}
