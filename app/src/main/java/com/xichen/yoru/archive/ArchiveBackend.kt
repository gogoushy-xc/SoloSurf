package com.xichen.yoru.archive

import com.xichen.yoru.data.ComicErrors
import com.xichen.yoru.data.SourceErrorKind
import com.xichen.yoru.data.SourceException
import com.xichen.yoru.util.Failures
import com.xichen.yoru.util.MediaTypes
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/** 压缩包格式路由目标。zip/cbz 走纯 JVM 的 java.util.zip；rar/7z/epub 走 libarchive native。 */
enum class ArchiveFormat { ZIP, RAR, SEVEN_Z, EPUB }

/**
 * 压缩包读取后端的统一抽象，把 vendor 层（libarchive / EpubReader）与上层 ComicSource 解耦。
 *
 * - [imagePages]：返回有序的图片条目名，作为漫画页序；
 * - [openEntry]：按条目名打开解压流，调用方负责 close；
 * - 后端持有期间占用 fd / mmap，[close] 必须释放。
 *
 * zip/cbz 用 [ZipBackend]（java.util.zip，JVM 单测可造夹具直接验证）；
 * rar/cbr/7z/cb7 用 [LibarchiveBackend]（native，设备层验证）；
 * epub 用 [EpubBackend]（libarchive + jsoup spine 顺序，设备层验证）。
 */
internal interface ArchiveBackend : Closeable {
    fun imagePages(): List<String>
    fun openEntry(name: String): InputStream?

    companion object {
        fun open(file: File, format: ArchiveFormat): ArchiveBackend = when (format) {
            ArchiveFormat.ZIP -> ZipBackend(file)
            ArchiveFormat.RAR, ArchiveFormat.SEVEN_Z -> LibarchiveBackend(file)
            ArchiveFormat.EPUB -> EpubBackend(file)
        }
    }
}

/** 纯 JVM zip/cbz 后端：java.util.zip.ZipFile 线程安全，可并发取条目。 */
internal class ZipBackend(private val file: File) : ArchiveBackend {
    private val zip = try {
        ZipFile(file)
    } catch (e: Exception) {
        throw mapZip(e)
    }

    override fun imagePages(): List<String> = try {
        java.util.Collections.list(zip.entries()).asSequence()
            .filter { !it.isDirectory && !isMacMetadata(it.name) && MediaTypes.isImage(it.name) }
            .map { it.name }
            .toList()
            .naturalPageOrder()
    } catch (e: Exception) {
        throw mapZip(e)
    }

    override fun openEntry(name: String): InputStream? {
        val entry = zip.getEntry(name) ?: return null
        return try {
            zip.getInputStream(entry)
        } catch (e: Exception) {
            throw mapZip(e)
        }
    }

    override fun close() {
        runCatching { zip.close() }.onFailure { Failures.log("ZipBackend·关闭 ${file.name}", it) }
    }
}

/** libarchive native 后端：覆盖 RAR/RAR5 与 7z，mmap 整包读取。 */
internal class LibarchiveBackend(private val file: File) : ArchiveBackend {
    private val reader = try {
        ArchiveOpen.reader(file)
    } catch (e: Exception) {
        throw mapArchive(e)
    }

    override fun imagePages(): List<String> = try {
        // 图片扩展名即视为页（目录不会带图片扩展名）。个别格式（7z/RAR）libarchive 的
        // filetype 缺省不为 AE_IFREG，不能依赖 isFile 过滤，否则整包被误判为空。
        reader.useEntries { seq ->
            seq.filter { !isMacMetadata(it.name) && MediaTypes.isImage(it.name) }
                .map { it.name }
                .toList()
        }.naturalPageOrder()
    } catch (e: Exception) {
        throw mapArchive(e)
    }

    override fun openEntry(name: String): InputStream? = try {
        reader.getInputStream(name)
    } catch (e: Exception) {
        throw mapArchive(e)
    }

    override fun close() {
        runCatching { reader.close() }.onFailure { Failures.log("LibarchiveBackend·关闭 ${file.name}", it) }
    }
}

/** EPUB 后端：libarchive 取条目 + jsoup 解析 OPF/spine，按作者阅读顺序而非自然排序。 */
internal class EpubBackend(private val file: File) : ArchiveBackend {
    private val epub = try {
        ArchiveOpen.epub(file)
    } catch (e: Exception) {
        throw mapArchive(e)
    }

    override fun imagePages(): List<String> = try {
        epub.getImagesFromPages()
    } catch (e: Exception) {
        throw mapArchive(e)
    }

    override fun openEntry(name: String): InputStream? = try {
        epub.getInputStream(name)
    } catch (e: Exception) {
        throw mapArchive(e)
    }

    override fun close() {
        // EpubReader.close 委托给 ArchiveReader.close（munmap）。
        runCatching { epub.close() }.onFailure { Failures.log("EpubBackend·关闭 ${file.name}", it) }
    }
}

private fun isMacMetadata(name: String): Boolean {
    val normalized = name.replace('\\', '/')
    if (normalized.startsWith("__MACOSX/") || normalized.contains("/__MACOSX/")) return true
    val fileName = normalized.substringAfterLast('/')
    return fileName.startsWith("._")
}

/** java.util.zip 异常 → 契约错误态：加密包与损坏包分开给文案。 */
private fun mapZip(e: Exception): SourceException {
    if (e is SourceException) return e
    Failures.log("ZipBackend·打开失败", e)
    val text = generateSequence(e as Throwable) { it.cause }.joinToString(" ") { it.message.orEmpty() }.lowercase()
    return if (text.contains("encrypt") || text.contains("password")) {
        SourceException(SourceErrorKind.READ, ComicErrors.ENCRYPTED, e)
    } else {
        SourceException(SourceErrorKind.READ, ComicErrors.CORRUPT, e)
    }
}

/** libarchive 异常 → 契约错误态：加密包与损坏包分开给文案。 */
private fun mapArchive(e: Exception): SourceException {
    if (e is SourceException) return e
    Failures.log("ArchiveBackend·打开失败", e)
    val text = generateSequence(e as Throwable) { it.cause }.joinToString(" ") { it.message.orEmpty() }.lowercase()
    val encrypted = text.contains("password") || text.contains("passphrase") ||
        text.contains("encrypt") || text.contains("decrypt")
    return if (encrypted) {
        SourceException(SourceErrorKind.READ, ComicErrors.ENCRYPTED, e)
    } else {
        SourceException(SourceErrorKind.READ, ComicErrors.CORRUPT, e)
    }
}