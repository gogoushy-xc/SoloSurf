package com.xichen.yoru.data

import com.xichen.yoru.archive.ArchiveFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 漫画内容层单测（docs/07 §1.1）：
 * - ComicSources 格式路由（纯函数）；
 * - 缓存键 / LRU trim / 页码越界（纯函数）；
 * - ArchiveComicSource 用 java.util.zip 现造 zip 夹具验证页数 / 排序 / 空包 / 损坏包。
 *
 * rar/7z/epub 走 libarchive native，单测不强求，留主会话设备层验证。
 * pageFile 的 BitmapFactory 解码校验依赖 Android，单测只覆盖不触解码的 open/pageCount/pageName。
 */
class ComicSourceTest {

    @Rule
    @JvmField
    val tmp = TemporaryFolder()

    // ---------------------------------------------------------------------
    // 格式路由（纯函数）
    // ---------------------------------------------------------------------

    @Test
    fun `扩展名路由到正确压缩格式`() {
        assertEquals(ArchiveFormat.ZIP, ComicSources.formatOf("comic.zip"))
        assertEquals(ArchiveFormat.ZIP, ComicSources.formatOf("comic.cbz"))
        assertEquals(ArchiveFormat.RAR, ComicSources.formatOf("comic.rar"))
        assertEquals(ArchiveFormat.RAR, ComicSources.formatOf("comic.cbr"))
        assertEquals(ArchiveFormat.SEVEN_Z, ComicSources.formatOf("comic.7z"))
        assertEquals(ArchiveFormat.SEVEN_Z, ComicSources.formatOf("comic.cb7"))
        assertEquals(ArchiveFormat.EPUB, ComicSources.formatOf("comic.epub"))
    }

    @Test
    fun `扩展名大小写不敏感`() {
        assertEquals(ArchiveFormat.ZIP, ComicSources.formatOf("COMIC.CBZ"))
        assertEquals(ArchiveFormat.EPUB, ComicSources.formatOf("Comic.EPub"))
    }

    @Test
    fun `非压缩包返回 null`() {
        assertNull(ComicSources.formatOf("photo.jpg"))
        assertNull(ComicSources.formatOf("note.txt"))
        assertNull(ComicSources.formatOf("noextension"))
        assertTrue(!ComicSources.isArchive("photo.jpg"))
        assertTrue(ComicSources.isArchive("photo.cbz"))
    }

    @Test
    fun `目录优先路由为文件夹`() {
        assertEquals(ComicSources.Route.Folder, ComicSources.route(true, "任意名字.zip"))
        assertEquals(ComicSources.Route.Folder, ComicSources.route(true, "文件夹"))
    }

    @Test
    fun `文件按格式路由压缩包或不支持`() {
        assertEquals(ComicSources.Route.Archive(ArchiveFormat.ZIP), ComicSources.route(false, "a.cbz"))
        assertEquals(ComicSources.Route.Archive(ArchiveFormat.RAR), ComicSources.route(false, "a.cbr"))
        assertEquals(ComicSources.Route.Archive(ArchiveFormat.SEVEN_Z), ComicSources.route(false, "a.cb7"))
        assertEquals(ComicSources.Route.Archive(ArchiveFormat.EPUB), ComicSources.route(false, "a.epub"))
        assertEquals(ComicSources.Route.Unsupported, ComicSources.route(false, "a.txt"))
    }

    // ---------------------------------------------------------------------
    // 页码越界纯函数
    // ---------------------------------------------------------------------

    @Test
    fun `合法页码原样返回`() {
        assertEquals(0, checkPageIndex(0, 3))
        assertEquals(2, checkPageIndex(2, 3))
    }

    @Test
    fun `越界页码抛 IndexOutOfBoundsException`() {
        assertThrows(IndexOutOfBoundsException::class.java) { checkPageIndex(-1, 3) }
        assertThrows(IndexOutOfBoundsException::class.java) { checkPageIndex(3, 3) }
        assertThrows(IndexOutOfBoundsException::class.java) { checkPageIndex(0, 0) }
    }

    // ---------------------------------------------------------------------
    // 缓存键纯函数
    // ---------------------------------------------------------------------

    @Test
    fun `页目录名稳定且为安全单层哈希`() {
        val name = ComicCache.pageDirName("/sdcard/Movies/漫画/包.cbz")
        assertEquals(name, ComicCache.pageDirName("/sdcard/Movies/漫画/包.cbz"))
        assertEquals(40, name.length)
        assertTrue(name.matches(Regex("[0-9a-f]{40}")))
        assertNotEquals(name, ComicCache.pageDirName("/另一个路径.cbz"))
    }

    @Test
    fun `页文件名由页序与条目名共同决定`() {
        val a = ComicCache.pageFileName(0, "001.jpg")
        assertEquals(a, ComicCache.pageFileName(0, "001.jpg"))
        assertTrue(a.endsWith(".img"))
        assertTrue(a.startsWith("00000_"))
        assertNotEquals(a, ComicCache.pageFileName(1, "001.jpg"))
        assertNotEquals(a, ComicCache.pageFileName(0, "002.jpg"))
    }

    @Test
    fun `整包副本名随大小区分`() {
        val a = ComicCache.archiveName("smb://host/share/a.cbz", 1024L)
        assertEquals(a, ComicCache.archiveName("smb://host/share/a.cbz", 1024L))
        assertTrue(a.endsWith(".arc"))
        assertNotEquals(a, ComicCache.archiveName("smb://host/share/a.cbz", 2048L))
        assertNotEquals(a, ComicCache.archiveName("smb://host/share/b.cbz", 1024L))
    }

    // ---------------------------------------------------------------------
    // LRU trim 纯函数
    // ---------------------------------------------------------------------

    @Test
    fun `未超限不删任何文件`() {
        val files = listOf(
            CacheFile("a", 100L, 1L),
            CacheFile("b", 100L, 2L)
        )
        assertTrue(ComicCache.trimPlan(files, 200L).isEmpty())
        assertTrue(ComicCache.trimPlan(files, 300L).isEmpty())
    }

    @Test
    fun `超限按最旧优先删到上限以内`() {
        val files = listOf(
            CacheFile("new", 100L, 3L),
            CacheFile("old", 100L, 1L),
            CacheFile("mid", 100L, 2L)
        )
        // 总 300，上限 150：删 old(→200) 仍超，再删 mid(→100) 达标。
        assertEquals(listOf("old", "mid"), ComicCache.trimPlan(files, 150L))
    }

    @Test
    fun `恰好删到等于上限即停`() {
        val files = listOf(
            CacheFile("a", 100L, 1L),
            CacheFile("b", 100L, 2L),
            CacheFile("c", 100L, 3L)
        )
        assertEquals(listOf("a"), ComicCache.trimPlan(files, 200L))
    }

    // ---------------------------------------------------------------------
    // ArchiveComicSource：JVM zip 夹具
    // ---------------------------------------------------------------------

    /** 用 java.util.zip 现造 zip；条目内容任意（open 只按名字筛图片，不解码）。 */
    private fun makeZip(name: String, entries: Map<String, ByteArray>): File {
        val file = tmp.newFile(name)
        ZipOutputStream(FileOutputStream(file)).use { zout ->
            entries.forEach { (entryName, bytes) ->
                zout.putNextEntry(ZipEntry(entryName))
                zout.write(bytes)
                zout.closeEntry()
            }
        }
        return file
    }

    private fun cache(): ComicCache = ComicCache(tmp.newFolder())

    @Test
    fun `zip 页数正确且按自然排序`() = runBlocking {
        val zip = makeZip(
            "ordered.zip",
            linkedMapOf(
                "10.jpg" to ByteArray(8),
                "2.jpg" to ByteArray(8),
                "1.jpg" to ByteArray(8),
                "readme.txt" to ByteArray(8)
            )
        )
        val source = ArchiveComicSource.open(zip, zip.absolutePath, "ordered", ArchiveFormat.ZIP, cache())
        try {
            assertEquals(3, source.pageCount)
            assertEquals("1.jpg", source.pageName(0))
            assertEquals("2.jpg", source.pageName(1))
            assertEquals("10.jpg", source.pageName(2))
            assertEquals("ordered", source.title)
        } finally {
            source.close()
        }
    }

    @Test
    fun `cbz 与 zip 走同一后端`() = runBlocking {
        val zip = makeZip("book.cbz", linkedMapOf("003.png" to ByteArray(4), "001.png" to ByteArray(4)))
        val source = ArchiveComicSource.open(zip, zip.absolutePath, "book", ArchiveFormat.ZIP, cache())
        try {
            assertEquals(2, source.pageCount)
            assertEquals("001.png", source.pageName(0))
            assertEquals("003.png", source.pageName(1))
        } finally {
            source.close()
        }
    }

    @Test
    fun `只有非图片的包视为空包抛 NOT_FOUND`() = runBlocking {
        val zip = makeZip("noimage.zip", linkedMapOf("readme.txt" to ByteArray(4), "info.nfo" to ByteArray(4)))
        val ex = assertThrows(SourceException::class.java) {
            runBlocking { ArchiveComicSource.open(zip, zip.absolutePath, "noimage", ArchiveFormat.ZIP, cache()) }
        }
        assertEquals(SourceErrorKind.NOT_FOUND, ex.kind)
        assertEquals(ComicErrors.EMPTY, ex.message)
    }

    @Test
    fun `完全空包抛 NOT_FOUND`() = runBlocking {
        val zip = makeZip("empty.zip", emptyMap())
        val ex = assertThrows(SourceException::class.java) {
            runBlocking { ArchiveComicSource.open(zip, zip.absolutePath, "empty", ArchiveFormat.ZIP, cache()) }
        }
        assertEquals(SourceErrorKind.NOT_FOUND, ex.kind)
        assertEquals(ComicErrors.EMPTY, ex.message)
    }

    @Test
    fun `截断损坏包抛 READ 损坏文案`() = runBlocking {
        val whole = makeZip(
            "whole.zip",
            linkedMapOf("001.jpg" to ByteArray(64), "002.jpg" to ByteArray(64), "003.jpg" to ByteArray(64))
        )
        val bytes = whole.readBytes()
        val truncated = tmp.newFile("truncated.zip")
        truncated.writeBytes(bytes.copyOf(bytes.size / 2))
        val ex = assertThrows(SourceException::class.java) {
            runBlocking {
                ArchiveComicSource.open(truncated, truncated.absolutePath, "truncated", ArchiveFormat.ZIP, cache())
            }
        }
        assertEquals(SourceErrorKind.READ, ex.kind)
        assertEquals(ComicErrors.CORRUPT, ex.message)
    }

    @Test
    fun `pageName 越界抛 IndexOutOfBoundsException`() = runBlocking {
        val zip = makeZip("bounds.zip", linkedMapOf("1.jpg" to ByteArray(4), "2.jpg" to ByteArray(4)))
        val source = ArchiveComicSource.open(zip, zip.absolutePath, "bounds", ArchiveFormat.ZIP, cache())
        try {
            assertThrows(IndexOutOfBoundsException::class.java) { source.pageName(-1) }
            assertThrows(IndexOutOfBoundsException::class.java) { source.pageName(2) }
        } finally {
            source.close()
        }
        Unit
    }
}