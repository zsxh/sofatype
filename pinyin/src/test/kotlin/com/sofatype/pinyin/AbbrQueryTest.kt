package com.sofatype.pinyin

import org.junit.Assert.assertEquals
import org.junit.Test

class AbbrQueryTest {

    private fun engine(): PinyinEngine {
        val syllables = listOf("bai", "bei", "chong", "guo", "ha", "hai", "s", "shan", "shang", "zhong")
        val words = listOf("上海", "呗", "山", "傻哈", "嘶", "重", "中国")
        val id = { w: String -> words.indexOf(w) }
        val syl = { s: String -> syllables.indexOf(s) }
        fun e(vararg seq: String, w: String, f: Double) =
            DictData.Entry(seq.map(syl).toIntArray(), id(w), f)

        val entries = listOf(
            e("shang", "hai", w = "上海", f = 100.0),
            e("bei", w = "呗", f = 309.42),
            e("bai", w = "呗", f = 8019.99),
            e("shan", w = "山", f = 50.0),
            e("s", w = "嘶", f = 10.0),
            e("s", "ha", w = "傻哈", f = 20.0),
            e("chong", w = "重", f = 100.0),
            e("zhong", w = "重", f = 50.0),
            e("zhong", "guo", w = "中国", f = 60.0),
        )
        return PinyinEngine.fromData(DictData(syllables, words, entries))
    }

    private fun wordsOf(engine: PinyinEngine, input: String, limit: Int = 20) =
        engine.query(input, limit).map { it.word }

    @Test
    fun `简拼串前缀命中词组`() {
        assertEquals(listOf("中国"), wordsOf(engine(), "zg"))
        assertEquals("简拼超出词条首字母串长度应无命中", emptyList<String>(), wordsOf(engine(), "zgr"))
    }

    @Test
    fun `两字母声母形态命中纯声母首音节词`() {
        assertEquals(
            "重(zhong) 经 zh 翘舌形态完整命中置顶；中国缩写 zg 不匹配 zh、混合解析未完成量大一档沉后",
            listOf("重", "中国"),
            wordsOf(engine(), "zh"),
        )

        assertEquals(emptyList<Candidate>(), engine().query("zr"))
    }

    @Test
    fun `sh_三路完整命中归一组内按频次`() {
        assertEquals("上海/傻哈 简拼完整命中，山 经 sh 翘舌形态完整命中，三者同组按频次", listOf("上海", "山", "傻哈"), wordsOf(engine(), "sh"))
    }

    @Test
    fun `单字母简拼路_完整命中单字置顶_未完成词殿后`() {
        val engine = engine()
        assertEquals(listOf("山", "嘶", "上海", "傻哈"), wordsOf(engine, "s"))
        assertEquals(50.0, engine.query("s").first().freq, 0.0)
        assertEquals(20.0, engine.query("s").last().freq, 0.0)
    }

    @Test
    fun `单字母多读音只按匹配读音计频`() {
        val engine = engine()
        assertEquals(listOf("重", "中国"), wordsOf(engine, "z"))
        assertEquals(60.0, engine.query("z").last().freq, 0.0)
        assertEquals(listOf("重"), wordsOf(engine, "c"))
        assertEquals(100.0, engine.query("c").single().freq, 0.0)
    }

    @Test
    fun `同词多读音简拼去重取最高频次`() {
        val result = engine().query("b")
        assertEquals(listOf("呗"), result.map { it.word })
        assertEquals(8019.99, result.single().freq, 1e-9)
    }

    @Test
    fun `拼音无以iu v开头音节_恒无候选`() {
        val engine = engine()
        for (input in listOf("i", "u", "v")) {
            assertEquals("输入 \"$input\" 应无候选", emptyList<Candidate>(), engine.query(input))
        }
    }

    @Test
    fun `全拼查询行为不变`() {
        assertEquals(listOf("上海"), wordsOf(engine(), "shanghai"))

        assertEquals(listOf("山", "上海"), wordsOf(engine(), "shan"))

        assertEquals("全拼路首位不变，混合路增量殿后", listOf("傻哈", "上海", "山"), wordsOf(engine(), "sha"))
        assertEquals("组合态整词命中不回归", listOf("上海"), wordsOf(engine(), "shanghai", limit = 5))
    }

    @Test
    fun `limit 截断简拼候选`() {
        assertEquals(listOf("山", "嘶"), wordsOf(engine(), "s", limit = 2))
        assertEquals(0, engine().query("s", limit = 0).size)
    }

    @Test
    fun `非法输入返回空列表`() {
        val engine = engine()
        for (bad in listOf("", "S", "SH", "s h", "sh2")) {
            assertEquals("输入 \"$bad\" 应无候选", emptyList<Candidate>(), engine.query(bad))
        }
    }
}
