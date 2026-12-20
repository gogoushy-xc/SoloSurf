package com.xichen.yoru.model

enum class SourceType { LOCAL, SMB }

enum class MediaKind { DIR, VIDEO, IMAGE, SUBTITLE, OTHER }

/** 一个来源：本机，或某台 NAS 上的一个共享。 */
data class SourceRef(
    val type: SourceType,
    val connectionId: String? = null,
    val shareName: String? = null
)

/**
 * 浏览列表里的一行。
 *
 * [uri] 是播放 / 看图用的稳定地址：本机为 file://，SMB 为 yoru-smb://...，
 * 其中不携带任何明文密码。
 */
data class MediaEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val kind: MediaKind,
    val uri: String,
    val lastModifiedMs: Long = 0L
)

data class SmbConnection(
    val id: String,
    val name: String,
    val host: String,
    val username: String,
    val password: String,
    val shareName: String? = null
) {
    val displayName: String get() = name.ifBlank { host }
    val hasShare: Boolean get() = !shareName.isNullOrBlank()
}

data class ResumeRecord(
    val mediaUri: String,
    val fileName: String,
    val positionMs: Long,
    val durationMs: Long,
    val sourceType: SourceType,
    val connectionId: String?,
    val shareName: String?,
    val path: String,
    val timestamp: Long,
    val mediaType: String = "video"
) {
    val source: SourceRef
        get() = SourceRef(sourceType, connectionId, shareName)

    val isResumable: Boolean
        get() = mediaType == "video" &&
            durationMs > 0L &&
            positionMs > 5_000L &&
            positionMs < (durationMs * 0.95).toLong()
}

/** 播放页要的上下文：同目录列表 + 当前下标。 */
data class PlaylistContext(
    val source: SourceRef,
    val dirPath: String,
    val items: List<MediaEntry>,
    val index: Int
)
