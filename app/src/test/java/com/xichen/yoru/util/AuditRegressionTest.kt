package com.xichen.yoru.util

import com.xichen.yoru.archive.EpubReader
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditRegressionTest {

    @Test
    fun `NaturalSort 混合半角全角数字与字母满足传递性不触发 TimSort 崩溃`() {
        val items = mutableListOf<String>()
        repeat(20) { i ->
            items += "${i + 1}.jpg"
            items += "a$i.jpg"
            items += "１$i.jpg"
            items += "10_$i.jpg"
        }
        val sorted = items.sortedWith(NaturalSort)
        assertEquals(items.size, sorted.size)
        // 验证传递性：("10", "a", "１") 不再成环
        val c1 = NaturalSort.compare("10", "a")
        val c2 = NaturalSort.compare("a", "１")
        val c3 = NaturalSort.compare("10", "１")
        assertTrue(c1 < 0)
        assertTrue(c2 < 0)
        assertTrue(c3 < 0)
    }

    @Test
    fun `SmbAddress 支持大小写前缀、合法端口校验与 IPv6`() {
        assertEquals("192.168.1.2", SmbAddress.normalize("Smb://192.168.1.2/share"))
        assertEquals("192.168.1.2:445", SmbAddress.normalize("sMb://192.168.1.2:445/movies"))
        assertEquals(445, SmbAddress.port("192.168.1.2:445"))
        assertNull(SmbAddress.port("192.168.1.2:0"))
        assertNull(SmbAddress.port("192.168.1.2:99999"))
        assertNull(SmbAddress.port("192.168.1.2:-1"))
        assertEquals("fe80::1", SmbAddress.hostPart("[fe80::1]:445"))
        assertEquals(445, SmbAddress.port("[fe80::1]:445"))
        assertEquals("fe80::1", SmbAddress.hostPart("fe80::1"))
        assertNull(SmbAddress.port("fe80::1"))
    }

    @Test
    fun `ResumeRules 过滤空目录并规范化尾斜杠`() {
        val source = SourceRef(SourceType.LOCAL)
        val record = ResumeRecord(
            mediaUri = "file:///storage/emulated/0/Movies/ep1.mp4",
            fileName = "ep1.mp4",
            positionMs = 10_000L,
            durationMs = 60_000L,
            sourceType = SourceType.LOCAL,
            connectionId = null,
            shareName = null,
            path = "/storage/emulated/0/Movies/ep1.mp4",
            timestamp = 1L
        )
        assertTrue(
            ResumeRules.shouldDropHistory(
                record, emptySet(), setOf("/storage/emulated/0/Movies/"), source
            )
        )
        assertFalse(
            ResumeRules.shouldDropHistory(record, emptySet(), setOf(""), source)
        )
    }

    @Test
    fun `SmbRanges 极大偏移加法不溢出`() {
        val r = SmbRanges.forwardRange(
            positionMs = 500L,
            durationMs = 1000L,
            sizeBytes = Long.MAX_VALUE - 10,
            aheadBytes = Long.MAX_VALUE
        )
        assertEquals(Long.MAX_VALUE - 10, r?.end)
    }

    @Test
    fun `EpubReader 路径规范化与百分号解码不依赖宿主机文件系统`() {
        assertEquals("OEBPS/Images/01.jpg", EpubReader.resolveArchivePath("OEBPS/Text", "../Images/01.jpg"))
        assertEquals("sdcard/01.jpg", EpubReader.resolveArchivePath("sdcard", "01.jpg"))
        assertEquals("Images/第1话 01+2.jpg", EpubReader.decodePercentPath("Images/%E7%AC%AC1%E8%AF%9D%2001+2.jpg"))
        assertEquals("Text/ch01.xhtml", EpubReader.stripFragment("Text/ch01.xhtml#p1"))
    }
}
