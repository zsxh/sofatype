package com.sofatype.pinyin

import org.junit.Assert.assertEquals
import org.junit.Test

class RankingCompletenessTest {

    private fun entry(
        syllables: List<String>,
        words: List<String>,
        vararg seq: String,
        w: String,
        f: Double,
    ): DictData.Entry =
        DictData.Entry(seq.map { syllables.indexOf(it) }.toIntArray(), words.indexOf(w), f)

    private fun engineOf(
        syllables: List<String>,
        words: List<String>,
        entries: List<DictData.Entry>,
        penalty: Double = PinyinEngine.INCOMPLETE_PENALTY,
    ): PinyinEngine = PinyinEngine.fromData(DictData(syllables, words, entries), penalty)

    private fun wordsOf(engine: PinyinEngine, input: String, limit: Int = 20): List<String> =
        engine.query(input, limit).map { it.word }

    private val syllables = listOf("ni", "hao", "ma", "da", "zhong", "guo", "zhe", "gui", "zi", "ang", "an", "men")

    private val words = listOf("你好", "你好吗", "你好吗哒", "甲", "乙", "你昂", "你安们")

    @Test
    fun `完整命中组置顶_低频完整词胜高频未完成词_全拼路`() {
        val e = engineOf(
            syllables,
            words,
            listOf(
                entry(syllables, words, "ni", "hao", w = "你好", f = 100.0),
                entry(syllables, words, "ni", "hao", "ma", "da", w = "你好吗哒", f = 100000.0),
            ),
        )
        assertEquals(listOf("你好", "你好吗哒"), wordsOf(e, "nihao"))
    }

    @Test
    fun `完整命中组置顶_低频完整词胜高频未完成词_简拼路`() {
        val e = engineOf(
            syllables,
            words,
            listOf(
                entry(syllables, words, "ni", "hao", w = "你好", f = 100.0),
                entry(syllables, words, "ni", "hao", "ma", "da", w = "你好吗哒", f = 100000.0),
            ),
        )
        assertEquals(listOf("你好", "你好吗哒"), wordsOf(e, "nh"))
    }

    @Test
    fun `完整命中组置顶_低频完整词胜高频未完成词_混合路`() {
        val e = engineOf(
            syllables,
            words,
            listOf(
                entry(syllables, words, "zhong", "guo", w = "甲", f = 60.0),
                entry(syllables, words, "zhe", "guo", "zi", w = "乙", f = 9999.0),
            ),
        )
        assertEquals(listOf("甲", "乙"), wordsOf(e, "zguo"))
    }

    @Test
    fun `完整命中组内按频次降序`() {
        val e = engineOf(
            syllables,
            words,
            listOf(
                entry(syllables, words, "ni", "hao", w = "你好", f = 100.0),
                entry(syllables, words, "ni", "hao", "ma", w = "你好吗", f = 3000.0),
                entry(syllables, words, "ni", "hao", "ma", "da", w = "你好吗哒", f = 800.0),
            ),
        )
        assertEquals(listOf("你好", "你好吗", "你好吗哒"), wordsOf(e, "nihao"))
    }

    @Test
    fun `未完成组内按统一分排序_跨路径同池`() {
        val e = engineOf(
            syllables,
            words,
            listOf(
                entry(syllables, words, "ni", "hao", w = "你好", f = 100.0),
                entry(syllables, words, "ni", "hao", "ma", w = "你好吗", f = 3000.0),
                entry(syllables, words, "ni", "hao", "ma", "da", w = "你好吗哒", f = 800.0),
            ),
        )
        assertEquals(
            "niha 下三词均未完成（u 依次增大），组内按统一 score 排序而非入池序或段序",
            listOf("你好吗", "你好", "你好吗哒"),
            wordsOf(e, "niha"),
        )
    }

    @Test
    fun `零惩罚退化为未完成组内纯频次序`() {
        val e = engineOf(
            syllables,
            words,
            listOf(
                entry(syllables, words, "ni", "hao", w = "你好", f = 100.0),
                entry(syllables, words, "ni", "hao", "ma", w = "你好吗", f = 3000.0),
                entry(syllables, words, "ni", "hao", "ma", "da", w = "你好吗哒", f = 800.0),
            ),
            penalty = 0.0,
        )
        assertEquals("λ=0 未完成组内按频次降序", listOf("你好吗", "你好吗哒", "你好"), wordsOf(e, "niha"))
    }

    @Test
    fun `惩罚主导时未完成量小者胜过高频长尾`() {
        val e0 = engineOf(
            syllables,
            words,
            listOf(
                entry(syllables, words, "ni", "hao", "ma", w = "你好吗", f = 5000.0),
                entry(syllables, words, "ni", "hao", "ma", "da", w = "你好吗哒", f = 50000.0),
            ),
            penalty = 0.0,
        )
        assertEquals("λ=0 高频长尾在前", listOf("你好吗哒", "你好吗"), wordsOf(e0, "niha"))
        val e5 = engineOf(
            syllables,
            words,
            listOf(
                entry(syllables, words, "ni", "hao", "ma", w = "你好吗", f = 5000.0),
                entry(syllables, words, "ni", "hao", "ma", "da", w = "你好吗哒", f = 50000.0),
            ),
            penalty = 5.0,
        )
        assertEquals("λ=5 u 小者在前", listOf("你好吗", "你好吗哒"), wordsOf(e5, "niha"))
    }

    @Test
    fun `全拼部分覆盖按字母比例连续折算`() {
        val entries = listOf(
            entry(syllables, words, "ni", "hao", w = "你好", f = 60.0),
            entry(syllables, words, "ni", "hao", "ma", w = "你好吗", f = 200.0),
        )
        assertEquals(
            "λ=1.1 时 你好吗(u=4/3) 压过 你好(u=1/3)：部分覆盖按字母比例折算而非整音节计",
            listOf("你好吗", "你好"),
            wordsOf(engineOf(syllables, words, entries, penalty = 1.1), "niha"),
        )
        assertEquals(
            "λ=3 时 u 小者反超：惩罚项生效",
            listOf("你好", "你好吗"),
            wordsOf(engineOf(syllables, words, entries, penalty = 3.0), "niha"),
        )
    }

    @Test
    fun `混合路取DP最优解析的最小未完成量`() {
        val e = engineOf(
            syllables,
            words,
            listOf(
                entry(syllables, words, "ni", "ang", w = "你昂", f = 100.0),
                entry(syllables, words, "ni", "an", "men", w = "你安们", f = 500.0),
            ),
        )
        assertEquals(
            "nia 下 你昂 经混合路解析（ni+a 声母）u=0 置顶，胜过高频未完成的 你安们",
            listOf("你昂", "你安们"),
            wordsOf(e, "nia"),
        )
    }

    @Test
    fun `未完成组平局按入池序`() {
        val e = engineOf(
            syllables,
            listOf("乙词", "甲词"),
            listOf(
                DictData.Entry(intArrayOf(0, 1, 2), 0, 500.0),
                DictData.Entry(intArrayOf(0, 1, 2), 1, 500.0),
            ),
        )
        assertEquals("同频同 u 按词条下标", listOf("乙词", "甲词"), wordsOf(e, "niha"))
    }

    @Test
    fun `完整命中组置顶不随惩罚值波动`() {
        val entries = listOf(
            entry(syllables, words, "ni", "hao", w = "你好", f = 10.0),
            entry(syllables, words, "ni", "hao", "ma", w = "你好吗", f = 90000.0),
        )
        for (penalty in listOf(0.0, 0.5, 2.5, 10.0, 100.0)) {
            val e = engineOf(syllables, words, entries, penalty = penalty)
            assertEquals("λ=$penalty 下完整命中词仍置顶", listOf("你好", "你好吗"), wordsOf(e, "nihao"))
        }
    }

    @Test
    fun `混合路简拼全拼混合形态完整命中`() {
        val syllables2 = syllables + "zan"
        val e = engineOf(
            syllables2,
            words,
            listOf(entry(syllables2, words, "zhe", "zan", "gui", w = "乙", f = 5000.0)),
        )
        assertEquals("简拼位+简拼位+全拼位覆盖全部音节应完整命中", listOf("乙"), wordsOf(e, "zzgui"))
    }
}
