package com.xichen.yoru

import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.util.Format
import com.xichen.yoru.util.MediaTypes
import com.xichen.yoru.util.NaturalSort
import com.xichen.yoru.util.ResumeRules
import com.xichen.yoru.util.SmbAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLogicTest {
    @Test
    fun naturalSortIsNumericAndStable() {
        val sorted = listOf("10.jpg", "2.jpg", "1.jpg", "01.jpg", "a2.jpg", "a10.jpg")
            .sortedWith(NaturalSort)
        assertEquals(listOf("1.jpg", "01.jpg", "2.jpg", "10.jpg", "a2.jpg", "a10.jpg"), sorted)
    }

    @Test
    fun mediaTypesSplitVideoImageAndSubtitle() {
        assertTrue(MediaTypes.isVideo("movie.MKV"))
        assertTrue(MediaTypes.isVideo("broadcast.ts"))
        assertTrue(MediaTypes.isVideo("disc.m2ts"))
        assertTrue(MediaTypes.isImage("page.JPEG"))
        assertTrue(MediaTypes.isSubtitle("movie.ass"))
        assertFalse(MediaTypes.isVideo("song.flac"))
        // Media3 解析不了这三种容器，已从视频入口移除，避免点了必失败的假入口。
        assertFalse(MediaTypes.isVideo("clip.flv"))
        assertFalse(MediaTypes.isVideo("clip.wmv"))
        assertFalse(MediaTypes.isVideo("disc.iso"))
        assertFalse(MediaTypes.isVisibleInBrowser("clip.flv", false))
        assertEquals(MediaKind.VIDEO, MediaTypes.kindOf("a.mp4"))
        assertEquals(MediaKind.IMAGE, MediaTypes.kindOf("a.webp"))
        assertEquals("application/x-subrip", MediaTypes.subtitleMime("a.srt"))
        assertEquals("movie", MediaTypes.baseName("movie.mp4"))
        assertFalse(MediaTypes.isVisibleInBrowser("song.mp3", false))
        assertTrue(MediaTypes.isVisibleInBrowser("folder", true))
    }

    @Test
    fun smbAddressNormalizesChinesePunctuationAndPrefixes() {
        assertEquals("10.0.2.2:1445", SmbAddress.normalize(" smb://10。0。2。2：1445/movies "))
        assertEquals("nas.local", SmbAddress.normalize("SMB://user:pass@nas.local/share/x"))
        assertEquals("192.168.1.10", SmbAddress.normalize("192.168.1.10/"))
        assertEquals("192.168.1.10", SmbAddress.normalize(" 192.168.1.10： "))
        assertEquals("host", SmbAddress.hostPart("host:445"))
        assertEquals(445, SmbAddress.port("host:445"))
        assertEquals(null, SmbAddress.port("host"))
    }

    @Test
    fun resumeRulesUseFiveSecondsAndNinetyFivePercent() {
        assertFalse(ResumeRules.canResume(100_000, 5_000))
        assertTrue(ResumeRules.canResume(100_000, 5_001))
        assertFalse(ResumeRules.canResume(100_000, 95_000))
        assertTrue(ResumeRules.canResume(100_000, 94_999))
        assertFalse(ResumeRules.canResume(0, 10_000))
        assertTrue(ResumeRules.shouldPersist(1_000, 3_000, 2_000))
        assertFalse(ResumeRules.shouldPersist(1_000, 2_999, 2_000))
    }

    @Test
    fun resumePicksLatestResumableRecord() {
        val old = record("a", 20_000, 1)
        val newestButFinished = record("b", 99_000, 3, duration = 100_000)
        val latest = record("c", 30_000, 2)
        assertEquals("c.mp4", ResumeRules.pickResume(listOf(old, newestButFinished, latest))?.fileName)
        assertEquals(null, ResumeRules.pickResume(emptyList()))
    }

    private fun record(name: String, pos: Long, ts: Long, duration: Long = 100_000) = ResumeRecord(
        mediaUri = "file:///$name.mp4",
        fileName = "$name.mp4",
        positionMs = pos,
        durationMs = duration,
        sourceType = SourceType.LOCAL,
        connectionId = null,
        shareName = null,
        path = "/$name.mp4",
        timestamp = ts
    )

    @Test
    fun durationAndSizeFormatting() {
        assertEquals("00:00", Format.duration(-20))
        assertEquals("00:05", Format.duration(5_900))
        assertEquals("01:05", Format.duration(65_000))
        assertEquals("1:01:05", Format.duration(3_665_000))
        assertEquals("512 B", Format.size(512))
        assertEquals("1.0 KB", Format.size(1024))
        assertEquals("", Format.size(0))
    }

}
