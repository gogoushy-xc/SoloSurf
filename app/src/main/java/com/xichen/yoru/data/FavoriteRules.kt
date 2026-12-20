package com.xichen.yoru.data

import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType

/**
 * 一条文件夹收藏：只存来源引用与路径，不存密码、不存目录内容。
 * [id] 是去重键，[label] / [sourceLabel] / [displayPath] 是展示快照，重启后仍可渲染。
 */
data class FavoriteFolder(
    val id: String = "",
    val sourceType: SourceType = SourceType.LOCAL,
    val connectionId: String? = null,
    val shareName: String? = null,
    val path: String = "",
    val label: String = "",
    val sourceLabel: String = "",
    val displayPath: String = "",
    val addedAt: Long = 0L
) {
    val source: SourceRef get() = SourceRef(sourceType, connectionId, shareName)
}

/** 收藏的纯规则：不依赖 Android，便于 JVM 单测锁住去重、命名与失效边界。 */
object FavoriteRules {
    const val LIMIT = 80

    /** 与 BrowsePrefs / BrowseCache 相同的复合键惯例：来源 + 路径才算同一目录。 */
    fun key(source: SourceRef, path: String): String =
        "${source.type}|${source.connectionId}|${source.shareName}|$path"

    /** 列表里可识别的文件夹名；根目录退回来源名。 */
    fun folderName(source: SourceRef, path: String): String {
        val name = path.trim('/').substringAfterLast('/', "")
        if (name.isNotBlank()) return name
        return if (source.type == SourceType.LOCAL) {
            "内部存储"
        } else {
            source.shareName?.takeIf { it.isNotBlank() } ?: "NAS 根目录"
        }
    }

    fun sourceLabel(source: SourceRef, connectionName: String?): String = when (source.type) {
        SourceType.LOCAL -> "本机"
        SourceType.SMB -> if (connectionName.isNullOrBlank()) "NAS" else "NAS · $connectionName"
    }

    /** 重复收藏合并为一条；按添加时间倒序，超出上限裁掉最旧。 */
    fun merge(
        current: List<FavoriteFolder>,
        incoming: FavoriteFolder,
        limit: Int = LIMIT
    ): List<FavoriteFolder> {
        val next = current.filterNot { it.id == incoming.id }.toMutableList()
        next.add(incoming)
        return next.sortedByDescending { it.addedAt }.take(limit.coerceAtLeast(1))
    }

    fun markInvalid(current: Set<String>, id: String): Set<String> =
        if (id.isBlank()) current else current + id

    fun clearInvalid(current: Set<String>, id: String): Set<String> = current - id
}
