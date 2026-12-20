package com.xichen.yoru.data

import java.io.File

/**
 * 删除操作的安全边界校验，防止误删共享根目录、本机存储根目录或目录穿越路径。
 */
internal object DeleteSafety {

    /**
     * SMB 删除路径必须指向共享内的具体子项：
     * 拒绝空白、根路径（"/" / "\\"）、以及含 "." 或 ".." 段的路径。
     */
    fun isSafeSmbDeletePath(path: String): Boolean {
        val normalized = path.replace('\\', '/').trim()
        if (normalized.isEmpty()) return false
        val stripped = normalized.trim('/')
        if (stripped.isEmpty()) return false
        val segments = stripped.split('/')
        return segments.all { it.isNotEmpty() && it != "." && it != ".." }
    }

    /**
     * 本机删除目标的规范路径必须严格落在 [rootDir] 内部，不能等于或逃逸出根目录。
     */
    fun isSafeLocalDeleteTarget(rootDir: File, target: File): Boolean = runCatching {
        val rootCanonical = rootDir.canonicalPath.trimEnd(File.separatorChar)
        val targetCanonical = target.canonicalPath
        targetCanonical.length > rootCanonical.length &&
            targetCanonical.startsWith(rootCanonical + File.separator)
    }.getOrDefault(false)
}
