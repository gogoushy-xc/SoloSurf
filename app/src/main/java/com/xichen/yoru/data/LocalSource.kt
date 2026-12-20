package com.xichen.yoru.data

import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import com.xichen.yoru.Yoru
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.util.MediaTypes
import com.xichen.yoru.util.NaturalSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

class LocalSource : MediaSource {
    val rootPath: String get() = Environment.getExternalStorageDirectory().absolutePath

    override suspend fun list(path: String, includeSubtitles: Boolean): List<MediaEntry> = withContext(Dispatchers.IO) {
        val dirPath = path.ifBlank { rootPath }
        val dir = File(dirPath)
        if (!dir.exists()) throw SourceException(SourceErrorKind.NOT_FOUND, "这个文件夹不存在，可能已被移动或删除。")
        if (!dir.isDirectory) throw SourceException(SourceErrorKind.READ, "这不是一个文件夹。")
        val children = dir.listFiles()
            ?: throw SourceException(
                SourceErrorKind.PERMISSION,
                "无法读取这个文件夹。请确认独享已获得「所有文件访问」权限。"
            )
        children.asSequence()
            .filter { !it.name.startsWith(".") }
            .mapNotNull { file ->
                val isDir = file.isDirectory
                if (!isDir && !MediaTypes.isVisibleInBrowser(file.name, false)) {
                    if (!(includeSubtitles && MediaTypes.isSubtitle(file.name))) {
                        return@mapNotNull null
                    }
                }
                val kind = when {
                    isDir -> MediaKind.DIR
                    MediaTypes.isVideo(file.name) -> MediaKind.VIDEO
                    MediaTypes.isImage(file.name) -> MediaKind.IMAGE
                    MediaTypes.isSubtitle(file.name) -> MediaKind.SUBTITLE
                    else -> MediaKind.OTHER
                }
                MediaEntry(
                    name = file.name,
                    path = file.absolutePath,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else runCatching { file.length() }.getOrDefault(0L),
                    kind = kind,
                    uri = Uri.fromFile(file).toString(),
                    lastModifiedMs = runCatching { file.lastModified() }.getOrDefault(0L)
                )
            }
            .sortedWith(
                compareByDescending<MediaEntry> { it.isDirectory }
                    .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
            )
            .toList()
    }

    override fun uriFor(path: String): String =
        Uri.fromFile(File(path.ifBlank { rootPath })).toString()

    override suspend fun readBytes(uri: String): ByteArray = withContext(Dispatchers.IO) {
        val file = File(Uri.parse(uri).path ?: throw SourceException(SourceErrorKind.NOT_FOUND, "文件地址无效。"))
        if (!file.exists()) throw SourceException(SourceErrorKind.NOT_FOUND, "文件不存在。")
        file.readBytes()
    }


    override suspend fun delete(
        entries: List<MediaEntry>,
        onProgress: (DeleteProgress) -> Unit
    ): DeleteSummary = withContext(Dispatchers.IO) {
        var deleted = 0
        var failed = 0
        var firstError: String? = null
        val rootDir = File(rootPath)
        for (entry in entries) {
            currentCoroutineContext().ensureActive()
            val file = File(entry.path)
            if (!DeleteSafety.isSafeLocalDeleteTarget(rootDir, file)) {
                failed++
                if (firstError == null) firstError = "拒绝删除受保护或越界路径：${entry.name}"
                onProgress(DeleteProgress(entry.name, deleted, failed))
                continue
            }
            val ok = try {
                if (!file.exists()) {
                    // 悬空符号链接 exists() 返回 false，但 delete() 可以删掉链接本身。
                    file.delete() || !file.exists()
                } else {
                    val success = file.deleteRecursively()
                    if (success && !entry.isDirectory) {
                        // 让系统相册/媒体库知道文件已经不在了。
                        MediaScannerConnection.scanFile(
                            Yoru.context, arrayOf(file.absolutePath), null, null
                        )
                    }
                    success
                }
            } catch (t: Exception) {
                if (firstError == null) firstError = t.message ?: "无法删除 ${entry.name}"
                false
            }
            if (ok) {
                deleted++
            } else {
                failed++
                if (firstError == null) firstError = "无法删除 ${entry.name}"
            }
            onProgress(DeleteProgress(entry.name, deleted, failed))
        }
        DeleteSummary(deleted, failed, firstError)
    }
}
