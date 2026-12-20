package com.xichen.yoru.ui.browser

import com.xichen.yoru.util.MediaTypes

/**
 * 压缩包漫画扩展名识别。
 *
 * MediaTypes 只负责视频/图片/字幕的分类，压缩包契约见 docs/05 §1：
 * zip/cbz/rar/cbr/7z/cb7/epub 由 ComicSource 统一打开。浏览器据此打漫画角标并直接入阅读器。
 */
private val comicArchiveExtensions = setOf("zip", "cbz", "rar", "cbr", "7z", "cb7", "epub")

fun isComicArchive(name: String): Boolean =
    MediaTypes.extensionOf(name) in comicArchiveExtensions