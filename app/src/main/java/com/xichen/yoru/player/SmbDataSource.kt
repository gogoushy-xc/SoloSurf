package com.xichen.yoru.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.xichen.yoru.data.SmbAccess
import com.xichen.yoru.data.SourceErrorKind
import com.xichen.yoru.data.SourceException
import java.io.IOException
import java.io.InputStream

/**
 * 让 Media3 直接读 SMB 文件流，避免把整部影片先下载到本地。
 * URI 形如 yoru-smb://<connectionId>/<share>/<path>，凭据从本机连接库解析。
 */
@UnstableApi
class SmbDataSource(private val lane: String = "media") : BaseDataSource(true) {
    private var uri: Uri? = null
    private var handle: com.xichen.yoru.data.Smb2Access.ReadHandle? = null
    private var offset: Long = 0L
    private var remaining: Long = C.LENGTH_UNSET.toLong()
    private val readAhead = ByteArray(READ_AHEAD_BYTES)
    private var readAheadLength = 0
    private var readAheadPos = 0
    private var transferOpen = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val target = SmbAccess.parse(dataSpec.uri.toString())
            ?: throw IOException("SMB 地址无效")
        try {
            val opened = com.xichen.yoru.data.Smb2Access.open(
                target.connection, target.share, target.path, lane
            )
            offset = dataSpec.position
            if (opened.length >= 0L && offset > opened.length) {
                opened.close()
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            handle = opened
            remaining = when {
                dataSpec.length != C.LENGTH_UNSET.toLong() && opened.length >= 0L ->
                    minOf(dataSpec.length, (opened.length - offset).coerceAtLeast(0L))
                dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                opened.length >= 0L -> (opened.length - offset).coerceAtLeast(0L)
                else -> C.LENGTH_UNSET.toLong()
            }
            readAheadLength = 0
            readAheadPos = 0
            transferStarted(dataSpec)
            transferOpen = true
            return remaining
        } catch (e: DataSourceException) {
            throw e
        } catch (e: Exception) {
            val mapped = com.xichen.yoru.data.Smb2Access.mapError(e, "无法打开 NAS 上的这个文件。")
            throw IOException(mapped.message, mapped)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        var h = handle ?: return C.RESULT_END_OF_INPUT
        var attempt = 0
        while (true) {
            try {
                if (readAheadLength == readAheadPos && !fill(h)) return C.RESULT_END_OF_INPUT
                val count = minOf(length, readAheadLength - readAheadPos)
                System.arraycopy(readAhead, readAheadPos, buffer, offset, count)
                readAheadPos += count
                this.offset += count
                if (remaining != C.LENGTH_UNSET.toLong()) remaining -= count
                bytesTransferred(count)
                return count
            } catch (e: Exception) {
                if (isPrefetch || isCancellation(e) || attempt >= MAX_READ_RETRIES) {
                    throw asIOException(e)
                }
                attempt++
                android.util.Log.w("YORU-SMB2", "read failed at ${this.offset}, reopen (${attempt})", e)
                runCatching { h.close() }
                if (com.xichen.yoru.data.Smb2Access.isDead(e)) {
                    com.xichen.yoru.data.Smb2Access.invalidate(h)
                }
                readAheadLength = 0
                readAheadPos = 0
                val target = uri?.let { SmbAccess.parse(it.toString()) }
                    ?: throw asIOException(e)
                h = try {
                    com.xichen.yoru.data.Smb2Access.open(
                        target.connection, target.share, target.path, lane
                    )
                } catch (reopen: Exception) {
                    throw asIOException(reopen)
                }
                handle = h
            }
        }
    }

    private val isPrefetch: Boolean
        get() = lane == "prefetch"

    private fun isCancellation(e: Throwable): Boolean =
        generateSequence(e) { it.cause }.any { it is InterruptedException }

    private fun asIOException(e: Throwable): IOException {
        if (isCancellation(e)) return IOException("SMB read cancelled", e)
        if (e is IOException) return e
        return IOException(com.xichen.yoru.data.Smb2Access.mapError(e, "读取 NAS 文件失败。").message, e)
    }

    /**
     * 一次向 NAS 多取一块，抵消 SMB 每次 READ 的网络往返。
     * Media3 每次只读 64 KB，直接转发会让高码率片源在 Wi-Fi 上频繁等包。
     */
    private fun fill(h: com.xichen.yoru.data.Smb2Access.ReadHandle): Boolean {
        val want = if (remaining == C.LENGTH_UNSET.toLong()) {
            READ_AHEAD_BYTES
        } else {
            minOf(remaining, READ_AHEAD_BYTES.toLong()).toInt()
        }
        if (want <= 0) return false
        var total = 0
        while (total < want) {
            val count = h.read(readAhead, this.offset + total, total, want - total)
            if (count <= 0) break
            total += count
        }
        readAheadLength = total
        readAheadPos = 0
        return total > 0
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        try {
            handle?.close()
        } finally {
            handle = null
            readAheadLength = 0
            readAheadPos = 0
            if (transferOpen) {
                transferOpen = false
                transferEnded()
            }
        }
    }

    class Factory(private val lane: String = "media") : DataSource.Factory {
        override fun createDataSource(): DataSource = SmbDataSource(lane)
    }

    companion object {
        private const val READ_AHEAD_BYTES = 1024 * 1024
        private const val MAX_READ_RETRIES = 2

        fun checkTarget(uri: String) {
            if (SmbAccess.parse(uri) == null) {
                throw SourceException(SourceErrorKind.NOT_FOUND, "连接信息已不存在，请重新连接 NAS。")
            }
        }
    }
}
