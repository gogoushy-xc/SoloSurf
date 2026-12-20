package com.xichen.yoru.util

import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumeRulesTest {

    private fun record(
        uri: String = "yoru-smb://c1/movie/a.mp4",
        path: String = "movie/a.mp4",
        source: SourceRef = SourceRef(SourceType.SMB, "c1", "movie"),
        positionMs: Long = 60_000L,
        durationMs: Long = 300_000L,
        timestamp: Long = 1L,
        mediaType: String = "video"
    ) = ResumeRecord(
        mediaUri = uri,
        fileName = path.substringAfterLast('/'),
        positionMs = positionMs,
        durationMs = durationMs,
        sourceType = source.type,
        connectionId = source.connectionId,
        shareName = source.shareName,
        path = path,
        timestamp = timestamp,
        mediaType = mediaType
    )

    @Test
    fun `开头五分钟与片尾不提示续播`() {
        assertFalse(ResumeRules.canResume(300_000L, 4_000L))
        assertFalse(ResumeRules.canResume(300_000L, 5_000L))
        assertTrue(ResumeRules.canResume(300_000L, 6_000L))
        assertFalse(ResumeRules.canResume(300_000L, 290_000L))
        assertFalse(ResumeRules.canResume(0L, 60_000L))
    }

    @Test
    fun `位置差不足阈值不写盘`() {
        assertTrue(ResumeRules.shouldPersist(10_000L, 13_000L, 2_000L))
        assertFalse(ResumeRules.shouldPersist(10_000L, 11_000L, 2_000L))
        assertFalse(ResumeRules.shouldPersist(10_000L, 0L, 2_000L))
        // 回看开头同样要落盘，否则进度永远停在旧位置
        assertTrue(ResumeRules.shouldPersist(100_000L, 90_000L, 2_000L))
    }

    @Test
    fun `续播只取最近一条可续播记录`() {
        val old = record(timestamp = 10L)
        val fresh = record(uri = "yoru-smb://c1/movie/b.mp4", path = "movie/b.mp4", timestamp = 20L)
        val finished = record(
            uri = "yoru-smb://c1/movie/c.mp4",
            path = "movie/c.mp4",
            positionMs = 299_000L,
            timestamp = 30L
        )
        assertEquals(fresh, ResumeRules.pickResume(listOf(old, fresh, finished)))
        assertNull(ResumeRules.pickResume(listOf(finished)))
        assertNull(ResumeRules.pickResume(emptyList()))
    }

    @Test
    fun `非视频类型不参与续播推荐`() {
        val manga = record(mediaType = "manga", timestamp = 99L)
        val video = record(timestamp = 1L)
        assertEquals(video, ResumeRules.pickResume(listOf(manga, video)))
    }

    @Test
    fun `删除文件只清掉它自己的记录`() {
        val target = record()
        val other = record(uri = "yoru-smb://c1/movie/z.mp4", path = "movie/z.mp4")
        assertTrue(
            ResumeRules.shouldDropHistory(
                target, setOf(target.mediaUri), emptySet(), target.source
            )
        )
        assertFalse(
            ResumeRules.shouldDropHistory(
                other, setOf(target.mediaUri), emptySet(), target.source
            )
        )
    }

    @Test
    fun `删除文件夹会连带清掉夹内记录`() {
        val inside = record(path = "movie/剧集/s01e01.mp4")
        val sibling = record(path = "movie/其他/s01e01.mp4")
        val folders = setOf("movie/剧集")
        assertTrue(
            ResumeRules.shouldDropHistory(inside, emptySet(), folders, inside.source)
        )
        assertFalse(
            ResumeRules.shouldDropHistory(sibling, emptySet(), folders, sibling.source)
        )
        // 文件夹本身被删也要清
        val self = record(path = "movie/剧集/")
        assertTrue(
            ResumeRules.shouldDropHistory(self, emptySet(), folders, self.source)
        )
    }

    @Test
    fun `同名路径不跨来源误删`() {
        val local = record(
            uri = "file:///storage/emulated/0/Movies/a.mp4",
            path = "/storage/emulated/0/Movies/a.mp4",
            source = SourceRef(SourceType.LOCAL)
        )
        val folders = setOf("/storage/emulated/0/Movies")
        assertTrue(ResumeRules.shouldDropHistory(local, emptySet(), folders, local.source))
        // 来源不同（NAS 上恰好同名）时不能清
        val nas = record(path = "/storage/emulated/0/Movies/a.mp4")
        assertFalse(
            ResumeRules.shouldDropHistory(
                nas, emptySet(), folders, SourceRef(SourceType.LOCAL)
            )
        )
    }

    @Test
    fun `MediaEntry 目录判定与规则输入一致`() {
        val dir = MediaEntry(
            name = "剧集", path = "movie/剧集", isDirectory = true,
            sizeBytes = 0L, kind = MediaKind.DIR, uri = "yoru-smb://c1/movie/剧集"
        )
        val trimmed = setOf(dir.path.trimEnd('/'))
        val inside = record(path = "movie/剧集/a.mp4")
        assertTrue(ResumeRules.shouldDropHistory(inside, emptySet(), trimmed, inside.source))
    }
}
