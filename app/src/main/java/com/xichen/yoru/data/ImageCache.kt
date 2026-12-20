package com.xichen.yoru.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.util.CacheKeys
import com.xichen.yoru.util.Failures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * 图片统一落到本地文件再交给 Coil：本机直接返回原文件，
 * SMB 图片按需下载到缓存，避免每一帧都重新走网络。
 */
class ImageCache(private val context: Context) {
    private companion object {
        const val LOCK_STRIPES = 32
        const val CACHE_LIMIT = 256L * 1024L * 1024L
        const val TRIM_TRIGGER_BYTES = 32L * 1024L * 1024L
    }

    private val dir = File(context.cacheDir, "smb-images").apply { mkdirs() }

    /** 同 Thumbnails：固定条带锁，避免每个 uri 留下一把永不回收的 Mutex。 */
    private val stripes = Array(LOCK_STRIPES) { Mutex() }
    private val bytesSinceTrim = AtomicLong()
    private val trimLock = Any()

    private fun lockFor(name: String): Mutex =
        stripes[(name.hashCode() and Int.MAX_VALUE) % LOCK_STRIPES]

    suspend fun fileFor(entry: MediaEntry): File = withContext(Dispatchers.IO) {
        if (entry.uri.startsWith("file://")) {
            val file = File(Uri.parse(entry.uri).path ?: entry.path)
            if (!file.exists()) throw SourceException(SourceErrorKind.NOT_FOUND, "图片不存在。")
            ensureDecodable(file)
            return@withContext file
        }
        val target = File(dir, CacheKeys.sha1(entry.uri) + ".img")
        if (target.exists() && target.length() > 0L && runCatching { ensureDecodable(target) }.isSuccess) {
            return@withContext target
        }
        lockFor(target.name).withLock {
            if (target.exists() && target.length() > 0L) {
                if (runCatching { ensureDecodable(target) }.isSuccess) return@withLock target
                target.delete()
            }
            val temp = File.createTempFile(target.name + ".", ".part", dir)
            val written = try {
                val bytes = Smb2Access.readBytes(entry.uri)
                temp.writeBytes(bytes)
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                target
            } catch (e: CancellationException) {
                temp.delete()
                throw e
            } catch (e: Exception) {
                temp.delete()
                throw Smb2Access.mapError(e, "无法从 NAS 读取这张图片。")
            }
            if (runCatching { ensureDecodable(written) }.isFailure) {
                written.delete()
                throw SourceException(SourceErrorKind.READ, "这张图片已损坏，无法解码。")
            }
            afterWrite(written)
            written
        }
    }

    /** 只解文件头：宽高都拿不到说明不是完整图片，截断或损坏的文件在这里就拦住，别留给界面一片黑。 */
    private fun ensureDecodable(file: File) {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        if (!decodableBounds(options.outWidth, options.outHeight)) {
            throw SourceException(SourceErrorKind.READ, "这张图片已损坏，无法解码。")
        }
    }

    suspend fun ratioFor(entry: MediaEntry): Float = withContext(Dispatchers.IO) {
        try {
            val file = fileFor(entry)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            if (decodableBounds(options.outWidth, options.outHeight)) {
                (options.outWidth.toFloat() / options.outHeight.toFloat()).coerceIn(0.15f, 3f)
            } else {
                0.7f
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0.7f
        }
    }

    /** 缓存占用（字节），供设置页展示。 */
    fun usage(): Long = dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    /** 只删应用缓存里的 NAS 图片副本，共享上的原图不动。 */
    fun clear() {
        dir.listFiles()?.forEach { file ->
            if (!file.delete()) Failures.log("ImageCache·删除缓存失败 ${file.name}")
        }
        bytesSinceTrim.set(0L)
    }

    private fun afterWrite(target: File) {
        if (bytesSinceTrim.addAndGet(target.length()) < TRIM_TRIGGER_BYTES) return
        bytesSinceTrim.set(0L)
        trimCache()
    }

    private fun trimCache() = synchronized(trimLock) {
        val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= CACHE_LIMIT) break
            total -= file.length()
            file.delete()
        }
    }

}

/** BitmapFactory 只解文件头拿到的宽高：两者都为正才算是一张能解码的图片。 */
internal fun decodableBounds(width: Int, height: Int): Boolean = width > 0 && height > 0
