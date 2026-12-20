package com.xichen.yoru.ui.manga

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderRulesTest {

    @Test
    fun `图片流尊重第一页的下标零`() {
        assertEquals(0, ReaderRules.initialPage(startIndex = 0, isArchive = false, savedPage = 7))
    }

    @Test
    fun `图片流尊重传入的页码`() {
        assertEquals(3, ReaderRules.initialPage(startIndex = 3, isArchive = false, savedPage = 7))
    }

    @Test
    fun `压缩包未指定页码时回落到记忆`() {
        assertEquals(7, ReaderRules.initialPage(startIndex = 0, isArchive = true, savedPage = 7))
    }

    @Test
    fun `压缩包传入页码时尊重传入值`() {
        assertEquals(4, ReaderRules.initialPage(startIndex = 4, isArchive = true, savedPage = 7))
    }
}
