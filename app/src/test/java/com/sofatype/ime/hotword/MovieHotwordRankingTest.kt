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

class MovieHotwordRankingTest {

    private val tempDir = createTempDirectory().toFile()

    private val poolFile = File(tempDir, "pool.txt")

    private fun openRealAsset(path: String): InputStream =
        MovieHotwordRankingTest::class.java.classLoader?.getResourceAsStream(path)
            ?: throw FileNotFoundException(
                "词库产物缺失（classpath $path）。先运行：./gradlew :pinyin:buildDict :pinyin:buildHotDict",
            )

    private fun loadRealFull(): DictData = DictFormat.read(openRealAsset("dict/pinyin_dict.bin"))

    private fun loadRealHot(): DictData = DictFormat.read(openRealAsset("dict/hotwords.bin"))

    private fun loaderWithRealPool(): PinyinEngineLoader =
        PinyinEngineLoader(
            assets = PinyinEngineAssets(
                openAsset = ::openRealAsset,
                fullAssetPath = "dict/pinyin_dict.bin",
                highFreqAssetPath = "dict/pinyin_dict_highfreq.bin",
                hotAssetPaths = listOf("dict/hotwords.bin"),
                hotRuntimeData = { MoviePoolStore(poolFile).readAsDictData() },
            ),
        )

    private fun refreshRealPool(vararg titles: String) {
        val outcome = MovieHotwordRefresher(
            MoviePoolStore(poolFile),
            { MovieTitleAnnotator(loadRealFull()) },
        ).refresh(titles.toList())
        assertEquals(titles.size, outcome?.addedCount)
    }

    private fun words(loader: PinyinEngineLoader, input: String): List<String> =
        loader.engineForQuery()?.query(input, limit = 20)?.map { it.word } ?: emptyList()

    @Test
    fun `真实资产混合查询_主库高频词前排不被影视词挤掉`() {
        refreshRealPool("哪吒之魔童降世", "消失的她", "满江红")
        val loader = loaderWithRealPool()
        loader.preloadSequence()
        val merged = words(loader, "xiaoshi")
        assertEquals("小时", merged.firstOrNull())
        assertTrue("消失应在影视词之前", merged.indexOf("消失") < merged.indexOf("消失的她"))
        assertTrue("小时应在影视词之前", merged.indexOf("小时") < merged.indexOf("消失的她"))
    }

    @Test
    fun `真实资产混合查询_未完成量小者居前_影视长词沉后`() {
        refreshRealPool("哪吒之魔童降世", "消失的她", "满江红")
        val loader = loaderWithRealPool()
        loader.preloadSequence()
        val ne = words(loader, "ne")
        assertTrue(
            "ne 前排应为完整命中组（呢/儿系词 u=0，T117 统一排序）",
            ne.take(5).all { it in setOf("呢", "女儿", "哪儿", "那儿", "鸟儿") },
        )
        assertTrue(
            "影视长词「哪吒之魔童降世」(u=6) 沉底不在 ne top20（T117 未完成量惩罚；可搜出性由长片名整拼与简拼用例承担）",
            ne.none { it == "哪吒之魔童降世" },
        )
    }

    @Test
    fun `真实资产混合查询_主库高频简拼首位不被影视词顶替`() {
        refreshRealPool("哪吒之魔童降世", "消失的她", "满江红")
        val loader = loaderWithRealPool()
        loader.preloadSequence()
        val ne = words(loader, "ne")
        assertEquals("呢", ne.firstOrNull())
        assertTrue("影视长词不应进入 ne 前排（T117 未完成量惩罚沉底）", ne.take(5).none { it == "哪吒之魔童降世" })
    }

    @Test
    fun `真实资产_合并后词条增量等于池新增词数`() {
        refreshRealPool("哪吒之魔童降世", "消失的她", "满江红")
        val loader = loaderWithRealPool()
        loader.preloadSequence()
        val expected = loadRealFull().entryCount + loadRealHot().entryCount + 3
        assertEquals(expected, loader.engineForQuery()?.entryCount)
    }

    @Test
    fun `真实资产_长片名整拼与简拼均可搜出`() {
        refreshRealPool("哪吒之魔童降世", "消失的她", "满江红")
        val loader = loaderWithRealPool()
        loader.preloadSequence()
        assertEquals("消失的她", words(loader, "xiaoshideta").firstOrNull())
        assertEquals("哪吒之魔童降世", words(loader, "nzzmtjs").firstOrNull())
    }
}
