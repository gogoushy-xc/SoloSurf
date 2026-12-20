package com.xichen.yoru.util

import com.xichen.yoru.data.BrowseSort
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserSortTest {
    private fun entry(
        name: String,
        directory: Boolean = false,
        size: Long = 0L,
        modified: Long = 0L
    ) = MediaEntry(
        name = name,
        path = name,
        isDirectory = directory,
        sizeBytes = size,
        kind = if (directory) MediaKind.DIR else MediaKind.OTHER,
        uri = "file:///$name",
        lastModifiedMs = modified
    )

    private val entries = listOf(
        entry("b.jpg", size = 20, modified = 200),
        entry("a.jpg", size = 30, modified = 100),
        entry("FolderB", directory = true),
        entry("FolderA", directory = true)
    )

    @Test
    fun nameAscendingKeepsDirectoriesFirst() {
        val names = sortEntries(entries, BrowseSort.NAME_ASC).map { it.name }
        assertEquals(listOf("FolderA", "FolderB", "a.jpg", "b.jpg"), names)
    }

    @Test
    fun nameDescendingKeepsDirectoriesFirst() {
        val names = sortEntries(entries, BrowseSort.NAME_DESC).map { it.name }
        assertEquals(listOf("FolderB", "FolderA", "b.jpg", "a.jpg"), names)
    }

    @Test
    fun sizeSortsOnlyInsideFileGroup() {
        val ascending = sortEntries(entries, BrowseSort.SIZE_ASC).map { it.name }
        assertEquals(listOf("FolderA", "FolderB", "b.jpg", "a.jpg"), ascending)

        val descending = sortEntries(entries, BrowseSort.SIZE_DESC).map { it.name }
        assertEquals(listOf("FolderA", "FolderB", "a.jpg", "b.jpg"), descending)
    }

    @Test
    fun dateSortsOnlyInsideFileGroup() {
        val newestFirst = sortEntries(entries, BrowseSort.DATE_DESC).map { it.name }
        assertEquals(listOf("FolderA", "FolderB", "b.jpg", "a.jpg"), newestFirst)

        val oldestFirst = sortEntries(entries, BrowseSort.DATE_ASC).map { it.name }
        assertEquals(listOf("FolderA", "FolderB", "a.jpg", "b.jpg"), oldestFirst)
    }
}
