package com.xichen.yoru.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.os.Build
import android.net.Uri
import com.xichen.yoru.Yoru
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.util.CacheKeys
import com.xichen.yoru.util.Failures
import com.xichen.yoru.util.HdrRules
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * 文件列表的缩略图。SMB 的图片/视频只读，不写回共享；
 * 生成结果落到应用缓存，下一次不再走网络。
 */
object Thumbnails {
    // 封面只需要几十万像素，48MB 的原图上限等于为一张缩略图把整趟带宽搬空。
    private const val MAX_IMAGE_BYTES = 8L * 1024L * 1024L
    private const val CACHE_LIMIT = 128L * 1024L * 1024L

    /** 攒够这些新写入的字节再扫一次目录，别每存一张就 listFiles()。 */
    private const val TRIM_TRIGGER_BYTES = 8L * 1024L * 1024L

    /** 锁只用来防止同一张封面重复生成；按文件名散列到固定条带，避免每条目一把锁无限堆积。 */
    private const val LOCK_STRIPES = 32

    /** 一次目录预取最多排多少条：再往后是用户翻页之前根本看不到的东西。 */
    private const val PREFETCH_LIMIT = 240

    /** SMB 会话有并发上限，串行生成更稳；本机抽帧很快，两条工人够用。 */
    private const val WORKERS = 2

    /** 失败名单只做"别再重试同一张"，超过这个数就丢最旧的。 */
    private const val FAILED_LIMIT = 512

    private val dir by lazy {
        File(Yoru.context.cacheDir, "thumbs").apply { mkdirs() }
    }
    private val stripes = Array(LOCK_STRIPES) { Mutex() }
    private val smbLock = Mutex()
    private val bytesSinceTrim = AtomicLong()

    private fun lockFor(name: String): Mutex =
        stripes[(name.hashCode() and Int.MAX_VALUE) % LOCK_STRIPES]

    // ---- 目录级预取队列 ----------------------------------------------------
    //
    // 队列本体在 ThumbnailQueue（不依赖 Android，规则可单测）；这里只提供
    // "键怎么算 / 缓存文件在哪 / 怎么生成"三件事。

    private val queue = ThumbnailQueue<Pair<MediaEntry, Int>, File>(
        keyOf = { (entry, targetPx) -> keyOf(entry, targetPx) },
        cachedOf = { key -> File(dir, "$key.jpg").takeIf { it.exists() && it.length() > 0L } },
        generate = { (entry, targetPx) -> load(entry, targetPx) }
    )

    /** 进入目录时按列表顺序排队生成，滚出屏幕不会取消。 */
    fun prefetch(entries: List<MediaEntry>, targetPx: Int) {
        queue.prefetch(entries.filter { isGeneratable(it) }.map { it to targetPx })
    }

    /** 纯本地磁盘命中检查：快速滚动期间直接取已落盘缩略图，零 SMB/网络/队列开销。 */
    fun peekCached(entry: MediaEntry, targetPx: Int): File? {
        if (entry.kind != MediaKind.VIDEO && entry.kind != MediaKind.IMAGE) return null
        if (entry.uri.startsWith("file://") && entry.kind == MediaKind.IMAGE) {
            val source = File(Uri.parse(entry.uri).path ?: entry.path)
            return source.takeIf { it.exists() }
        }
        val cached = cacheFile(entry, targetPx)
        return cached.takeIf { it.exists() && it.length() > 0L }
    }

    /** 行内取封面：已缓存直接返回，否则等队列。 */
    suspend fun await(entry: MediaEntry, targetPx: Int): File? {
        if (!isGeneratable(entry)) return null
        // 本机图片不需要生成封面，原文件就是封面，别把它塞进队列空转。
        if (entry.uri.startsWith("file://") && entry.kind == MediaKind.IMAGE) {
            val source = File(Uri.parse(entry.uri).path ?: entry.path)
            return source.takeIf { it.exists() }
        }
        return queue.await(entry to targetPx)
    }

    fun isFailed(entry: MediaEntry, targetPx: Int): Boolean = queue.isFailed(entry to targetPx)

    /** 只有视频需要抽帧；本机图片直接给原文件，不入队。 */
    private fun isGeneratable(entry: MediaEntry): Boolean =
        (entry.kind == MediaKind.VIDEO || entry.kind == MediaKind.IMAGE) &&
            !(entry.uri.startsWith("file://") && entry.kind == MediaKind.IMAGE)

    private fun keyOf(entry: MediaEntry, targetPx: Int): String =
        CacheKeys.thumbnailName(entry.uri, entry.sizeBytes, targetPx)


    suspend fun load(entry: MediaEntry, targetPx: Int): File? = withContext(Dispatchers.IO) {
        if (entry.kind != MediaKind.VIDEO && entry.kind != MediaKind.IMAGE) {
            return@withContext null
        }
        if (entry.uri.startsWith("file://")) {
            val file = File(Uri.parse(entry.uri).path ?: entry.path)
            if (!file.exists()) return@withContext null
            if (entry.kind == MediaKind.IMAGE) return@withContext file
            val target = cacheFile(entry, targetPx)
            if (target.exists() && target.length() > 0L) return@withContext target
            return@withContext lockFor(target.name).withLock {
                if (target.exists() && target.length() > 0L) {
                    target
                } else {
                    val bitmap = extractFrame({ it.setDataSource(file.absolutePath) }, targetPx * 2, entry = entry)
                    if (bitmap != null && save(bitmap, target) && target.exists() && target.length() > 0L) {
                        afterWrite(target)
                        target
                    } else {
                        null
                    }
                }
            }
        }

        val parsed = SmbAccess.parse(entry.uri) ?: return@withContext null
        val target = cacheFile(entry, targetPx)
        if (target.exists() && target.length() > 0L) return@withContext target
        lockFor(target.name).withLock {
            if (target.exists() && target.length() > 0L) return@withLock target
            val generated = smbLock.withLock {
                try {
                    when (entry.kind) {
                        MediaKind.IMAGE -> {
                            val bytes = Smb2Access.readAll(
                                parsed.connection, parsed.share, parsed.path, MAX_IMAGE_BYTES
                            )
                            val bitmap = decodeSampled(bytes, targetPx * 2)
                            bitmap != null && save(bitmap, target)
                        }
                        MediaKind.VIDEO -> {
                            val handle = Smb2Access.open(
                                parsed.connection, parsed.share, parsed.path, lane = "thumb"
                            )
                            try {
                                val source = SmbMediaDataSource(handle)
                                // NAS 多半是机械盘：跳到 10% 时长抽帧意味着一次远程随机寻道。
                                // 取起始关键帧，顺序读，代价小得多。
                                val bitmap = extractFrame(
                                    { it.setDataSource(source) }, targetPx * 2, preferStart = true, entry = entry
                                )
                                bitmap != null && save(bitmap, target)
                            } finally {
                                handle.close()
                            }
                        }
                        else -> false
                    }
                } catch (t: kotlinx.coroutines.CancellationException) {
                    throw t
                } catch (t: Exception) {
                    Failures.log("Thumbnails·生成 SMB 封面 ${entry.name}", t)
                    false
                }
            }
            if (generated && target.exists() && target.length() > 0L) {
                afterWrite(target)
                target
            } else {
                null
            }
        }
    }

    /** 封面缓存占用（字节），供设置页展示。 */
    fun usage(): Long = dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    /** 清空本地封面缓存：只删应用缓存目录，NAS 与原图一律不碰。 */
    fun clear() {
        dir.listFiles()?.forEach { file ->
            if (!file.delete()) Failures.log("Thumbnails·删除缓存失败 ${file.name}")
        }
        bytesSinceTrim.set(0L)
        queue.reset()
    }

    private fun cacheFile(entry: MediaEntry, targetPx: Int): File =
        File(dir, keyOf(entry, targetPx) + ".jpg")

    private fun decodeSampled(bytes: ByteArray, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > maxPx) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return scale(bitmap, maxPx)
    }

    private fun extractFrame(
        setDataSource: (MediaMetadataRetriever) -> Unit,
        maxPx: Int,
        preferStart: Boolean = false,
        entry: MediaEntry? = null
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            setDataSource(retriever)
            if (entry != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val transfer = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)
                    ?.toIntOrNull()
                val detected = HdrRules.fromColorTransfer(transfer)
                if (detected.isHdr) {
                    HdrMetaCache.recordThumbnail(entry.uri, entry.sizeBytes, detected)
                }
            }
            val duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val atMs = when {
                preferStart -> 0L
                duration > 0L -> (duration / 10L).coerceAtLeast(500L)
                else -> 0L
            }
            val frame = retriever.getFrameAtTime(
                atMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: return null
            scale(frame, maxPx)
        } catch (t: Exception) {
            Failures.log("Thumbnails·抽帧", t)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scale(bitmap: Bitmap, maxPx: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxPx) return bitmap
        val ratio = maxPx.toFloat() / longest
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun save(bitmap: Bitmap, target: File): Boolean {
        val temp = File.createTempFile(target.name + ".", ".part", target.parentFile)
        return try {
            val ok = FileOutputStream(temp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 84, out)
            }
            if (!ok || temp.length() <= 0L) {
                runCatching { temp.delete() }
                return false
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            true
        } catch (t: Exception) {
            Failures.log("Thumbnails·写缓存", t)
            runCatching { temp.delete() }
            false
        } finally {
            runCatching { bitmap.recycle() }
        }
    }

    private fun afterWrite(target: File) {
        if (bytesSinceTrim.addAndGet(target.length()) < TRIM_TRIGGER_BYTES) return
        bytesSinceTrim.set(0L)
        trim()
    }

    private val trimLock = Any()

    private fun trim() = synchronized(trimLock) {
        val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= CACHE_LIMIT) break
            total -= file.length()
            file.delete()
        }
    }

    private fun max(a: Int, b: Int): Int = kotlin.math.max(a, b)

    private class SmbMediaDataSource(
        private val handle: Smb2Access.ReadHandle
    ) : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= handle.length) return -1
            val want = kotlin.math.min(size.toLong(), handle.length - position).toInt()
            if (want <= 0) return -1
            val read = handle.read(buffer, position, offset, want)
            return if (read <= 0) -1 else read
        }

        override fun getSize(): Long = handle.length

        override fun close() {
            handle.close()
        }
    }
}
