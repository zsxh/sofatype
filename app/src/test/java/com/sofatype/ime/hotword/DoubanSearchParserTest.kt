package com.sofatype.ime.hotword

import com.sofatype.ime.remote.MinimalJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubanSearchParserTest {

    @Test
    fun `解析评分检索真实形状响应`() {
        val body = """{"data":[
            {"id":"2210001","title":"大明王朝1566","rate":"9.8"},
            {"id":"3286528","title":"老友记 第二季","rate":"9.7"}
        ]}"""
        val page = DoubanSearchParser.parse(body)
        assertNull(page.total)
        assertEquals(listOf("大明王朝1566", "老友记 第二季"), page.titles)
    }

    @Test
    fun `缺title或非对象条目跳过`() {
        val page = DoubanSearchParser.parse(
            """{"data":["纯字符串",{"id":9},{"title":5},{"title":"好东西"}]}""",
        )
        assertEquals(listOf("好东西"), page.titles)
    }

    @Test
    fun `空数据与缺data返回空标题`() {
        assertTrue(DoubanSearchParser.parse("""{"data":[]}""").titles.isEmpty())
        assertTrue(DoubanSearchParser.parse("{}").titles.isEmpty())
        assertTrue(DoubanSearchParser.parse("""{"data":{}}""").titles.isEmpty())
    }

    @Test
    fun `非法JSON抛IllegalArgumentException带cause`() {
        for (body in listOf("", "not json")) {
            try {
                DoubanSearchParser.parse(body)
                throw AssertionError("应解析失败：$body")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.cause is MinimalJson.JsonParseException)
            }
        }
    }
}
