/*
 * Vendored from Mihon (https://github.com/mihonapp/mihon) core/archive module, main branch.
 * Copyright (C) Mihon contributors.
 * Modified for YORU: package renamed to com.xichen.yoru.archive; fixed read(b, off, len) slice offset & locking.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.xichen.yoru.archive

import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import kotlin.concurrent.Volatile
import com.xichen.yoru.archive.ArchiveEntry as YoruArchiveEntry

internal class ArchiveInputStream(buffer: Long, size: Long) : InputStream() {
    private val lock = Any()

    @Volatile
    private var isClosed = false

    private val archive = Archive.readNew()

    init {
        try {
            Archive.setCharset(archive, Charsets.UTF_8.name().toByteArray())
            Archive.readSupportFilterAll(archive)
            Archive.readSupportFormatAll(archive)
            Archive.readOpenMemoryUnsafe(archive, buffer, size)
        } catch (t: Throwable) {
            close()
            throw t
        }
    }

    private val oneByteBuffer = ByteBuffer.allocateDirect(1)

    override fun read(): Int = synchronized(lock) {
        if (isClosed) throw IOException("ArchiveInputStream is closed")
        readLocked(oneByteBuffer)
        if (oneByteBuffer.hasRemaining()) oneByteBuffer.get().toUByte().toInt() else -1
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (off < 0 || len < 0 || len > b.size - off) {
            throw IndexOutOfBoundsException("off=$off, len=$len, size=${b.size}")
        }
        if (len == 0) return 0
        synchronized(lock) {
            if (isClosed) throw IOException("ArchiveInputStream is closed")
            // 使用 slice() 把写入窗口严格限制在 b[off..off+len)，防止 clear() 抹掉偏移量。
            val buffer = ByteBuffer.wrap(b, off, len).slice()
            readLocked(buffer)
            return if (buffer.hasRemaining()) buffer.remaining() else -1
        }
    }

    private fun readLocked(buffer: ByteBuffer) {
        buffer.clear()
        Archive.readData(archive, buffer)
        buffer.flip()
    }

    override fun close() {
        synchronized(lock) {
            if (isClosed) return
            isClosed = true
            Archive.readFree(archive)
        }
    }

    fun getNextEntry(): YoruArchiveEntry? = synchronized(lock) {
        if (isClosed) throw IOException("ArchiveInputStream is closed")
        Archive.readNextHeader(archive).takeUnless { it == 0L }?.let { entry ->
            val name = ArchiveEntry.pathnameUtf8(entry) ?: ArchiveEntry.pathname(entry)?.decodeToString() ?: return null
            val isFile = ArchiveEntry.filetype(entry) == ArchiveEntry.AE_IFREG
            YoruArchiveEntry(name, isFile)
        }
    }
}