package com.xichen.yoru.data

import com.xichen.yoru.util.CacheKeys
import com.xichen.yoru.util.Failures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

/**
 * 漫画内容层的缓存管理（契约见 docs/03 §1.3、docs/04 §3）。
 *
 * 两类缓存，全部落在 App cacheDir，绝不写 NAS：
 * - comic-archives/：SMB 压缩包整包下载副本，单包超 300MB 拒绝，总量 LRU；
 * - comic-pages/<sourceId 哈希>/：条目解压产物，字节触发 LRU trim（沿用 ImageCache 模式）。
 *
 * 命名与 trim 选择都是纯函数（[pageDirName]/[pageFileName]/[archiveName]/[trimPlan]），可 JVM 单测。
 */
class ComicCache(private val root: File) {

    val archivesDir: File = File(root, "comic-archives").apply { mkdirs() }
    val pagesRoot: File = File(root, "comic-pages").apply { mkdirs() }

    private val bytesSinceTrim = AtomicLong()
    private val trimLock = Any()

    /** 某漫画源的解压页目录；sourceId 含路径分隔符，用 SHA-1 落成单层安全目录名。 */
    fun pageDir(sourceId: String): File = File(pagesRoot, pageDirName(sourceId)).apply { mkdirs() }

    /** 解压写盘后累计字节，达到触发阈值才整体 trim 一次，避免每页都扫盘。 */
    fun afterPageWrite(file: File) {
        if (bytesSinceTrim.addAndGet(file.length()) < TRIM_TRIGGER_BYTES) return
        bytesSinceTrim.set(0L)
        trimPages()
    }

    private fun trimPages() = synchronized(trimLock) {
        val files = pagesRoot.walkTopDown().filter { it.isFile && !it.name.endsWith(".part") }
            .map { CacheFile(it.absolutePath, it.length(), it.lastModified()) }
            .toList()
        val doomed = trimPlan(files, PAGES_LIMIT_BYTES).toSet()
        for (path in doomed) {
            runCatching { File(path).delete() }
                .onFailure { Failures.log("ComicCache·删除页缓存失败 $path", it) }
        }
        // 清掉空的 sourceId 子目录，保持缓存树整洁。
        pagesRoot.listFiles()?.filter { it.isDirectory }?.forEach { dir ->
            if (dir.listFiles().isNullOrEmpty()) runCatching { dir.delete() }
        }
    }

    private fun trimArchives() = synchronized(trimLock) {
        val files = archivesDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }
            ?.map { CacheFile(it.absolutePath, it.length(), it.lastModified()) }
            ?.toList() ?: return
        val doomed = trimPlan(files, ARCHIVES_LIMIT_BYTES).toSet()
        for (path in doomed) {
            runCatching { File(path).delete() }
                .onFailure { Failures.log("ComicCache·删除包缓存失败 $path", it) }
        }
    }

    /**
     * 把 SMB 上的压缩包整包下载到 comic-archives/，走 Smb2Access 预取通道（lane=prefetch，
     * 读盘经 ReadHandle 自有锁，不占用播放共享的 ioLock）。单包超 300MB 直接拒绝。
     * 已存在且大小一致的副本直接复用。取消时清理半成品 .part。
     */
    suspend fun fetchSmbArchive(target: SmbTarget, sourceId: String): File = withContext(Dispatchers.IO) {
        val handle = try {
            Smb2Access.open(target.connection, target.share, target.path, lane = "prefetch")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw Smb2Access.mapError(e, "无法从 NAS 打开这个压缩包。")
        }
        try {
            if (handle.length > ARCHIVE_LIMIT_BYTES) {
                throw SourceException(SourceErrorKind.READ, ComicErrors.OVERSIZE)
            }
            val cached = File(archivesDir, archiveName(sourceId, handle.length))
            if (cached.exists() && cached.length() == handle.length) {
                cached.setLastModified(System.currentTimeMillis())
                return@withContext cached
            }
            val temp = File.createTempFile(cached.name + ".", ".part", archivesDir)
            try {
                FileOutputStream(temp).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var offset = 0L
                    while (offset < handle.length) {
                        currentCoroutineContext().ensureActive()
                        val want = min(buffer.size.toLong(), handle.length - offset).toInt()
                        val read = handle.read(buffer, offset, 0, want)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        offset += read
                    }
                    if (offset < handle.length) throw IOException("压缩包下载不完整")
                }
                if (!temp.renameTo(cached)) {
                    temp.copyTo(cached, overwrite = true)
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
                throw Smb2Access.mapError(e, "无法从 NAS 下载这个压缩包。")
            }
            trimArchives()
            cached
        } finally {
            handle.close()
        }
    }

    /** 缓存占用（字节），供设置页统计。 */
    fun usage(): Long {
        val archives = archivesDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        val pages = pagesRoot.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return archives + pages
    }

    /** 只删 App 缓存副本，NAS / 本机原始压缩包不动。 */
    fun clear() {
        archivesDir.listFiles()?.forEach { f ->
            if (!f.delete()) Failures.log("ComicCache·删除包缓存失败 ${f.name}")
        }
        pagesRoot.walkTopDown().filter { it.isFile }.forEach { f ->
            if (!f.delete()) Failures.log("ComicCache·删除页缓存失败 ${f.name}")
        }
        pagesRoot.listFiles()?.filter { it.isDirectory }?.forEach { it.deleteRecursively() }
        bytesSinceTrim.set(0L)
    }

    companion object {
        /** SMB 单包上限：超过即拒绝在 NAS 上直接阅读（docs/05 §4.1）。 */
        const val ARCHIVE_LIMIT_BYTES: Long = 300L * 1024L * 1024L

        /** 解压页缓存总量上限，沿用 ImageCache 的 256MB。 */
        const val PAGES_LIMIT_BYTES: Long = 256L * 1024L * 1024L

        /** 整包下载缓存总量上限（约 3 个 300MB 包），总量 LRU。 */
        const val ARCHIVES_LIMIT_BYTES: Long = 1L * 1024L * 1024L * 1024L

        /** 累计写盘达到此阈值才触发一次 trim，沿用 ImageCache 的 32MB。 */
        const val TRIM_TRIGGER_BYTES: Long = 32L * 1024L * 1024L

        /** sourceId（含分隔符的路径）→ 单层安全目录名。 */
        fun pageDirName(sourceId: String): String = CacheKeys.sha1(sourceId)

        /** 解压页文件名：页序前缀 + 条目名哈希，稳定且与扩展名无关（解码靠内容嗅探）。 */
        fun pageFileName(index: Int, entryName: String): String =
            index.toString().padStart(5, '0') + "_" + CacheKeys.sha1(entryName) + ".img"

        /** SMB 整包副本名：sourceId + 大小一起哈希，大小变了视为新包重新下载。 */
        fun archiveName(sourceId: String, sizeBytes: Long): String =
            CacheKeys.sha1("$sourceId|$sizeBytes") + ".arc"

        /**
         * 纯函数 LRU trim 计划：按最后修改时间从旧到新删，直到总字节降到上限以内。
         * 返回应删除的文件名（保持删除顺序）；未超限返回空表。
         */
        fun trimPlan(entries: List<CacheFile>, limitBytes: Long): List<String> {
            var total = entries.sumOf { it.bytes }
            if (total <= limitBytes) return emptyList()
            val doomed = mutableListOf<String>()
            for (file in entries.sortedBy { it.lastModified }) {
                if (total <= limitBytes) break
                total -= file.bytes
                doomed.add(file.name)
            }
            return doomed
        }
    }
}

/** trim 纯函数的输入项：name 作为删除键（实际用绝对路径），bytes/lastModified 决定 LRU 顺序。 */
data class CacheFile(val name: String, val bytes: Long, val lastModified: Long)