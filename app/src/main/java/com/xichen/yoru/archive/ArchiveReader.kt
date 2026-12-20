/*
 * Vendored from Mihon (https://github.com/mihonapp/mihon) core/archive module, main branch.
 * Copyright (C) Mihon contributors.
 * Modified for YORU: package renamed to com.xichen.yoru.archive; guarded empty mmap & idempotent close.
 * The unifile-based open helpers were dropped; see ArchiveOpen.kt for the
 * java.io.File / android.net.Uri / ParcelFileDescriptor bridge used by YORU.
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

import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {
    private val size = pfd.statSize
    private val address: Long
    private val closed = AtomicBoolean(false)

    init {
        if (size <= 0L) {
            throw IOException("压缩包为空或无法读取文件大小（size=$size）")
        }
        address = Os.mmap(0, size, OsConstants.PROT_READ, OsConstants.MAP_PRIVATE, pfd.fileDescriptor, 0)
    }

    fun <T> useEntries(block: (Sequence<ArchiveEntry>) -> T): T {
        if (closed.get()) throw IOException("ArchiveReader is closed")
        return ArchiveInputStream(address, size).use {
            block(generateSequence { it.getNextEntry() })
        }
    }

    fun getInputStream(entryName: String): InputStream? {
        if (closed.get()) throw IOException("ArchiveReader is closed")
        val archive = ArchiveInputStream(address, size)
        try {
            while (true) {
                val entry = archive.getNextEntry() ?: break
                if (entry.name == entryName) {
                    return archive
                }
            }
        } catch (t: Throwable) {
            archive.close()
            throw t
        }
        archive.close()
        return null
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            Os.munmap(address, size)
        }
    }
}