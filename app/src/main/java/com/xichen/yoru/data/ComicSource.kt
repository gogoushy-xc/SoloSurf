package com.xichen.yoru.data

import android.graphics.BitmapFactory
import com.xichen.yoru.archive.ArchiveBackend
import com.xichen.yoru.archive.ArchiveFormat
import com.xichen.yoru.archive.NaturalOrder
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.util.CacheKeys
import com.xichen.yoru.util.Failures
import com.xichen.yoru.util.MediaTypes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream

/**
 * 统一漫画源（契约见 docs/05 §1）：文件夹漫画与压缩包漫画实现同一接口。
 *
 * - [id]：本机绝对路径 / SMB 稳定地址 / 压缩包文件路径，作为进度记忆与缓存键；
 * - [pageCount]/[pageName]：纯内存，可在任意线程调用；
 * - [pageFile]：suspend，返回已解码校验的本地缓存文件，越界抛 IndexOutOfBoundsException，
 *   损坏页抛 SourceException(READ)。实现保证资源释放与协程取消安全。
 */
interface ComicSource : Closeable {
    val id: String
    val title: String
    val pageCount: Int
    fun pageName(index: Int): String
    suspend fun pageFile(index: Int): File
}

/** 压缩层错误文案，严格对齐 docs/05 §4.1（重试 / 返回 由界面追加，不进 message）。 */
object ComicErrors {
    const val CORRUPT = "无法打开压缩包：文件已损坏。"
    const val ENCRYPTED = "无法打开压缩包：需要密码，暂不支持。"
    const val EMPTY = "压缩包里没有可读取的图片。"
    const val OVERSIZE = "压缩包超过 300MB，无法在 NAS 上直接阅读。"
    const val PAGE = "这一页加载失败。"
    const val UNSUPPORTED = "无法打开压缩包：格式暂不支持。"
}

/** 页码越界校验纯函数：合法返回原值，非法抛 IndexOutOfBoundsException。 */
internal fun checkPageIndex(index: Int, pageCount: Int): Int {
    if (index < 0 || index >= pageCount) {
        throw IndexOutOfBoundsException("页码越界：$index / $pageCount")
    }
    return index
}

/** 只解文件头校验宽高，复用 ImageCache 的 decodableBounds 语义；拿不到宽高即损坏页。 */
private fun isDecodable(file: File): Boolean {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, options)
    return decodableBounds(options.outWidth, options.outHeight)
}

/**
 * 文件夹漫画：目录内图片按自然排序成页。
 * 本机页直接返回原文件（绝不改写用户文件）；SMB 页按需下载到 comic-pages 缓存。
 */
class FolderComicSource internal constructor(
    override val id: String,
    override val title: String,
    private val pages: List<FolderPage>
) : ComicSource {

    override val pageCount: Int get() = pages.size

    override fun pageName(index: Int): String = pages[checkPageIndex(index, pageCount)].name

    override suspend fun pageFile(index: Int): File = withContext(Dispatchers.IO) {
        val page = pages[checkPageIndex(index, pageCount)]
        val file = page.resolve()
        if (!isDecodable(file)) {
            throw SourceException(SourceErrorKind.READ, ComicErrors.PAGE)
        }
        file
    }

    override fun close() {
        // 文件夹源不持有 native 资源；SMB 页缓存由 ComicCache 统一 trim。
    }
}

/** 文件夹漫画的一页：名字 + 取本地文件的 suspend 解析器（本机直返 / SMB 下载）。 */
class FolderPage(val name: String, val resolve: suspend () -> File)

/**
 * 压缩包漫画：vendor 层（libarchive / java.util.zip / jsoup）桥接。
 * 条目解压产物写 comic-pages/<sourceId 哈希>/，字节触发 LRU trim。
 * 后端 fd/mmap 在 [close] 释放；解压与 close 互斥，协程取消时清理半成品。
 */
class ArchiveComicSource private constructor(
    override val id: String,
    override val title: String,
    private val pages: List<String>,
    private val backend: ArchiveBackend,
    private val pageDir: File,
    private val cache: ComicCache
) : ComicSource {

    private val lock = Any()

    @Volatile
    private var closed = false

    override val pageCount: Int get() = pages.size

    override fun pageName(index: Int): String = pages[checkPageIndex(index, pageCount)]

    override suspend fun pageFile(index: Int): File = withContext(Dispatchers.IO) {
        val entryName = pages[checkPageIndex(index, pageCount)]
        val target = File(pageDir, ComicCache.pageFileName(index, entryName))
        // 协程上下文必须在临界区外捕获：synchronized 内不允许挂起调用。
        val ctx = currentCoroutineContext()
        synchronized(lock) {
            if (closed) throw IllegalStateException("漫画源已关闭")
            if (target.exists() && target.length() > 0L && isDecodable(target)) {
                target.setLastModified(System.currentTimeMillis())
                return@withContext target
            }
            val input = try {
                backend.openEntry(entryName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SourceException) {
                throw e
            } catch (e: Exception) {
                Failures.log("ArchiveComicSource·打开条目 $entryName", e)
                throw SourceException(SourceErrorKind.READ, ComicErrors.PAGE, e)
            } ?: throw SourceException(SourceErrorKind.READ, ComicErrors.PAGE)

            val temp = File.createTempFile(target.name + ".", ".part", pageDir)
            try {
                input.use { stream ->
                    FileOutputStream(temp).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            ctx.ensureActive()
                            val read = stream.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_PAGE_BYTES) {
                                throw SourceException(SourceErrorKind.READ, ComicErrors.PAGE)
                            }
                            out.write(buffer, 0, read)
                        }
                    }
                }
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
            } catch (e: CancellationException) {
                temp.delete()
                throw e
            } catch (e: Exception) {
                temp.delete()
                Failures.log("ArchiveComicSource·解压条目 $entryName", e)
                throw SourceException(SourceErrorKind.READ, ComicErrors.PAGE, e)
            }
            if (!isDecodable(target)) {
                target.delete()
                throw SourceException(SourceErrorKind.READ, ComicErrors.PAGE)
            }
            cache.afterPageWrite(target)
            target
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            backend.close()
        }
    }

    companion object {
        private const val MAX_PAGE_BYTES = 64L * 1024L * 1024L

        /**
         * 打开本机压缩包文件（SMB 包须先经 ComicCache.fetchSmbArchive 落到本地）。
         * 损坏 / 加密由后端映射为 SourceException(READ)；空包 / 无图片抛 NOT_FOUND。
         */
        suspend fun open(
            file: File,
            id: String,
            title: String,
            format: ArchiveFormat,
            cache: ComicCache
        ): ArchiveComicSource = withContext(Dispatchers.IO) {
            val backend = ArchiveBackend.open(file, format)
            try {
                val pages = backend.imagePages()
                currentCoroutineContext().ensureActive()
                if (pages.isEmpty()) {
                    throw SourceException(SourceErrorKind.NOT_FOUND, ComicErrors.EMPTY)
                }
                ArchiveComicSource(id, title, pages, backend, cache.pageDir(id), cache)
            } catch (e: CancellationException) {
                backend.close()
                throw e
            } catch (e: SourceException) {
                backend.close()
                throw e
            } catch (e: Exception) {
                backend.close()
                Failures.log("ArchiveComicSource·索引 ${file.name}", e)
                throw SourceException(SourceErrorKind.READ, ComicErrors.CORRUPT, e)
            }
        }
    }
}

/**
 * 漫画源工厂与格式路由（契约见 docs/05 §1.2）。
 *
 * docs 原签名 open(access: Access, ...)；本工程并无统一 Access 类型，访问方式由 entry.uri
 * 的 scheme 决定（file:// 本机 / yoru-smb:// NAS），语义不变：目录→FolderComicSource，
 * zip/cbz/rar/cbr/7z/cb7/epub→ArchiveComicSource。路由判定 [route]/[formatOf] 为纯函数，可 JVM 单测。
 */
object ComicSources {

    /** 扩展名 → 压缩格式；非压缩包返回 null。 */
    fun formatOf(name: String): ArchiveFormat? = when (MediaTypes.extensionOf(name)) {
        "zip", "cbz" -> ArchiveFormat.ZIP
        "rar", "cbr" -> ArchiveFormat.RAR
        "7z", "cb7" -> ArchiveFormat.SEVEN_Z
        "epub" -> ArchiveFormat.EPUB
        else -> null
    }

    fun isArchive(name: String): Boolean = formatOf(name) != null

    /** 路由结果：目录 / 指定格式压缩包 / 不支持。纯函数，无 Android 依赖。 */
    sealed interface Route {
        data object Folder : Route
        data class Archive(val format: ArchiveFormat) : Route
        data object Unsupported : Route
    }

    fun route(isDirectory: Boolean, name: String): Route = when {
        isDirectory -> Route.Folder
        else -> formatOf(name)?.let { Route.Archive(it) } ?: Route.Unsupported
    }

    /**
     * 打开一个漫画源。[cacheRoot] 传 App cacheDir；[cache] 可注入复用同一 ComicCache 实例。
     * SMB 压缩包先整包下载到 comic-archives（超 300MB 拒绝），本机包直接交给后端 mmap。
     */
    suspend fun open(
        entry: MediaEntry,
        cacheRoot: File,
        cache: ComicCache = ComicCache(cacheRoot)
    ): ComicSource = withContext(Dispatchers.IO) {
        when (val route = route(entry.isDirectory, entry.name)) {
            Route.Folder -> openFolder(entry, cache)
            is Route.Archive -> openArchive(entry, route.format, cache)
            Route.Unsupported -> throw SourceException(SourceErrorKind.READ, ComicErrors.UNSUPPORTED)
        }
    }

    private suspend fun openArchive(entry: MediaEntry, format: ArchiveFormat, cache: ComicCache): ComicSource {
        val id = sourceId(entry)
        val title = MediaTypes.baseName(entry.name)
        val file = resolveLocalArchive(entry, id, cache)
        return ArchiveComicSource.open(file, id, title, format, cache)
    }

    private suspend fun resolveLocalArchive(entry: MediaEntry, id: String, cache: ComicCache): File {
        if (isSmb(entry)) {
            val target = SmbAccess.parse(entry.uri)
                ?: throw SourceException(SourceErrorKind.NOT_FOUND, "文件地址无效。")
            return cache.fetchSmbArchive(target, id)
        }
        val file = File(entry.path)
        if (!file.exists()) {
            throw SourceException(SourceErrorKind.NOT_FOUND, "这个压缩包不存在，可能已被移动或删除。")
        }
        return file
    }

    private suspend fun openFolder(entry: MediaEntry, cache: ComicCache): ComicSource {
        val id = sourceId(entry)
        val title = entry.name
        if (isSmb(entry)) {
            val target = SmbAccess.parse(entry.uri)
                ?: throw SourceException(SourceErrorKind.NOT_FOUND, "文件地址无效。")
            val images = Smb2Access.list(target.connection, target.share, target.path, false)
                .filter { !it.isDirectory && MediaTypes.isImage(it.name) }
                .sortedWith { a, b -> NaturalOrder.compare(a.name, b.name) }
            if (images.isEmpty()) {
                throw SourceException(SourceErrorKind.NOT_FOUND, "这个文件夹里没有可读取的图片。")
            }
            val pageDir = cache.pageDir(id)
            val pages = images.map { img -> FolderPage(img.name) { smbPageFile(img, pageDir, cache) } }
            return FolderComicSource(id, title, pages)
        }
        val dir = File(entry.path)
        if (!dir.exists()) {
            throw SourceException(SourceErrorKind.NOT_FOUND, "这个文件夹不存在，可能已被移动或删除。")
        }
        if (!dir.isDirectory) throw SourceException(SourceErrorKind.READ, "这不是一个文件夹。")
        val children = dir.listFiles()
            ?: throw SourceException(
                SourceErrorKind.PERMISSION,
                "无法读取这个文件夹。请确认独映已获得「所有文件访问」权限。"
            )
        val images = children.asSequence()
            .filter { !it.name.startsWith(".") && it.isFile && MediaTypes.isImage(it.name) }
            .sortedWith { a, b -> NaturalOrder.compare(a.name, b.name) }
            .toList()
        if (images.isEmpty()) {
            throw SourceException(SourceErrorKind.NOT_FOUND, "这个文件夹里没有可读取的图片。")
        }
        val pages = images.map { file -> FolderPage(file.name) { file } }
        return FolderComicSource(id, title, pages)
    }

    /** SMB 文件夹单页按需下载到 comic-pages 缓存；坏页主动清理并触发 LRU trim。 */
    private suspend fun smbPageFile(image: MediaEntry, pageDir: File, cache: ComicCache): File {
        val target = File(pageDir, CacheKeys.sha1(image.uri) + ".img")
        if (target.exists() && target.length() > 0L) {
            if (isDecodable(target)) {
                target.setLastModified(System.currentTimeMillis())
                return target
            }
            target.delete()
        }
        val bytes = try {
            Smb2Access.readBytes(image.uri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw Smb2Access.mapError(e, "无法从 NAS 读取这一页。")
        }
        val temp = File.createTempFile(target.name + ".", ".part", pageDir)
        try {
            temp.writeBytes(bytes)
            if (!isDecodable(temp)) {
                temp.delete()
                throw SourceException(SourceErrorKind.READ, ComicErrors.PAGE)
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (e: CancellationException) {
            temp.delete()
            throw e
        } catch (e: SourceException) {
            temp.delete()
            throw e
        } catch (e: Exception) {
            temp.delete()
            throw Smb2Access.mapError(e, "无法从 NAS 读取这一页。")
        }
        cache.afterPageWrite(target)
        return target
    }

    private fun isSmb(entry: MediaEntry): Boolean = entry.uri.startsWith("yoru-smb")

    /** sourceId：本机用绝对路径，SMB 用不含密码的稳定地址（docs/04 §2.2）。 */
    private fun sourceId(entry: MediaEntry): String = if (isSmb(entry)) entry.uri else entry.path
}