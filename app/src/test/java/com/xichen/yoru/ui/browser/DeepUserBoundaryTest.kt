package com.xichen.yoru.ui.browser

import com.xichen.yoru.data.ComicDirection
import com.xichen.yoru.data.ComicRecord
import com.xichen.yoru.data.FavoriteFolder
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.home.QuickFindRules
import com.xichen.yoru.ui.home.buildInstantShelfBooks
import com.xichen.yoru.util.ResumeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 深度用户全链路边界单测：
 * 覆盖混排目录媒体筛选、320px 缩略图统一分辨率契约、大目录删除联动清历史，
 * 以及 100 条高压历史/漫画记录下的本地快找与零网络书架构建。
 */
class DeepUserBoundaryTest {

    private fun entry(name: String, kind: MediaKind, isDir: Boolean = false) = MediaEntry(
        name = name,
        path = "Mixed/$name",
        isDirectory = isDir,
        sizeBytes = if (isDir) 0L else 1024L,
        kind = kind,
        uri = "smb://nas/Media/Mixed/$name"
    )

    @Test
    fun mixedDirectoryMediaFilterIsolatesVideoAndAllComicFormats() {
        val entries = listOf(
            entry("Season01", MediaKind.DIR, isDir = true),
            entry("Dune.4K.HDR.mkv", MediaKind.VIDEO),
            entry("Cover.jpg", MediaKind.IMAGE),
            entry("Vol01.zip", MediaKind.OTHER),
            entry("Vol02.CBZ", MediaKind.OTHER),
            entry("Vol03.7z", MediaKind.OTHER),
            entry("Vol04.rar", MediaKind.OTHER),
            entry("Vol05.epub", MediaKind.OTHER),
            entry("readme.txt", MediaKind.OTHER)
        )

        assertEquals(9, filterEntriesByMedia(entries, BrowseMediaFilter.ALL).size)

        val videos = filterEntriesByMedia(entries, BrowseMediaFilter.VIDEO)
        assertEquals(listOf("Dune.4K.HDR.mkv"), videos.map { it.name })

        val manga = filterEntriesByMedia(entries, BrowseMediaFilter.MANGA)
        assertEquals(
            listOf("Cover.jpg", "Vol01.zip", "Vol02.CBZ", "Vol03.7z", "Vol04.rar", "Vol05.epub"),
            manga.map { it.name }
        )
    }

    @Test
    fun unifiedBrowseThumbnailResolutionPreventsDuplicateExtraction() {
        assertEquals(320, BROWSE_THUMBNAIL_PX)
    }

    @Test
    fun deletingFolderDropsNestedSmbHistoryButKeepsSiblingFolder() {
        val source = SourceRef(SourceType.SMB, "nas-1", "Movies")
        val insideDeleted = ResumeRecord(
            mediaUri = "smb://nas-1/Movies/SeriesA/ep01.mkv",
            fileName = "ep01.mkv",
            positionMs = 120_000L,
            durationMs = 1_800_000L,
            sourceType = SourceType.SMB,
            connectionId = "nas-1",
            shareName = "Movies",
            path = "SeriesA/ep01.mkv",
            timestamp = 1_000L
        )
        val siblingFolder = insideDeleted.copy(
            mediaUri = "smb://nas-1/Movies/SeriesA2/ep01.mkv",
            path = "SeriesA2/ep01.mkv"
        )

        assertTrue(
            ResumeRules.shouldDropHistory(
                record = insideDeleted,
                deletedUris = emptySet(),
                deletedFolders = setOf("SeriesA"),
                source = source
            )
        )
        assertFalse(
            ResumeRules.shouldDropHistory(
                record = siblingFolder,
                deletedUris = emptySet(),
                deletedFolders = setOf("SeriesA"),
                source = source
            )
        )
    }

    @Test
    fun highVolumePowerUserQuickFindAndZeroNetworkShelfStayBounded() {
        val videos = (1..100).map { i ->
            ResumeRecord(
                mediaUri = "smb://nas/4K/Clip_$i.mkv",
                fileName = "Clip_${i}_4K_HDR10+.mkv",
                positionMs = 60_000L,
                durationMs = 600_000L,
                sourceType = SourceType.SMB,
                connectionId = "nas-1",
                shareName = "4K",
                path = "SciFi/Clip_$i.mkv",
                timestamp = i.toLong()
            )
        }
        val comics = (1..40).map { i ->
            ComicRecord(
                sourceId = "\\\\nas\\Manga\\Book_${i % 10}",
                title = "系列漫画 Vol.$i",
                page = i,
                pageCount = 20,
                direction = ComicDirection.RIGHT,
                timestamp = i.toLong(),
                sourceType = SourceType.SMB,
                connectionId = "nas-1",
                shareName = "Manga",
                path = "Series/Book_${i % 10}.cbz",
                archive = true
            )
        }
        val favorites = listOf(
            FavoriteFolder(
                id = "SMB|nas-1|4K|SciFi",
                sourceType = SourceType.SMB,
                connectionId = "nas-1",
                shareName = "4K",
                path = "SciFi",
                label = "科幻原盘",
                sourceLabel = "DXP4800",
                displayPath = "/4K/SciFi",
                addedAt = 1L
            )
        )

        val shelf = buildInstantShelfBooks(comics, limit = 6)
        assertEquals(6, shelf.size)
        assertTrue(shelf.all { it.page in 0 until it.total && it.isArchiveBook && it.needsResolve })

        val hits = QuickFindRules.search("4k hdr10+", videos, comics, favorites, limit = 24)
        assertEquals(24, hits.size)

        val favHits = QuickFindRules.search("dxp4800 科幻", videos, comics, favorites)
        assertEquals(1, favHits.size)
    }
}
