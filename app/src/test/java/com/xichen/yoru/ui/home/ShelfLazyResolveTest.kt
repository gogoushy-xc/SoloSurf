package com.xichen.yoru.ui.home

import com.xichen.yoru.data.ComicDirection
import com.xichen.yoru.data.ComicRecord
import com.xichen.yoru.model.SourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfLazyResolveTest {

    private fun sampleRecord(
        path: String,
        title: String,
        page: Int,
        pageCount: Int,
        archive: Boolean = false
    ) = ComicRecord(
        sourceId = "\\\\nas\\Manga\\$path",
        title = title,
        page = page,
        pageCount = pageCount,
        direction = ComicDirection.RIGHT,
        timestamp = 1_000L,
        sourceType = SourceType.SMB,
        connectionId = "nas-1",
        shareName = "Manga",
        path = path,
        archive = archive
    )

    @Test
    fun buildsShelfBooksInstantlyWithoutNetworkAndDeduplicates() {
        val records = listOf(
            sampleRecord("SeriesA/Vol01", "第一卷", page = 12, pageCount = 180),
            sampleRecord("SeriesA/Vol01", "重复条目", page = 5, pageCount = 180),
            sampleRecord("SeriesB/Vol02.cbz", "第二卷压缩包", page = 999, pageCount = 40, archive = true)
        )

        val books = buildInstantShelfBooks(records, limit = 6)

        assertEquals(2, books.size)
        assertEquals("第一卷", books[0].title)
        assertEquals(12, books[0].page)
        assertEquals(180, books[0].total)
        assertTrue(books[0].needsResolve)
        assertFalse(books[0].isArchiveBook)

        assertEquals("第二卷压缩包", books[1].title)
        assertEquals(39, books[1].page)
        assertEquals("SeriesB", books[1].dirPath)
        assertEquals("SeriesB/Vol02.cbz", books[1].archivePath)
        assertNull(books[1].archive)
        assertTrue(books[1].isArchiveBook)
        assertTrue(books[1].needsResolve)
    }

    @Test
    fun respectsLimitAndZeroInput() {
        val many = (1..10).map { i ->
            sampleRecord("Dir/Book$i", "Book $i", page = 0, pageCount = 10)
        }
        assertEquals(3, buildInstantShelfBooks(many, limit = 3).size)
        assertTrue(buildInstantShelfBooks(many, limit = 0).isEmpty())
        assertTrue(buildInstantShelfBooks(emptyList(), limit = 6).isEmpty())
    }
}
