package com.xichen.yoru.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun `时长不足一小时只到分秒`() {
        assertEquals("00:00", Format.duration(0L))
        assertEquals("00:52", Format.duration(52_000L))
        assertEquals("59:59", Format.duration(3_599_000L))
    }

    @Test
    fun `超过一小时补上小时位`() {
        assertEquals("1:00:00", Format.duration(3_600_000L))
        assertEquals("2:05:09", Format.duration(7_509_000L))
    }

    @Test
    fun `负数时长按零处理`() {
        assertEquals("00:00", Format.duration(-5_000L))
    }

    @Test
    fun `目录等零大小显示为空`() {
        assertEquals("", Format.size(0L))
        assertEquals("", Format.size(-1L))
    }

    @Test
    fun `缓存占用零也要有数字`() {
        assertEquals("0 B", Format.sizeOrZero(0L))
        assertEquals("512 B", Format.sizeOrZero(512L))
        assertEquals("1.0 KB", Format.sizeOrZero(1024L))
        assertEquals("1.0 MB", Format.sizeOrZero(1024L * 1024L))
        assertEquals("1.5 GB", Format.sizeOrZero((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun `字幕延迟按秒读`() {
        assertEquals("0 秒", Format.subtitleOffset(0))
        assertEquals("+0.5 秒", Format.subtitleOffset(500))
        assertEquals("-0.5 秒", Format.subtitleOffset(-500))
        assertEquals("+2 秒", Format.subtitleOffset(2_000))
        assertEquals("-30 秒", Format.subtitleOffset(-30_000))
    }
}
