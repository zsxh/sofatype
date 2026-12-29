package com.sofatype.ime.hotword

import com.sofatype.ime.PinyinEngineAssets
import com.sofatype.ime.PinyinEngineLoader
import com.sofatype.pinyin.DictData
import com.sofatype.pinyin.DictFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import kotlin.io.path.createTempDirectory

class MovieHistoryRankingProbeTest {

    private val tempDir = createTempDirectory().toFile()

    private val dailyPoolFile = File(tempDir, "pool.txt")

    private val historyPoolFile = File(tempDir, "history.txt")

    private fun openRealAsset(path: String): InputStream =
        MovieHistoryRankingProbeTest::class.java.classLoader?.getResourceAsStream(path)
            ?: throw FileNotFoundException(
                "词库产物缺失（classpath $path）。先运行：./gradlew :pinyin:buildDict :pinyin:buildHotDict",
            )

    private fun loadRealFull(): DictData = DictFormat.read(openRealAsset("dict/pinyin_dict.bin"))

    private fun addToHistory(vararg titles: String): MovieHistoryRefreshOutcome? =
        MovieHistoryRefresher(
            MoviePoolStore(historyPoolFile),
            { MovieTitleAnnotator(loadRealFull()) },
        ).refresh(titles.toList())

    private fun loaderWithRealPools(): PinyinEngineLoader =
        PinyinEngineLoader(
            assets = PinyinEngineAssets(
                openAsset = ::openRealAsset,
                fullAssetPath = "dict/pinyin_dict.bin",
                highFreqAssetPath = "dict/pinyin_dict_highfreq.bin",
                hotAssetPaths = listOf("dict/hotwords.bin"),
                hotRuntimeData = { MoviePoolStore(dailyPoolFile).readAsDictData() },
                historyRuntimeData = { MoviePoolStore(historyPoolFile).readAsDictData() },
            ),
        )

    private fun words(loader: PinyinEngineLoader, input: String): List<String> =
        loader.engineForQuery()?.query(input, limit = 24)?.map { it.word } ?: emptyList()

    @Test
    fun `历史池你好李焕英简拼命中`() {
        val outcome = addToHistory("你好，李焕英")
        assertEquals(1, outcome?.addedCount)
        assertEquals(listOf("你好李焕英"), MoviePoolStore(historyPoolFile).read().map { it.word })
        assertTrue(MoviePoolStore(dailyPoolFile).read().isEmpty())
        val loader = loaderWithRealPools()
        loader.preloadSequence()
        val candidates = words(loader, "nhlhy")
        assertTrue("nhlhy 候选应含「你好李焕英」（实际：$candidates）", candidates.contains("你好李焕英"))
    }

    @Test
    fun `历史池与日常池一并并入真实资产引擎`() {
        val dailyOutcome = MovieHotwordRefresher(
            MoviePoolStore(dailyPoolFile),
            { MovieTitleAnnotator(loadRealFull()) },
        ).refresh(listOf("消失的她"))
        assertEquals(1, dailyOutcome?.addedCount)
        assertEquals(1, addToHistory("你好，李焕英")?.addedCount)
        val loader = loaderWithRealPools()
        loader.preloadSequence()
        assertEquals("消失的她", words(loader, "xiaoshideta").firstOrNull())
        assertTrue(
            "nhlhy 候选应含「你好李焕英」（实际：${words(loader, "nhlhy")}）",
            words(loader, "nhlhy").contains("你好李焕英"),
        )
        assertEquals(listOf("你好李焕英"), MoviePoolStore(historyPoolFile).read().map { it.word })
        assertEquals(listOf("消失的她"), MoviePoolStore(dailyPoolFile).read().map { it.word })
    }
}
