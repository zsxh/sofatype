package com.sofatype.ime.hotword

import com.sofatype.pinyin.DictData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovieTitleAnnotatorTest {

    private fun dict(words: List<Triple<String, List<String>, Double>>): DictData {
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

    @Test
    fun `词级注音按最长匹配分词`() {
        val annotator = MovieTitleAnnotator(dict(listOf(d("时间", "shi", "jian"), d("电影", "dian", "ying"))))
        assertEquals(listOf("shi", "jian"), annotator.annotate("时间"))
        assertEquals(listOf("dian", "ying", "shi", "jian"), annotator.annotate("电影时间"))
    }

    @Test
    fun `多字词条优先于单字回落`() {
        val annotator = MovieTitleAnnotator(dict(listOf(d("上", "shang"), d("上海", "shang", "hai"))))
        assertEquals(listOf("shang", "hai"), annotator.annotate("上海"))
    }

    @Test
    fun `单字回落取主库最高频读音`() {
        val annotator = MovieTitleAnnotator(
            dict(
                listOf(
                    Triple("行", listOf("xing"), 500.0),
                    Triple("行", listOf("hang"), 300.0),
                    d("花", "hua"),
                ),
            ),
        )
        assertEquals(listOf("xing"), annotator.annotate("行"))
        assertEquals(listOf("hua", "xing"), annotator.annotate("花行"))
    }

    @Test
    fun `覆盖表兜底主库缺字`() {
        val annotator = MovieTitleAnnotator(dict(listOf(d("哪", "na"))))
        assertEquals(listOf("ne", "zha"), annotator.annotate("哪吒"))
    }

    @Test
    fun `覆盖表优先于词级读法`() {
        val annotator = MovieTitleAnnotator(dict(listOf(d("重庆", "zhong", "qing"))))
        assertEquals(listOf("chong", "qing"), annotator.annotate("重庆"))
    }

    @Test
    fun `无读音词条返回null`() {
        val annotator = MovieTitleAnnotator(dict(listOf(d("时间", "shi", "jian"))))
        assertNull(annotator.annotate("曦"))
        assertNull(annotator.annotate(""))
        assertNull(annotator.annotate("时间曦"))
    }

    @Test
    fun `覆盖表条目非法构造即失败`() {
        try {
            MovieTitleAnnotator(dict(emptyList()), overrides = mapOf("长" to listOf("chang", "an")))
            throw AssertionError("应构造失败")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun `空主库所有词返回null`() {
        val annotator = MovieTitleAnnotator(dict(emptyList()))
        assertNull(annotator.annotate("上海"))
    }
}
