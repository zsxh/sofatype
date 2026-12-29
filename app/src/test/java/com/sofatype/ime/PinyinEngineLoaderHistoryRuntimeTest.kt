package com.sofatype.ime

import com.sofatype.pinyin.DictData
import com.sofatype.pinyin.DictFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

class PinyinEngineLoaderHistoryRuntimeTest {

    private val syllables = listOf("da", "zi", "dian", "ying", "shi", "nao")

    private fun dictData(words: List<Triple<String, List<String>, Double>>): DictData {
        val wordList = words.map { it.first }
        val entries = words.map { (word, syllableTexts, freq) ->
            DictData.Entry(syllableTexts.map { syllables.indexOf(it) }.toIntArray(), wordList.indexOf(word), freq)
        }
        return DictData(syllables, wordList, entries)
    }

    private fun spd1Bytes(data: DictData): ByteArray =
        ByteArrayOutputStream().also { DictFormat.write(data, it) }.toByteArray()

    private fun baseBytes(): ByteArray = spd1Bytes(
        dictData(listOf(Triple("打字", listOf("da", "zi"), 190.0))),
    )

    private fun mapOpenAsset(vararg entries: Pair<String, ByteArray>): (String) -> InputStream {
        val map = entries.toMap()
        return { path ->
            val bytes = map[path] ?: throw IOException("asset not found: $path")
            ByteArrayInputStream(bytes)
        }
    }

    private fun loader(
        hotRuntimeData: (() -> DictData?)? = null,
        historyRuntimeData: (() -> DictData?)? = null,
        logged: ((String) -> Unit)? = null,
    ): PinyinEngineLoader =
        PinyinEngineLoader(
            assets = PinyinEngineAssets(
                openAsset = mapOpenAsset(
                    "full.bin" to baseBytes(),
                    "highfreq.bin" to baseBytes(),
                ),
                fullAssetPath = "full.bin",
                highFreqAssetPath = "highfreq.bin",
                hotRuntimeData = hotRuntimeData,
                historyRuntimeData = historyRuntimeData,
            ),
            alwaysLog = logged ?: {},
        )

    private fun words(loader: PinyinEngineLoader, input: String): List<String> =
        loader.engineForQuery()?.query(input, limit = 20)?.map { it.word } ?: emptyList()

    @Test
    fun `日常与历史运行时池同时并入引擎`() {
        val testLoader = loader(
            hotRuntimeData = {
                dictData(listOf(Triple("电影", listOf("dian", "ying"), 4000.0)))
            },
            historyRuntimeData = {
                dictData(listOf(Triple("电视", listOf("dian", "shi"), 4000.0)))
            },
        )
        testLoader.preloadSequence()
        assertEquals("电影", words(testLoader, "dianying").firstOrNull())
        assertEquals("电视", words(testLoader, "dianshi").firstOrNull())
        assertEquals("打字", words(testLoader, "dazi").firstOrNull())
        assertEquals(3, testLoader.engineForQuery()?.entryCount)
    }

    @Test
    fun `同形同音跨池在并入引擎时去重`() {
        val movie = { dictData(listOf(Triple("电影", listOf("dian", "ying"), 4000.0))) }
        val testLoader = loader(hotRuntimeData = movie, historyRuntimeData = movie)
        testLoader.preloadSequence()
        val engine = testLoader.engineForQuery()
        assertEquals(2, engine?.entryCount)
        assertEquals(1, engine?.query("dianying", limit = 20)?.count { it.word == "电影" })
    }

    @Test
    fun `历史运行时数据异常按hot范围记失败其余来源仍生效`() {
        val logged = mutableListOf<String>()
        val testLoader = loader(
            hotRuntimeData = {
                dictData(listOf(Triple("电影", listOf("dian", "ying"), 4000.0)))
            },
            historyRuntimeData = { throw IOException("history hot broken") },
            logged = { logged.add(it) },
        )
        testLoader.preloadSequence()
        assertEquals("电影", words(testLoader, "dianying").firstOrNull())
        assertEquals("打字", words(testLoader, "dazi").firstOrNull())
        assertEquals(1, logged.count { it.contains("scope=${PinyinEngineLoader.SCOPE_HOT}") })
    }

    @Test
    fun `仅历史运行时池存在时也能并入`() {
        val testLoader = loader(
            historyRuntimeData = {
                dictData(listOf(Triple("电视", listOf("dian", "shi"), 4000.0)))
            },
        )
        testLoader.preloadSequence()
        assertEquals("电视", words(testLoader, "dianshi").firstOrNull())
        assertTrue(words(testLoader, "dianying").isEmpty())
    }
}
