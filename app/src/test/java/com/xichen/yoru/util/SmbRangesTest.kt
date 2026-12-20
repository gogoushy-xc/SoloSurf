package com.xichen.yoru.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmbRangesTest {

    @Test
    fun `预取只从落点向后，不回头读`() {
        val r = SmbRanges.forwardRange(
            positionMs = 50_000, durationMs = 100_000,
            sizeBytes = 1_000L, aheadBytes = 100L
        )!!
        assertEquals(500L, r.start)
        assertEquals(600L, r.end)
        assertTrue(r.start >= 500L)
    }

    @Test
    fun `靠近文件末尾时截断到末尾`() {
        val r = SmbRanges.forwardRange(99_000, 100_000, 1_000L, 100L)!!
        assertEquals(990L, r.start)
        assertEquals(1_000L, r.end)
    }

    @Test
    fun `起始位置从零开始`() {
        val r = SmbRanges.forwardRange(0, 100_000, 1_000L, 100L)!!
        assertEquals(0L, r.start)
        assertEquals(100L, r.end)
    }

    @Test
    fun `参数无效或没有可读空间时返回空`() {
        assertNull(SmbRanges.forwardRange(0, 0, 1_000L, 100L))
        assertNull(SmbRanges.forwardRange(-1, 100L, 1_000L, 100L))
        assertNull(SmbRanges.forwardRange(0, 100L, 0L, 100L))
        assertNull(SmbRanges.forwardRange(0, 100L, 1_000L, 0L))
        assertNull(SmbRanges.forwardRange(200, 100L, 1_000L, 100L))
    }
}
