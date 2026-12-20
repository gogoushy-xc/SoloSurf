package com.xichen.yoru.util

import com.xichen.yoru.data.BrowseSort
import com.xichen.yoru.model.MediaEntry

/** 文件夹永远排在文件前面；同一组内按用户选择的规则排序。 */
fun sortEntries(entries: List<MediaEntry>, sort: BrowseSort): List<MediaEntry> {
    val byName = Comparator<MediaEntry> { a, b -> NaturalSort.compare(a.name, b.name) }
    val comparator = when (sort) {
        BrowseSort.NAME_ASC -> byName
        BrowseSort.NAME_DESC -> byName.reversed()
        BrowseSort.DATE_DESC -> compareByDescending<MediaEntry> { it.lastModifiedMs }.then(byName)
        BrowseSort.DATE_ASC -> compareBy<MediaEntry> { it.lastModifiedMs }.then(byName)
        BrowseSort.SIZE_DESC -> compareByDescending<MediaEntry> { it.sizeBytes }.then(byName)
        BrowseSort.SIZE_ASC -> compareBy<MediaEntry> { it.sizeBytes }.then(byName)
    }
    return entries.filter { it.isDirectory }.sortedWith(comparator) +
        entries.filterNot { it.isDirectory }.sortedWith(comparator)
}
