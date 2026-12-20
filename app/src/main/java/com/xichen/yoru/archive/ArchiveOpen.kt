package com.xichen.yoru.archive

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * YORU 对 Mihon core/archive 的桥接层，替换原 UniFileExtensions.kt（去掉 unifile 依赖）。
 *
 * Mihon 原版经 UniFile → ContentResolver 拿 ParcelFileDescriptor；YORU 的压缩包要么是本机
 * java.io.File，要么是已整包下载到缓存的 File，直接 [ParcelFileDescriptor.open] 即可。
 * 另保留 Uri / Context 入口，供 SAF 或 content:// 场景复用。
 *
 * ArchiveReader 构造时即完成 mmap（MAP_PRIVATE），映射在 fd 关闭后仍有效，
 * 因此这里用 use 在构造后立即关闭 pfd，不泄露文件描述符。
 */
object ArchiveOpen {

    /** 本机文件 → ArchiveReader（mmap 整包）。调用方负责 close。 */
    fun reader(file: File): ArchiveReader =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { ArchiveReader(it) }

    /** 本机文件 → EpubReader。调用方负责 close。 */
    fun epub(file: File): EpubReader {
        val archive = reader(file)
        return try {
            EpubReader(archive)
        } catch (t: Throwable) {
            runCatching { archive.close() }
            throw t
        }
    }

    /** content:// 或 file:// Uri → ArchiveReader。调用方负责 close。 */
    fun reader(context: Context, uri: Uri): ArchiveReader {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: error("无法打开文件描述符：$uri")
        return pfd.use { ArchiveReader(it) }
    }

    /** content:// 或 file:// Uri → EpubReader。调用方负责 close。 */
    fun epub(context: Context, uri: Uri): EpubReader {
        val archive = reader(context, uri)
        return try {
            EpubReader(archive)
        } catch (t: Throwable) {
            runCatching { archive.close() }
            throw t
        }
    }
}

/** 便捷扩展：本机 File 直接开 ArchiveReader。 */
fun File.archiveReader(): ArchiveReader = ArchiveOpen.reader(this)

/** 便捷扩展：本机 File 直接开 EpubReader。 */
fun File.epubReader(): EpubReader = ArchiveOpen.epub(this)