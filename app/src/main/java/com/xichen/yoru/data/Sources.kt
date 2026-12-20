package com.xichen.yoru.data

import com.xichen.yoru.Yoru
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType

object Sources {
    fun forRef(ref: SourceRef): MediaSource = when (ref.type) {
        SourceType.LOCAL -> LocalSource()
        SourceType.SMB -> {
            val connection = ref.connectionId?.let { Yoru.connections.get(it) }
                ?: throw SourceException(SourceErrorKind.NOT_FOUND, "连接信息已不存在，请重新连接 NAS。")
            val effective = if (!ref.shareName.isNullOrBlank() && ref.shareName != connection.shareName) {
                connection.copy(shareName = ref.shareName)
            } else {
                connection
            }
            SmbSource(effective)
        }
    }

    fun parentOf(ref: SourceRef, path: String): String {
        if (path.isBlank()) return ""
        if (ref.type == SourceType.LOCAL) {
            val root = LocalSource().rootPath
            if (path == root) return ""
            val parent = path.substringBeforeLast('/', "")
            return if (parent == root || parent.length < root.length) "" else parent
        }
        return path.trim('/').substringBeforeLast('/', "")
    }

    fun displayPath(ref: SourceRef, path: String): String {
        if (path.isBlank()) {
            return if (ref.type == SourceType.LOCAL) "内部存储" else "/"
        }
        return if (ref.type == SourceType.LOCAL) {
            "内部存储" + path.removePrefix(LocalSource().rootPath)
        } else {
            "/" + path.trim('/')
        }
    }

    fun isRoot(ref: SourceRef, path: String): Boolean {
        if (path.isBlank()) return true
        return ref.type == SourceType.LOCAL && path.trimEnd('/') == LocalSource().rootPath
    }
}
