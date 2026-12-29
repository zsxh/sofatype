package com.sofatype.ime.hotword

import com.sofatype.pinyin.DictData
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class MovieHistoryRefresherTest {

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
            d("乙", "yi"),
            d("丙", "bing"),
            d("丁", "ding"),
            d("电视", "dian", "shi"),
            d("剧", "ju"),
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

    private fun d(word: String, vararg syllables: String) =
        Triple(word, syllables.toList(), 100.0)

    private fun historyFile(name: String = "history.txt"): File = File(tempDir, name)

    private fun refresher(
        file: File = historyFile(),
        annotator: MovieTitleAnnotator? = this.annotator,
    ): MovieHistoryRefresher =
        MovieHistoryRefresher(MoviePoolStore(file), { annotator })

    private fun poolWords(file: File = historyFile()): List<String> =
        MoviePoolStore(file).read().map { it.word }

    @Test
    fun `标题清洗注音与频次沿用影视规则`() {
        val outcome = refresher().refresh(listOf("哈利·波特与魔法石", "电影甲"))
        assertEquals(MovieHistoryRefreshOutcome(2, 2), outcome)
        assertEquals(listOf("哈利波特与魔法石", "电影甲"), poolWords())
        val pool = MoviePoolStore(historyFile()).read()
        assertEquals(listOf("ha", "li", "bo", "te", "yu", "mo", "fa", "shi"), pool[0].syllables)
        assertEquals(listOf("dian", "ying", "jia"), pool[1].syllables)
        assertEquals(MovieHotwordTier.WORD_FREQ, pool[0].freq, 0.0)
        assertEquals(MovieHotwordTier.WORD_FREQ, pool[1].freq, 0.0)
    }

    @Test
    fun `跨轮同词去重保持既有次序`() {
        refresher().refresh(listOf("电影甲", "电影乙", "电影甲"))
        val second = refresher().refresh(listOf("电影乙", "电影甲", "电影丙"))
        assertEquals(MovieHistoryRefreshOutcome(3, 1), second)
        assertEquals(listOf("电影甲", "电影乙", "电影丙"), poolWords())
    }

    @Test
    fun `不合格与无法注音标题不入池`() {
        val longTitle = "一二三四五六七八九十一二三四五六七八九十一"
        val outcome = refresher().refresh(listOf("甲", "abc", "曦曦", longTitle, "电影甲"))
        assertEquals(MovieHistoryRefreshOutcome(1, 1), outcome)
        assertEquals(listOf("电影甲"), poolWords())
    }

    @Test
    fun `注音器缺失返回null且不改写池文件`() {
        val file = historyFile()
        file.writeText("电影 4000.0 0 dian ying\n")
        val outcome = refresher(file, annotator = null).refresh(listOf("电影甲"))
        assertNull(outcome)
        assertEquals("电影 4000.0 0 dian ying\n", file.readText())
    }

    @Test
    fun `空标题列表正常落盘并返回结果`() {
        val outcome = refresher().refresh(emptyList())
        assertEquals(MovieHistoryRefreshOutcome(0, 0), outcome)
        assertTrue(historyFile().exists())
        assertTrue(poolWords().isEmpty())
    }

    @Test
    fun `损坏历史池自愈重写`() {
        val file = historyFile()
        file.writeText("corrupt\n")
        val outcome = refresher(file).refresh(listOf("电影甲"))
        assertEquals(MovieHistoryRefreshOutcome(1, 1), outcome)
        assertEquals(listOf("电影甲"), poolWords(file))
    }

    @Test
    fun `历史池不做5000上限淘汰`() {
        val file = historyFile()
        val existing = List(5000) { index ->
            MoviePoolEntry(
                "" + (0x4E00 + index / 100).toChar() + (0x4E00 + index % 100).toChar(),
                listOf("a", "a"),
                MovieHotwordTier.WORD_FREQ,
            )
        }
        MoviePoolStore(file).write(existing)
        val outcome = refresher(file).refresh(listOf("电影甲"))
        assertEquals(MovieHistoryRefreshOutcome(5001, 1), outcome)
        assertEquals(5001, poolWords(file).size)
        assertEquals(existing.first().word, poolWords(file).first())
        assertEquals("电影甲", poolWords(file).last())
    }

    @Test
    fun `历史池与日常池相互独立`() {
        val dailyFile = File(tempDir, "daily.txt")
        val dailyContent = "电影 4000.0 0 dian ying\n"
        dailyFile.writeText(dailyContent)
        refresher().refresh(listOf("电影甲", "电影乙"))
        assertEquals(dailyContent, dailyFile.readText())
        assertEquals(listOf("电影甲", "电影乙"), poolWords())
        assertFalse(poolWords().contains("电影"))
    }

    @Test
    fun `既有历史词频次统一重写为4000档`() {
        val file = historyFile()
        MoviePoolStore(file).write(listOf(MoviePoolEntry("电影", listOf("dian", "ying"), 999.0)))
        refresher(file).refresh(listOf("电影甲"))
        assertEquals(
            listOf(4000.0, 4000.0),
            MoviePoolStore(file).read().map { it.freq },
        )
    }
}
