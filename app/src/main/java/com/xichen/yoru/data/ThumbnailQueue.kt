package com.xichen.yoru.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 封面生成队列。
 *
 * 存在的理由只有一个：生成不能因为"这一行滚出屏幕"而白跑。
 * 以前每张封面挂在列表行的 produceState 上，协程随组合取消，NAS 上十几秒一次的
 * 读取被丢弃，大目录永远凑不齐。队列把"等待"和"干活"分开：调用方可以走开，
 * 活儿照做完并落盘。
 *
 * 这里不依赖 Android，便于把 dedup、上限、失败名单这些规则跑在单测里。
 */
class ThumbnailQueue<K, V>(
    private val keyOf: (K) -> String,
    private val cachedOf: (String) -> V?,
    private val generate: suspend (K) -> V?,
    private val workerCount: Int = 2,
    // 一次进目录只排队首屏量级的封面。机械盘上为每个视频跳到 10% 处抽帧是物理寻道，
    // 240 条会把磁头来回甩；滚到后面的行会按需入队，不会缺封面，只是不再提前搬。
    private val prefetchLimit: Int = 32,
    private val failedLimit: Int = 512,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val requests = ConcurrentLinkedQueue<Pair<String, K>>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<V?>>()
    private val failed = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    private val running = AtomicInteger()
    private val generation = AtomicLong()

    /** 排队一批，返回实际入队数量；已缓存 / 已在队 / 已失败的都跳过。 */
    fun prefetch(items: List<K>): Int {
        var added = 0
        for (item in items) {
            if (added >= prefetchLimit) break
            val key = keyOf(item)
            if (cachedOf(key) != null || failed.contains(key)) continue
            if (inFlight.putIfAbsent(key, CompletableDeferred()) != null) continue
            requests.add(key to item)
            added++
        }
        if (added > 0) ensureWorkers()
        return added
    }

    /**
     * 取一张封面：已缓存直接返回，否则排队并挂起。
     * 调用方协程被取消只是不再等，队列仍会把这张做完。
     */
    suspend fun await(item: K): V? {
        val key = keyOf(item)
        cachedOf(key)?.let { return it }
        if (failed.contains(key)) return null
        // putIfAbsent 而不是 getOrPut：并发进入同一张封面时只能有一个赢家去排队。
        val mine = CompletableDeferred<V?>()
        val existing = inFlight.putIfAbsent(key, mine)
        if (existing == null) {
            requests.add(key to item)
            ensureWorkers()
            return mine.await()
        }
        return existing.await()
    }

    fun isFailed(item: K): Boolean = failed.contains(keyOf(item))

    /** 正在排队或生成的数量，用于测试与诊断。 */
    fun pending(): Int = inFlight.size

    /** 清空队列与失败名单（缓存被清掉后要允许重新生成）。 */
    fun reset() {
        generation.incrementAndGet()
        requests.clear()
        inFlight.values.forEach { it.complete(null) }
        inFlight.clear()
        failed.clear()
    }

    private fun ensureWorkers() {
        while (running.get() < workerCount) {
            if (running.incrementAndGet() > workerCount) {
                running.decrementAndGet()
                return
            }
            scope.launch {
                try {
                    drain()
                } finally {
                    running.decrementAndGet()
                    // 兜底唤醒：若退出窗口内有新任务入队，重新拉起 worker，防止任务滞留。
                    if (!requests.isEmpty()) ensureWorkers()
                }
            }
        }
    }

    private suspend fun drain() {
        while (true) {
            val (key, item) = requests.poll() ?: return
            val gen = generation.get()
            val value = try {
                generate(item)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val deferred = inFlight.remove(key)
            if (value == null && generation.get() == gen) markFailed(key)
            deferred?.complete(value)
        }
    }

    private fun markFailed(key: String) {
        synchronized(failed) {
            failed.add(key)
            if (failed.size > failedLimit) {
                val iterator = failed.iterator()
                if (iterator.hasNext()) {
                    iterator.next()
                    iterator.remove()
                }
            }
        }
    }
}
