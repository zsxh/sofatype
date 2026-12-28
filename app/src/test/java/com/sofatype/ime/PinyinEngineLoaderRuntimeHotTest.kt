package com.sofatype.ime

import com.sofatype.pinyin.DictData
import com.sofatype.pinyin.DictFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

class PinyinEngineLoaderRuntimeHotTest {

    private val syllables = listOf("da", "zi", "xian", "yan", "bao", "zun", "du", "jia", "na")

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
        dictData(
            listOf(
                Triple("打字", listOf("da", "zi"), 190.0),
                Triple("大字", listOf("da", "zi"), 20.0),
            ),
        ),
    )

    private fun assetHotBytes(): ByteArray =
        spd1Bytes(dictData(listOf(Triple("显眼包", listOf("xian", "yan", "bao"), 2500.0))))

    private fun runtimeHotDict(): DictData =
        dictData(listOf(Triple("尊嘟假嘟", listOf("zun", "du", "jia", "du"), 4000.0)))

    private fun mapOpenAsset(vararg entries: Pair<String, ByteArray>): (String) -> InputStream {
        val map = entries.toMap()
        return { path ->
            val bytes = map[path] ?: throw IOException("asset not found: $path")
            ByteArrayInputStream(bytes)
        }
    }

    private fun loader(
        hotRuntimeData: (() -> DictData?)? = null,
        logged: ((String) -> Unit)? = null,
    ): PinyinEngineLoader =
        PinyinEngineLoader(
            assets = PinyinEngineAssets(
                openAsset = mapOpenAsset(
                    "full.bin" to baseBytes(),
                    "highfreq.bin" to baseBytes(),
                    "dict/hotwords.bin" to assetHotBytes(),
                ),
                fullAssetPath = "full.bin",
                highFreqAssetPath = "highfreq.bin",
                hotAssetPaths = listOf("dict/hotwords.bin"),
                hotRuntimeData = hotRuntimeData,
            ),
            alwaysLog = logged ?: {},
        )

    private fun words(loader: PinyinEngineLoader, input: String): List<String> =
        loader.engineForQuery()?.query(input, limit = 20)?.map { it.word } ?: emptyList()

    @Test
    fun `运行时热词与内置热词同时并入`() {
        val testLoader = loader(hotRuntimeData = { runtimeHotDict() })
        testLoader.preloadSequence()
        assertEquals("显眼包", words(testLoader, "xianyanbao").firstOrNull())
        assertEquals("尊嘟假嘟", words(testLoader, "zundujiadu").firstOrNull())
        assertEquals("打字", words(testLoader, "dazi").firstOrNull())
    }

    @Test
    fun `运行时热词档位覆盖同词内置热词`() {
        val testLoader = loader(
            hotRuntimeData = { dictData(listOf(Triple("显眼包", listOf("xian", "yan", "bao"), 4000.0))) },
        )
        testLoader.preloadSequence()
        val candidate = testLoader.engineForQuery()?.query("xianyanbao")?.firstOrNull()
        assertEquals("显眼包", candidate?.word)
        assertEquals(4000.0, candidate?.freq ?: 0.0, 0.0)
    }

    @Test
    fun `运行时数据缺失仅内置热词`() {
        val testLoader = loader(hotRuntimeData = null)
        testLoader.preloadSequence()
        assertNull(words(testLoader, "zundujiadu").firstOrNull())
        assertEquals("显眼包", words(testLoader, "xianyanbao").firstOrNull())
    }

    @Test
    fun `运行时数据异常按hot范围记失败内置热词仍生效`() {
        val logged = mutableListOf<String>()
        val testLoader = loader(
            hotRuntimeData = { throw IOException("runtime hot broken") },
            logged = { logged.add(it) },
        )
        testLoader.preloadSequence()
        assertEquals("显眼包", words(testLoader, "xianyanbao").firstOrNull())
        assertEquals(1, logged.count { it.contains("scope=${PinyinEngineLoader.SCOPE_HOT}") })
    }

    @Test
    fun `fullDictSnapshot预加载后返回全量数据`() {
        val testLoader = loader()
        testLoader.preloadSequence()
        assertEquals(2, testLoader.fullDictSnapshot()?.entryCount)
        val fresh = PinyinEngineLoader(
            assets = PinyinEngineAssets(
                openAsset = { throw IOException("no asset") },
                fullAssetPath = "full.bin",
                highFreqAssetPath = "highfreq.bin",
            ),
        )
        fresh.preloadSequence()
        assertNull(fresh.fullDictSnapshot())
    }

    @Test
    fun `运行时数据变更后rebuild新词生效`() {
        var runtime: DictData? = runtimeHotDict()
        val testLoader = loader(hotRuntimeData = { runtime })
        testLoader.preloadSequence()
        assertNull(words(testLoader, "nana").firstOrNull())
        runtime = dictData(listOf(Triple("娜娜", listOf("na", "na"), 4000.0)))
        testLoader.rebuild()
        var attempts = 0
        while (words(testLoader, "nana").firstOrNull() != "娜娜" && attempts < 200) {
            attempts++
            Thread.sleep(5)
        }
        assertEquals("娜娜", words(testLoader, "nana").firstOrNull())
    }
}
