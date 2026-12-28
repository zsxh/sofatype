package com.sofatype.ime.hotword

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class MoviePoolStoreTest {

    private val tempDir = createTempDirectory().toFile()

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun store(name: String = "pool.txt"): MoviePoolStore = MoviePoolStore(File(tempDir, name))

    private fun entry(word: String, vararg syllables: String): MoviePoolEntry =
        MoviePoolEntry(word, syllables.toList(), MovieHotwordTier.WORD_FREQ)

    @Test
    fun `write_read往返`() {
        store().write(listOf(entry("电影", "dian", "ying"), entry("哪吒", "ne", "zha")))
        assertEquals(
            listOf(
                MoviePoolEntry("电影", listOf("dian", "ying"), 4000.0),
                MoviePoolEntry("哪吒", listOf("ne", "zha"), 4000.0),
            ),
            store().read(),
        )
    }

    @Test
    fun `文件不存在读为空`() {
        assertTrue(store().read().isEmpty())
    }

    @Test
    fun `损坏行抛IllegalArgumentException`() {
        val file = File(tempDir, "pool.txt")
        file.writeText("broken-line\n电影 4000.0 0 dian ying\n")
        try {
            store().read()
            throw AssertionError("损坏行应抛出")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun `音节数与字数不符行抛IllegalArgumentException`() {
        val file = File(tempDir, "pool.txt")
        file.writeText("电影 4000.0 0 dian\n")
        try {
            store().read()
            throw AssertionError("音节数不符应抛出")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun `toDictData经DictBuilder可转DictData`() {
        val entries = listOf(entry("电影", "dian", "ying"), entry("哪吒", "ne", "zha"))
        val data = store().toDictData(entries)
        assertEquals(2, data.entryCount)
        assertEquals(listOf("电影", "哪吒"), data.words)
        assertEquals(listOf("dian", "ne", "ying", "zha"), data.syllables)
        assertEquals(4000.0, data.entries[0].freq, 0.0)
    }

    @Test
    fun `readAsDictData文件不存在返回null`() {
        assertEquals(null, store().readAsDictData())
    }

    @Test
    fun `readAsDictData已写池转出DictData`() {
        val entries = listOf(entry("电影", "dian", "ying"), entry("哪吒", "ne", "zha"))
        store().write(entries)
        val data = store().readAsDictData()
        assertEquals(2, data?.entryCount)
        assertEquals(listOf("电影", "哪吒"), data?.words)
    }

    @Test
    fun `空列表写读为空且无临时文件残留`() {
        store().write(emptyList())
        assertTrue(store().read().isEmpty())
        assertFalse(File(tempDir, "pool.txt.tmp").exists())
    }

    @Test
    fun `行格式为词频次零拼音列`() {
        val file = File(tempDir, "pool.txt")
        store().write(listOf(entry("电影", "dian", "ying")))
        assertEquals("电影 4000.0 0 dian ying\n", file.readText())
    }
}
