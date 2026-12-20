/*
 * Vendored from Mihon (https://github.com/mihonapp/mihon) core/archive module, main branch.
 * Copyright (C) Mihon contributors.
 * Modified for YORU: package renamed to com.xichen.yoru.archive; fixed URI decoding, pure-string zip path resolution, and null safety.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.xichen.yoru.archive

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder

/**
 * Wrapper over ArchiveReader to load files in epub format.
 */
class EpubReader(private val reader: ArchiveReader) : Closeable by reader {

    /**
     * Path separator used by this epub.
     */
    private val pathSeparator = getPathSeparator()

    /**
     * Returns an input stream for reading the contents of the specified zip file entry.
     * Supports URL-encoded href/src entries (e.g. %20 or percent-encoded CJK names).
     */
    fun getInputStream(entryName: String): InputStream? {
        reader.getInputStream(entryName)?.let { return it }
        val decoded = decodePercentPath(entryName)
        if (decoded != entryName) {
            reader.getInputStream(decoded)?.let { return it }
        }
        return null
    }

    /**
     * Returns the path of all the images found in the epub file.
     */
    fun getImagesFromPages(): List<String> {
        val ref = getPackageHref()
        val doc = getPackageDocument(ref)
        val pages = getPagesFromDocument(doc)
        return getImagesFromPages(pages, ref)
    }

    /**
     * Returns the path to the package document.
     */
    fun getPackageHref(): String {
        val meta = getInputStream(resolveZipPath("META-INF", "container.xml"))
        if (meta != null) {
            val metaDoc = meta.use { Jsoup.parse(it, null, "", Parser.xmlParser()) }
            val path = metaDoc.getElementsByTag("rootfile").first()?.attr("full-path")
            if (!path.isNullOrBlank()) {
                return path
            }
        }
        return resolveZipPath("OEBPS", "content.opf")
    }

    /**
     * Returns the package document where all the files are listed.
     */
    fun getPackageDocument(ref: String): Document {
        val stream = getInputStream(ref)
            ?: throw IOException("无法在 EPUB 中找到包描述文件：$ref")
        return stream.use { Jsoup.parse(it, null, "", Parser.xmlParser()) }
    }

    /**
     * Returns all the pages from the epub.
     */
    private fun getPagesFromDocument(document: Document): List<String> {
        val pages = document.select("manifest > item")
            .filter { node -> "application/xhtml+xml" == node.attr("media-type") }
            .associateBy { it.attr("id") }

        val spine = document.select("spine > itemref").map { it.attr("idref") }
        return spine.mapNotNull { pages[it] }.map { it.attr("href") }.filter { it.isNotBlank() }
    }

    /**
     * Returns all the images contained in every page from the epub.
     */
    private fun getImagesFromPages(pages: List<String>, packageHref: String): List<String> {
        val result = mutableListOf<String>()
        val basePath = getParentDirectory(packageHref)
        pages.forEach { page ->
            val entryPath = resolveZipPath(basePath, stripFragment(page))
            val stream = getInputStream(entryPath) ?: return@forEach
            val document = stream.use { Jsoup.parse(it, null, "") }
            val imageBasePath = getParentDirectory(entryPath)

            document.allElements.forEach { element ->
                val rawHref = when (element.tagName()) {
                    "img" -> element.attr("src")
                    "image" -> element.attr("xlink:href").ifBlank { element.attr("href") }
                    else -> ""
                }
                val cleanHref = stripFragment(rawHref)
                if (cleanHref.isNotBlank()) {
                    val resolved = resolveZipPath(imageBasePath, cleanHref)
                    if (resolved.isNotBlank()) result.add(resolved)
                }
            }
        }

        return result
    }

    /**
     * Returns the path separator used by the epub file.
     */
    private fun getPathSeparator(): String {
        val meta = reader.getInputStream("META-INF\\container.xml")
        return if (meta != null) {
            meta.close()
            "\\"
        } else {
            "/"
        }
    }

    /**
     * Resolves a zip path purely by string segments without touching the host filesystem
     * (avoiding Android root symlink expansion such as /sdcard or /etc).
     */
    private fun resolveZipPath(basePath: String, relativePath: String): String {
        return resolveArchivePath(basePath, relativePath, pathSeparator)
    }

    /**
     * Gets the parent directory of a path.
     */
    private fun getParentDirectory(path: String): String {
        val separatorIndex = path.lastIndexOf(pathSeparator)
        return if (separatorIndex >= 0) {
            path.substring(0, separatorIndex)
        } else {
            ""
        }
    }

    internal companion object {
        fun stripFragment(raw: String): String =
            raw.substringBefore('#').substringBefore('?').trim()

        fun decodePercentPath(raw: String): String = runCatching {
            // 保留 '+' 字面量（路径中的 '+' 不是表单空格）
            URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(raw)

        fun resolveArchivePath(basePath: String, relativePath: String, sep: String = "/"): String {
            val cleanRel = relativePath.replace("\\", "/")
            val combined = if (cleanRel.startsWith("/")) {
                cleanRel
            } else {
                val cleanBase = basePath.replace("\\", "/").trim('/')
                if (cleanBase.isEmpty()) cleanRel else "$cleanBase/$cleanRel"
            }
            val stack = ArrayDeque<String>()
            for (seg in combined.split('/')) {
                when (seg) {
                    "", "." -> Unit
                    ".." -> if (stack.isNotEmpty()) stack.removeLast()
                    else -> stack.addLast(seg)
                }
            }
            return stack.joinToString(sep)
        }
    }
}