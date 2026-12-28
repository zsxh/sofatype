package com.sofatype.ime.hotword

import com.sofatype.ime.remote.MinimalJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubanPageParserTest {

    @Test
    fun `解析真实形状响应`() {
        val body = """{"total":233,"subject_collection_items":[
            {"title":"狂飙","type":"tv","uri":"douban://douban.com/tv/35465232","rating":{"value":8.5},"ec":null},
            {"title":"哪吒之魔童降世","type":"movie","uri":"douban://douban.com/movie/26752088"},
            {"title":"流浪地球2","type":"movie"}
        ]}"""
        val page = DoubanPageParser.parse(body)
        assertEquals(233L, page.total)
        assertEquals(listOf("狂飙", "哪吒之魔童降世", "流浪地球2"), page.titles)
    }

    @Test
    fun `total缺失为null`() {
        val page = DoubanPageParser.parse("""{"subject_collection_items":[{"title":"好东西"}]}""")
        assertNull(page.total)
        assertEquals(listOf("好东西"), page.titles)
    }

    @Test
    fun `total非整数形态为null`() {
        assertNull(DoubanPageParser.parse("""{"total":"233","subject_collection_items":[]}""").total)
        assertNull(DoubanPageParser.parse("""{"total":null,"subject_collection_items":[]}""").total)
    }

    @Test
    fun `缺title或非对象条目跳过`() {
        val page = DoubanPageParser.parse(
            """{"total":1,"subject_collection_items":["纯字符串",{"id":9},{"title":"好东西"}]}""",
        )
        assertEquals(listOf("好东西"), page.titles)
    }

    @Test
    fun `空数组空标题`() {
        val page = DoubanPageParser.parse("""{"total":0,"subject_collection_items":[]}""")
        assertEquals(0L, page.total)
        assertTrue(page.titles.isEmpty())
    }

    @Test
    fun `空响应对象`() {
        val page = DoubanPageParser.parse("{}")
        assertNull(page.total)
        assertTrue(page.titles.isEmpty())
    }

    @Test
    fun `非法JSON抛IllegalArgumentException带cause`() {
        for (body in listOf("", "not json")) {
            try {
                DoubanPageParser.parse(body)
                throw AssertionError("应解析失败：$body")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.cause is MinimalJson.JsonParseException)
            }
        }
    }
}
