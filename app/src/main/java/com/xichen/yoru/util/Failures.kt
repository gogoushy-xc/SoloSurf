package com.xichen.yoru.util

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 兜底错误的统一出口。
 *
 * 缩略图、缓存、目录列表这些失败会随滚动反复触发：每条都打印会把 logcat 冲垮，
 * 全部吞掉又让线上问题无从排查。这里按 site 只打印第一条堆栈，之后只累计次数。
 * [log] 的 site 写成「文件·动作」，定位时不需要再猜。
 */
object Failures {
    private const val TAG = "YORU-FAIL"
    private const val REPEAT_LOG_EVERY = 200L

    private val counts = ConcurrentHashMap<String, AtomicLong>()

    fun log(site: String, e: Throwable? = null) {
        val times = counts.getOrPut(site) { AtomicLong() }.incrementAndGet()
        when {
            times == 1L && e != null -> Log.w(TAG, "$site（同类错误后续只计数，不再打印堆栈）", e)
            times == 1L -> Log.w(TAG, "$site（同类错误后续只计数）")
            times % REPEAT_LOG_EVERY == 0L -> Log.w(TAG, "$site 已累计 $times 次")
        }
    }
}
