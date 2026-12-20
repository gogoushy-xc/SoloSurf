package com.xichen.yoru.archive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 漫画页序自然排序（docs/05 §1.3、docs/07 §1.1）：
 * 数字段数值序、等长前缀、大小写不敏感、扩展名不参与、第01话类命名。
 */
class NaturalOrderTest {

    private fun cmp(a: String, b: String): Int = NaturalOrder.compare(a, b)

    @Test
    fun `数字段按数值而非字典序`() {
        assertTrue(cmp("2.jpg", "12.jpg") < 0)
        assertTrue(cmp("12.jpg", "2.jpg") > 0)
        assertTrue(cmp("img2.png", "img10.png") < 0)
        assertTrue(cmp("9", "10") < 0)
        assertTrue(cmp("100", "99") > 0)
    }

    @Test
    fun `前导零不同但数值相等视为同序`() {
        assertEquals(0, cmp("001.jpg", "1.jpg"))
        assertEquals(0, cmp("0007.png", "7.png"))
    }

    @Test
    fun `等长前缀短者排前`() {
        assertTrue(cmp("img.jpg", "img2.jpg") < 0)
        assertTrue(cmp("abc", "abcd") < 0)
        assertEquals(0, cmp("abc", "abc"))
    }

    @Test
    fun `大小写不敏感`() {
        assertEquals(0, cmp("A.jpg", "a.jpg"))
        assertEquals(0, cmp("ABC.png", "abc.jpg"))
        assertTrue(cmp("Apple.jpg", "banana.jpg") < 0)
    }

    @Test
    fun `扩展名不参与比较`() {
        assertEquals(0, cmp("001.jpg", "001.png"))
        assertEquals(0, cmp("page.webp", "page.heic"))
        assertTrue(cmp("1.jpg", "2.png") < 0)
    }

    @Test
    fun `第01话类中文命名按话数数值序`() {
        assertEquals(0, cmp("第1话.jpg", "第01话.jpg"))
        assertTrue(cmp("第2话.jpg", "第10话.jpg") < 0)
        assertTrue(cmp("第01话.jpg", "第02话.jpg") < 0)
        assertTrue(cmp("第9话.jpg", "第10话.jpg") < 0)
    }

    @Test
    fun `空串与单侧边界`() {
        assertEquals(0, cmp("", ""))
        assertTrue(cmp("", "a") < 0)
        assertTrue(cmp("a", "") > 0)
    }

    @Test
    fun `隐藏文件点名在首位时不应当扩展名剥离`() {
        // ".hidden" 无有效扩展名，整体参与比较，不应被剥成空串。
        assertTrue(cmp(".hidden", "a.jpg") < 0)
    }

    @Test
    fun `列表整体排序符合阅读顺序`() {
        val sorted = listOf("10.jpg", "2.jpg", "1.jpg", "003.png").sortedWith(NaturalOrder)
        assertEquals(listOf("1.jpg", "2.jpg", "003.png", "10.jpg"), sorted)
    }

    @Test
    fun `naturalPageOrder 扩展与排序器一致`() {
        val input = listOf("第10话.jpg", "第2话.jpg", "第1话.jpg")
        assertEquals(listOf("第1话.jpg", "第2话.jpg", "第10话.jpg"), input.naturalPageOrder())
    }
}