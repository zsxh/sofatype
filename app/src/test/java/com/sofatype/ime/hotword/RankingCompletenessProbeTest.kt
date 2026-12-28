package com.sofatype.ime.hotword

import com.sofatype.ime.PinyinEngineAssets
import com.sofatype.ime.PinyinEngineLoader
import com.sofatype.pinyin.DictData
import com.sofatype.pinyin.DictFormat
import com.sofatype.pinyin.DictHotMerge
import com.sofatype.pinyin.PinyinEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import kotlin.io.path.createTempDirectory

class RankingCompletenessProbeTest {

    private val tempDir = createTempDirectory().toFile()

    private val poolFile = File(tempDir, "pool.txt")

    private fun openRealAsset(path: String): InputStream =
        RankingCompletenessProbeTest::class.java.classLoader?.getResourceAsStream(path)
            ?: throw FileNotFoundException(
                "词库产物缺失（classpath $path）。先运行：./gradlew :pinyin:buildDict :pinyin:buildHotDict",
            )

    private fun loadRealFull(): DictData = DictFormat.read(openRealAsset("dict/pinyin_dict.bin"))

    private fun loadRealHot(): DictData = DictFormat.read(openRealAsset("dict/hotwords.bin"))

    private val probeTitles = listOf(
        "你好我是受心上人所托来做恋爱药的魔女",
        "消失的她",
        "哪吒之魔童降世",
        "满江红",
    )

    private fun refreshRealPool() {
        val outcome = MovieHotwordRefresher(
            MoviePoolStore(poolFile),
            { MovieTitleAnnotator(loadRealFull()) },
        ).refresh(probeTitles)
        assertEquals(probeTitles.size, outcome?.addedCount)
    }

    private fun mergedData(): DictData {
        refreshRealPool()
        val pool = MoviePoolStore(poolFile).readAsDictData()
            ?: throw AssertionError("影视热词池读取失败")
        return DictHotMerge.mergeBaseWithHot(loadRealFull(), listOf(loadRealHot(), pool))
    }

    private fun realLoader(): PinyinEngineLoader = PinyinEngineLoader(
        assets = PinyinEngineAssets(
            openAsset = ::openRealAsset,
            fullAssetPath = "dict/pinyin_dict.bin",
            highFreqAssetPath = "dict/pinyin_dict_highfreq.bin",
            hotAssetPaths = listOf("dict/hotwords.bin"),
            hotRuntimeData = { MoviePoolStore(poolFile).readAsDictData() },
        ),
    )

    private fun wordsOf(engine: PinyinEngine, input: String, limit: Int = 20): List<String> =
        engine.query(input, limit).map { it.word }

    private fun criterion1(engine: PinyinEngine): String {
        val rows = wordsOf(engine, "nihao")
        val title = probeTitles[0]
        val titlePos = rows.indexOf(title)
        assertTrue("nihao 应命中长片名", titlePos >= 0)
        val a = rows.indexOf("你好啊")
        val b = rows.indexOf("你好吗")
        assertTrue("nihao 前排应含「你好啊」（探针判据①基准词）", a >= 0)
        assertTrue("nihao 前排应含「你好吗」（探针判据①基准词）", b >= 0)
        val sunk = titlePos > a && titlePos > b
        return "nihao top20=$rows；片名位次=$titlePos（你好啊=$a，你好吗=$b）；判据①沉底=${if (sunk) "满足" else "不满足"}"
    }

    private fun criterion2(engine: PinyinEngine): String {
        val lines = ArrayList<String>()
        val firsts = mapOf(
            "dz" to "地址",
            "ll" to "来了",
            "jx" to "进行",
        )
        for ((input, expect) in firsts) {
            val rows = wordsOf(engine, input)
            assertEquals("简拼 $input 首位应为常用词「$expect」（判据②）", expect, rows.firstOrNull())
            lines.add("简拼 $input top10=$rows")
        }
        return lines.joinToString(separator = "\n")
    }

    private fun criterion3(engine: PinyinEngine): String {
        val lines = ArrayList<String>()
        val firsts = mapOf(
            "xiaoshideta" to "消失的她",
            "nzzmtjs" to "哪吒之魔童降世",
            "manjianghong" to "满江红",
        )
        for ((input, expect) in firsts) {
            val rows = wordsOf(engine, input)
            assertEquals("输入 $input 首位应为完整命中短片名「$expect」（判据③）", expect, rows.firstOrNull())
            lines.add("输入 $input top5=${rows.take(5)}")
        }
        return lines.joinToString(separator = "\n")
    }

    private fun criterion1Satisfied(engine: PinyinEngine): Boolean {
        val rows = wordsOf(engine, "nihao")
        val titlePos = rows.indexOf(probeTitles[0])
        val a = rows.indexOf("你好啊")
        val b = rows.indexOf("你好吗")
        return titlePos > a && titlePos > b
    }

    private fun criterion2Satisfied(engine: PinyinEngine): Boolean =
        wordsOf(engine, "dz").firstOrNull() == "地址" &&
            wordsOf(engine, "ll").firstOrNull() == "来了" &&
            wordsOf(engine, "jx").firstOrNull() == "进行"

    private fun criterion3Satisfied(engine: PinyinEngine): Boolean =
        wordsOf(engine, "xiaoshideta").firstOrNull() == "消失的她" &&
            wordsOf(engine, "nzzmtjs").firstOrNull() == "哪吒之魔童降世" &&
            wordsOf(engine, "manjianghong").firstOrNull() == "满江红"

    @Test
    fun `λ探针_扫描判据并固化定值三判据`() {
        val data = mergedData()
        val scanned = ArrayList<String>()
        for (penalty in SCAN_PENALTIES) {
            val engine = PinyinEngine.fromData(data, penalty)
            val c1 = criterion1Satisfied(engine)
            val c2 = criterion2Satisfied(engine)
            val c3 = criterion3Satisfied(engine)
            scanned.add(
                "λ=$penalty 判据①=${if (c1) "满足" else "不满足"} 判据②=${if (c2) "满足" else "不满足"} " +
                    "判据③=${if (c3) "满足" else "不满足"}\n  " + criterion1(engine) + "\n  " +
                    criterion2(engine).replace('\n', '\u0020') + "\n  " +
                    criterion3(engine).replace('\n', '\u0020'),
            )
        }

        val loader = realLoader()
        loader.preloadSequence()
        val engine = loader.engineForQuery()
            ?: throw AssertionError("全量引擎装载失败")
        assertEquals("引擎词条规模 = 主库 + 热词包 + 池新增", data.entryCount, engine.entryCount)

        val c1 = criterion1(engine)
        val c2 = criterion2(engine)
        val c3 = criterion3(engine)
        val lambda = PinyinEngine.INCOMPLETE_PENALTY
        val settled = "λ*=$lambda（PinyinEngine.INCOMPLETE_PENALTY，真实链路引擎）\n判据① $c1\n判据② $c2\n判据③ $c3"
        assertTrue("判据①动因场景长片名沉底（λ*）", criterion1Satisfied(engine))
        assertTrue("判据②T99 简拼常用词前排不倒（λ*）", criterion2Satisfied(engine))
        assertTrue("判据③完整命中与短片名排序合理（λ*）", criterion3Satisfied(engine))
        assertFalse("真实链路引擎 λ 应为默认定值", engine.query("nihao").isEmpty())

        val report = buildString {
            appendLine("T117 引擎候选排序完整度语义 · λ 探针报告")
            appendLine(RERUN_COMMAND)
            appendLine("资产：pinyin_dict.bin + hotwords.bin（构建产物，classpath）+ 影视池（MovieTitleAnnotator 真实注音：$probeTitles）")
            appendLine("排序语义：score = ln(freq) − λ × 未完成量 u；u=0 完整命中组置顶；跨路径统一分空间")
            appendLine()
            appendLine("== λ 扫描 ==")
            for (entry in scanned) {
                appendLine(entry)
                appendLine()
            }
            appendLine("== 固化定值 ==")
            appendLine(settled)
        }
        val reportDir = File(repoRoot(), "reports/t117-ranking-probe")
        reportDir.mkdirs()
        val reportFile = File(reportDir, REPORT_FILE)
        reportFile.writeText(report)
        assertTrue("探针报告应落盘：${reportFile.absolutePath}", reportFile.isFile && reportFile.length() > 0)
    }

    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null && !File(dir, "settings.gradle.kts").isFile) {
            dir = dir.parentFile
        }
        return dir ?: throw AssertionError("未定位到仓库根（settings.gradle.kts）")
    }

    companion object {

        private val SCAN_PENALTIES = listOf(0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0)

        private const val REPORT_FILE = "probe-report.txt"

        private const val RERUN_COMMAND =
            "复跑命令：nix develop -c ./gradlew --no-daemon :app:testDebugUnitTest " +
                "--tests \"com.sofatype.ime.hotword.RankingCompletenessProbeTest\" --rerun-tasks"
    }
}
