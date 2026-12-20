package com.xichen.yoru.util

import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceRef

object ResumeRules {
    const val MIN_POSITION_MS = 5_000L
    const val RESUME_LIMIT = 0.95

    fun canResume(durationMs: Long, positionMs: Long): Boolean =
        durationMs > 0L && positionMs > MIN_POSITION_MS &&
            positionMs < (durationMs * RESUME_LIMIT).toLong()

    fun shouldPersist(previousPositionMs: Long, currentPositionMs: Long, minDeltaMs: Long): Boolean =
        currentPositionMs > 0L && kotlin.math.abs(currentPositionMs - previousPositionMs) >= minDeltaMs

    /**
     * 删除文件或文件夹后，哪些播放记录要一起清掉：命中被删条目本身、
     * 命中被删文件夹本身、或路径落在被删文件夹内。
     * 只比较同一个来源，避免本机路径与 NAS 同名路径互相误删。
     */
    fun shouldDropHistory(
        record: ResumeRecord,
        deletedUris: Set<String>,
        deletedFolders: Set<String>,
        source: SourceRef
    ): Boolean {
        if (record.mediaUri in deletedUris) return true
        if (record.source != source) return false
        val path = record.path.trimEnd('/')
        val normalizedFolders = deletedFolders.asSequence()
            .map { it.trimEnd('/') }
            .filter { it.isNotEmpty() }
            .toSet()
        if (path in normalizedFolders) return true
        return normalizedFolders.any { path.startsWith("$it/") }
    }

    fun pickResume(records: List<ResumeRecord>): ResumeRecord? =
        records.asSequence()
            .filter { it.isResumable }
            .maxByOrNull { it.timestamp }
}
