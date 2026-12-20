package com.xichen.yoru.player

import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.xichen.yoru.Yoru
import com.xichen.yoru.util.Failures
import com.xichen.yoru.util.SmbRanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * NAS 片源的本地流缓存。
 *
 * SMB 的随机读延迟远高于本地文件；拖动进度条时先把目标附近的一小段预取到磁盘，
 * 松手后再 seek 就能直接命中缓存，不必等 NAS 重新开文件、重新发读请求。
 * 缓存只存 yoru-smb:// 的媒体，放在应用私有 cache 目录，按 LRU 限制 1GB。
 */
@OptIn(UnstableApi::class)
object SmbMediaCache {
    private const val MAX_BYTES = 1024L * 1024 * 1024
    private const val PREFETCH_AHEAD_BYTES = 8L * 1024 * 1024
    private const val PREFETCH_MIN_BYTES = 2L * 1024 * 1024
    private const val PREFETCH_THROTTLE_MS = 150L
    private const val PREFETCH_DEBOUNCE_MS = 120L
    private const val PREFETCH_AFTER_SEEK_MS = 350L
    /** 预取读块从 64KB 提到 512KB：机械盘每少一次往返就少一次寻道等待。 */
    private const val PREFETCH_BUFFER_BYTES = 512 * 1024

    @Volatile
    private var cache: SimpleCache? = null

    private fun cacheOrNull(): SimpleCache? {
        cache?.let { return it }
        synchronized(this) {
            cache?.let { return it }
            val created = runCatching {
                SimpleCache(
                    File(Yoru.context.cacheDir, "smb-stream"),
                    LeastRecentlyUsedCacheEvictor(MAX_BYTES),
                    StandaloneDatabaseProvider(Yoru.context)
                )
            }.getOrNull() ?: return null
            cache = created
            return created
        }
    }

    fun warmUp() {
        cacheOrNull()
    }

    /** 流缓存占用（字节）；未初始化 SimpleCache 时直接统计目录大小，不额外创建实例。 */
    fun usage(): Long {
        val store = synchronized(this) { cache }
        if (store != null) return store.cacheSpace
        val dir = File(Yoru.context.cacheDir, "smb-stream")
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /**
     * 清空流缓存。
     *
     * 单例 ExoPlayer 始终持有同一个 SimpleCache 引用，不能在这里 release() 否则下次播 SMB 会崩溃。
     * 改为停预取后通过 SimpleCache.removeResource 逐项移除已缓存条目；若播放器正占用某些分段，
     * 它们会保留在 cache 中并返回 false，由设置页如实提示。
     */
    fun clear(): Boolean {
        cancel()
        val store = synchronized(this) { cache }
        if (store == null) return deleteFiles()
        val keys = runCatching { store.keys.toList() }.getOrElse {
            Failures.log("SmbMediaCache·读取缓存键失败", it)
            return false
        }
        var allCleared = true
        for (key in keys) {
            val ok = runCatching { store.removeResource(key) }.isSuccess
            if (!ok) {
                allCleared = false
                Failures.log("SmbMediaCache·移除缓存条目失败")
            }
        }
        val remaining = runCatching { store.keys.isEmpty() }.getOrDefault(false)
        return allCleared && remaining
    }

    private fun deleteFiles(): Boolean {
        val dir = File(Yoru.context.cacheDir, "smb-stream")
        if (!dir.exists()) return true
        var allGone = true
        dir.listFiles()?.forEach { file ->
            if (!file.deleteRecursively()) {
                allGone = false
                Failures.log("SmbMediaCache·删除缓存文件失败 ${file.name}")
            }
        }
        return allGone
    }

    fun playbackFactory(): DataSource.Factory {
        val store = cacheOrNull() ?: return SmbDataSource.Factory("media")
        return CacheDataSource.Factory()
            .setCache(store)
            .setUpstreamDataSourceFactory(SmbDataSource.Factory("media"))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private fun prefetchFactory(store: SimpleCache): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(store)
            .setUpstreamDataSourceFactory(SmbDataSource.Factory("prefetch"))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var job: Job? = null
    private var writer: CacheWriter? = null
    private var lastKey: String? = null
    private var lastRequestAt = 0L

    /**
     * 根据时间点估算文件里的字节位置，从落点起顺序往后预取，不往回读。
     *
     * 机械盘上"来回擦进度条"最伤：每次都从目标前一截开始读会让磁头反复倒退。
     * 改成只向后读，配合本地 LRU，重复擦过的区间直接命中缓存。
     * [immediate] 用于松手落点，跳过防抖立刻开始。
     */
    fun request(
        uri: String,
        positionMs: Long,
        durationMs: Long,
        sizeBytes: Long,
        immediate: Boolean = false
    ) {
        if (!uri.startsWith("yoru-smb://")) return
        val span = if (immediate) PREFETCH_AHEAD_BYTES / 2 else PREFETCH_AHEAD_BYTES
        val range = SmbRanges.forwardRange(positionMs, durationMs, sizeBytes, span) ?: return
        if (range.length < PREFETCH_MIN_BYTES) return
        val (start, end) = range
        val key = "$uri|$start|$end"
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            if (key == lastKey) return
            if (!immediate && now - lastRequestAt < PREFETCH_THROTTLE_MS) return
            lastRequestAt = now
            lastKey = key
            cancelWriterAsync(writer)
            writer = null
            job?.cancel()
            job = scope.launch {
                delay(if (immediate) PREFETCH_AFTER_SEEK_MS else PREFETCH_DEBOUNCE_MS)
                val store = cacheOrNull() ?: return@launch
                val downstream = runCatching { prefetchFactory(store).createDataSourceForDownloading() }
                    .getOrNull() ?: return@launch
                val spec = DataSpec.Builder()
                    .setUri(Uri.parse(uri))
                    .setPosition(start)
                    .setLength(end - start)
                    .build()
                val task = CacheWriter(
                    downstream,
                    spec,
                    ByteArray(PREFETCH_BUFFER_BYTES),
                    null
                )
                val attached = synchronized(lock) {
                    if (!isActive || job !== coroutineContext[Job]) {
                        false
                    } else {
                        writer = task
                        true
                    }
                }
                if (!attached) return@launch
                runCatching { task.cache() }
                synchronized(lock) {
                    if (writer === task) writer = null
                }
            }
        }
    }

    fun cancel() {
        val pending: CacheWriter?
        synchronized(lock) {
            job?.cancel()
            job = null
            pending = writer
            writer = null
            lastKey = null
        }
        cancelWriterAsync(pending)
    }

    /** CacheWriter.cancel() 可能等在途的 SMB 读，不能放在主线程。 */
    private fun cancelWriterAsync(target: CacheWriter?) {
        if (target == null) return
        scope.launch { runCatching { target.cancel() } }
    }
}
