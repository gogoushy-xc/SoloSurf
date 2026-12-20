package com.xichen.yoru.ui.home

import com.xichen.yoru.data.ComicDirection
import com.xichen.yoru.data.ComicRecord
import com.xichen.yoru.data.FavoriteFolder
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickFindRulesTest {

    private val videos = listOf(
        ResumeRecord(
            mediaUri = "smb://nas/Movies/Dune.Part.Two.2024.4K.HDR.mkv",
            fileName = "Dune.Part.Two.2024.4K.HDR.mkv",
            positionMs = 1_200_000L,
            durationMs = 9_600_000L,
            sourceType = SourceType.SMB,
            connectionId = "nas-1",
            shareName = "Movies",
            path = "SciFi/Dune.Part.Two.2024.4K.HDR.mkv",
            timestamp = 200L
        ),
        ResumeRecord(
            mediaUri = "file:///storage/emulated/0/Movies/千与千寻.mkv",
            fileName = "千与千寻.mkv",
            positionMs = 300_000L,
            durationMs = 7_500_000L,
            sourceType = SourceType.LOCAL,
            connectionId = null,
            shareName = null,
            path = "/storage/emulated/0/Movies/千与千寻.mkv",
            timestamp = 100L
        )
    )

    private val comics = listOf(
        ComicRecord(
            sourceId = "\\\\nas\\Manga\\ChainsawMan",
            title = "电锯人 Vol.12 [Reze]",
            page = 14,
            pageCount = 192,
            direction = ComicDirection.RIGHT,
            timestamp = 300L,
            sourceType = SourceType.SMB,
            connectionId = "nas-1",
            shareName = "Manga",
            path = "ChainsawMan",
            archive = false
        )
    )

    private val favorites = listOf(
        FavoriteFolder(
            id = "SMB|nas-1|Movies|4K",
            sourceType = SourceType.SMB,
            connectionId = "nas-1",
            shareName = "Movies",
            path = "4K",
            label = "4K 蓝光原盘",
            sourceLabel = "DXP4800",
            displayPath = "/Movies/4K",
            addedAt = 400L
        )
    )

    @Test
    fun blankQueryReturnsRecentCombinedItems() {
        val hits = QuickFindRules.search("   ", videos, comics, favorites)
        assertEquals(4, hits.size)
        assertEquals(QuickFindKind.VIDEO, hits[0].kind)
    }

    @Test
    fun matchesChineseEnglishCaseInsensitiveAndMultiToken() {
        assertEquals(1, QuickFindRules.search("dune hdr", videos, comics, favorites).size)
        assertEquals(1, QuickFindRules.search("千与", videos, comics, favorites).size)
        assertEquals(1, QuickFindRules.search("[reze]", videos, comics, favorites).size)
        assertEquals(1, QuickFindRules.search("dxp4800 蓝光", videos, comics, favorites).size)
    }

    @Test
    fun handlesEmptyStoreAndLongQueryWithoutCrash() {
        assertTrue(QuickFindRules.search("anything", emptyList(), emptyList(), emptyList()).isEmpty())
        val longQuery = "x".repeat(512)
        assertTrue(QuickFindRules.search(longQuery, videos, comics, favorites).isEmpty())
    }
}
