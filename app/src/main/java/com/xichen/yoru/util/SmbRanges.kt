package com.xichen.yoru.util

/**
 * SMB 预取区间规则。纯函数，可 JVM 单测。
 *
 * 机械盘怕来回寻道，所以只从落点往后读，绝不回头；
 * 已经有本地缓存的区间由 Media3 的 CacheDataSource 命中，不会再发 READ。
 */
object SmbRanges {

    data class Range(val start: Long, val end: Long) {
        val length: Long get() = end - start
    }

    /**
     * 按时间点估算字节落点，给出顺序向后的预取区间。
     * 参数无效或区间不足 1 字节时返回 null，调用方直接跳过。
     */
    fun forwardRange(
        positionMs: Long,
        durationMs: Long,
        sizeBytes: Long,
        aheadBytes: Long
    ): Range? {
        if (durationMs <= 0L || positionMs < 0L || sizeBytes <= 0L || aheadBytes <= 0L) return null
        val byte = (positionMs.toDouble() / durationMs * sizeBytes).toLong()
            .coerceIn(0L, sizeBytes)
        val end = if (aheadBytes >= sizeBytes - byte) sizeBytes else byte + aheadBytes
        if (end <= byte) return null
        return Range(byte, end)
    }
}
