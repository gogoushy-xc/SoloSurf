package com.xichen.yoru.data

import com.xichen.yoru.model.MediaEntry

enum class SourceErrorKind { PERMISSION, AUTH, CONNECT, HOST, TIMEOUT, NOT_FOUND, READ, UNKNOWN }

class SourceException(
    val kind: SourceErrorKind,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/** 删除过程中给界面用的轻量进度，不做总数预估，避免大目录先扫一遍。 */
data class DeleteProgress(
    val currentName: String,
    val deleted: Int,
    val failed: Int
)

/** 删除结果 → 一句用户能看懂的话。取消、硬失败、部分失败、全成功四种口径。 */
fun deleteResultMessage(
    cancelled: Boolean,
    cancelledDeleted: Int,
    failure: String?,
    summary: DeleteSummary?
): String = when {
    cancelled -> "已取消，删除了 $cancelledDeleted 项"
    failure != null -> "删除失败：$failure"
    (summary?.failed ?: 0) > 0 -> "已删除 ${summary?.deleted ?: 0} 项，${summary?.failed ?: 0} 项失败"
    else -> "已删除 ${summary?.deleted ?: 0} 项"
}

data class DeleteSummary(
    val deleted: Int,
    val failed: Int,
    val firstError: String? = null
)

interface MediaSource {
    suspend fun list(path: String, includeSubtitles: Boolean = false): List<MediaEntry>
    fun uriFor(path: String): String
    suspend fun readBytes(uri: String): ByteArray

    /** 删除选中的文件/文件夹；文件夹递归删除，单个条目失败不阻断其余条目。 */
    suspend fun delete(
        entries: List<MediaEntry>,
        onProgress: (DeleteProgress) -> Unit = {}
    ): DeleteSummary
}
