package com.sofatype.ime.hotword

import com.sofatype.pinyin.DictData
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class MovieHotwordRefresherTest {

    private val tempDir = createTempDirectory().toFile()

    private val annotator = MovieTitleAnnotator(fixtureDict())

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun fixtureDict(): DictData {
        val words = listOf(
            d("哈利", "ha", "li"),
            d("波特", "bo", "te"),
            d("与", "yu"),
            d("魔法", "mo", "fa"),
            d("石", "shi"),
            d("电影", "dian", "ying"),
            d("甲", "jia"),
            d("一人", "yi", "ren"),
            d("二人", "er", "ren"),
            d("三人", "san", "ren"),
            d("四人", "si", "ren"),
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
        return DictData(syllableTable, wordList, entries)
    }

    private fun d(word: String, vararg syllables: String) = Triple(word, syllables.toList(), 100.0)

    private fun poolFile(): File = File(tempDir, "pool.txt")

    private fun refresher(
        maxPoolSize: Int = 5000,
        annotator: MovieTitleAnnotator? = this.annotator,
    ): MovieHotwordRefresher = MovieHotwordRefresher(MoviePoolStore(poolFile()), { annotator }, maxPoolSize)

    private fun poolWords(): List<String> = MoviePoolStore(poolFile()).read().map { it.word }

    @Test
    fun `空池并入新词注音落盘`() {
        val outcome = refresher().refresh(listOf("哈利·波特与魔法石", "电影甲"))
        assertEquals(MovieHotwordRefreshOutcome(2, 2, 0), outcome)
        assertEquals(listOf("哈利波特与魔法石", "电影甲"), poolWords())
        val pool = MoviePoolStore(poolFile()).read()
        assertEquals(listOf("ha", "li", "bo", "te", "yu", "mo", "fa", "shi"), pool[0].syllables)
        assertEquals(listOf("dian", "ying", "jia"), pool[1].syllables)
        assertEquals(MovieHotwordTier.WORD_FREQ, pool[0].freq, 0.0)
    }

    @Test
    fun `既有次序保持新词追加`() {
        MoviePoolStore(poolFile()).write(
            listOf(
                MoviePoolEntry("乙丙", listOf("yi", "san"), 4000.0),
                MoviePoolEntry("甲乙", listOf("jia", "yi"), 4000.0),
            ),
        )
        val outcome = refresher().refresh(listOf("二人", "甲乙", "乙丙"))
        assertEquals(1, outcome?.addedCount)
        assertEquals(listOf("乙丙", "甲乙", "二人"), poolWords())
    }

    @Test
    fun `跨轮重复标题只入一次`() {
        val outcome = refresher().refresh(listOf("电影甲", "电影甲", "·电影甲·"))
        assertEquals(1, outcome?.poolSize)
        assertEquals(listOf("电影甲"), poolWords())
    }

    @Test
    fun `池上限淘汰最旧`() {
        MoviePoolStore(poolFile()).write(
            listOf(
                MoviePoolEntry("一人", listOf("yi", "ren"), 4000.0),
                MoviePoolEntry("二人", listOf("er", "ren"), 4000.0),
                MoviePoolEntry("三人", listOf("san", "ren"), 4000.0),
            ),
        )
        val outcome = refresher(maxPoolSize = 3).refresh(listOf("四人"))
        assertEquals(1, outcome?.evictedCount)
        assertEquals(listOf("二人", "三人", "四人"), poolWords())
    }

    @Test
    fun `注音失败词不入池`() {
        val outcome = refresher().refresh(listOf("曦曦"))
        assertEquals(MovieHotwordRefreshOutcome(0, 0, 0), outcome)
        assertTrue(poolWords().isEmpty())
    }

    @Test
    fun `注音器缺失返回null不落盘`() {
        poolFile().writeText("电影 4000.0 0 dian ying\n")
        val outcome = refresher(annotator = null).refresh(listOf("电影甲"))
        assertNull(outcome)
        assertEquals("电影 4000.0 0 dian ying\n", poolFile().readText())
    }

    @Test
    fun `损坏池自愈重写`() {
        poolFile().writeText("corrupt\n")
        val outcome = refresher().refresh(listOf("电影甲"))
        assertEquals(1, outcome?.poolSize)
        assertEquals(listOf("电影甲"), poolWords())
    }

    @Test
    fun `档位频次全量重写`() {
        MoviePoolStore(poolFile()).write(listOf(MoviePoolEntry("旧词", listOf("jiu", "ci"), 999.0)))
        refresher().refresh(listOf("电影甲"))
        assertEquals(listOf(4000.0, 4000.0), MoviePoolStore(poolFile()).read().map { it.freq })
    }
}
