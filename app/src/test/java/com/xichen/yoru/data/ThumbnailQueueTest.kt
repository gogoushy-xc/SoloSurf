package com.xichen.yoru.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 队列的规则：去重、上限、失败名单，以及最关键的一条——
 * 等待者走开不影响生成完成。这些以前只能靠"在真机上滚一屏试试"来验证。
 */
class ThumbnailQueueTest {

    private class Harness(val prefetchLimit: Int = 240, val workerCount: Int = 2) {
        val cache = java.util.concurrent.ConcurrentHashMap<String, String>()
        val started = java.util.concurrent.atomic.AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        var gated = false
        /** false = 生成成功并落盘；true = 模拟读取失败（不落盘）。 */
        var failing = false

        val queue = ThumbnailQueue<String, String>(
            keyOf = { it },
            cachedOf = { key -> cache[key] },
            generate = { item ->
                started.incrementAndGet()
                if (gated) gate.await()
                if (failing) null else "file:$item".also { cache[item] = it }
            },
            workerCount = workerCount,
            prefetchLimit = prefetchLimit
        )

        suspend fun awaitIdle() {
            withTimeout(5_000) {
                while (queue.pending() > 0) delay(10)
            }
        }
    }

    @Test
    fun `已缓存的条目不再排队`() {
        val h = Harness()
        h.cache["b.jpg"] = "cached"
        val added = h.queue.prefetch(listOf("a", "b.jpg", "c"))
        assertEquals(2, added)
    }

    @Test
    fun `预取有上限，不会把整个盘塞进队列`() {
        val h = Harness(prefetchLimit = 5)
        val added = h.queue.prefetch((1..100).map { "item$it" })
        assertEquals(5, added)
    }

    @Test
    fun `重复请求同一张只生成一次`() = runBlocking {
        val h = Harness()
        val a = async { h.queue.await("x") }
        val b = async { h.queue.await("x") }
        val c = async { h.queue.await("x") }
        assertEquals("file:x", a.await())
        assertEquals("file:x", b.await())
        assertEquals("file:x", c.await())
        assertEquals(1, h.started.get())
    }

    @Test
    fun `等待者被取消不影响生成完成`() = runBlocking {
        val h = Harness()
        h.gated = true
        val scope = CoroutineScope(Dispatchers.Default)
        val waiter = scope.launch { h.queue.await("slow") }
        // 等生成真正开始，然后让等待者走开（等价于列表行滚出可视区）
        withTimeout(2_000) { while (h.started.get() == 0) delay(10) }
        waiter.cancelAndJoin()
        assertEquals(1, h.queue.pending())
        h.gate.complete(Unit)
        h.awaitIdle()
        // 活儿做完了：再回来取，直接命中，不需要重跑
        val late = h.queue.await("slow")
        assertEquals("file:slow", late)
        assertEquals(1, h.started.get())
    }

    @Test
    fun `失败的条目进黑名单，不再反复重试`() = runBlocking {
        val h = Harness().apply { failing = true }
        assertNull(h.queue.await("broken"))
        assertTrue(h.queue.isFailed("broken"))
        assertNull(h.queue.await("broken"))
        assertEquals(1, h.started.get())
    }

    @Test
    fun `清空缓存后允许重新生成`() = runBlocking {
        val h = Harness().apply { failing = true }
        assertNull(h.queue.await("gone"))
        assertTrue(h.queue.isFailed("gone"))
        h.queue.reset()
        assertFalse(h.queue.isFailed("gone"))
        h.failing = false
        assertEquals("file:gone", h.queue.await("gone"))
    }

    @Test
    fun `reset 会叫醒还在等的人而不是让他们挂着`() = runBlocking {
        val h = Harness().apply { gated = true }
        val waiter = async { h.queue.await("stuck") }
        withTimeout(2_000) { while (h.started.get() == 0) delay(10) }
        h.queue.reset()
        assertNull(waiter.await())
    }
}
