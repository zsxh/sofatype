package com.sofatype.ime.hotword

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovieTitleFilterTest {

    @Test
    fun `剥离分隔符保留中文段`() {
        assertEquals("哈利波特与魔法石", MovieTitleFilter.normalize("哈利·波特与魔法石"))
        assertEquals("星球大战", MovieTitleFilter.normalize("星球大战 Star Wars:8"))
    }

    @Test
    fun `纯拉丁与纯数字标题丢弃`() {
        assertNull(MovieTitleFilter.normalize("Inception"))
        assertNull(MovieTitleFilter.normalize("2012"))
    }

    @Test
    fun `不足两汉字丢弃`() {
        assertNull(MovieTitleFilter.normalize("狼"))
        assertNull(MovieTitleFilter.normalize("·"))
        assertNull(MovieTitleFilter.normalize(""))
    }

    @Test
    fun `恰好二十字保留二十一字丢弃`() {
        val kept = "剧".repeat(20)
        assertEquals(kept, MovieTitleFilter.normalize(kept))
        assertNull(MovieTitleFilter.normalize("剧".repeat(21)))
    }

    @Test
    fun `混合形态仅统计汉字数`() {
        assertEquals("你的名字", MovieTitleFilter.normalize("你的名字 your name. 2016"))
        assertNull(MovieTitleFilter.normalize("A剧B"))
    }
}
