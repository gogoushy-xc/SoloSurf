package com.xichen.yoru.data

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation
import com.hierynomus.msfscc.fileinformation.FileStandardInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import com.xichen.yoru.Yoru
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.SmbConnection
import com.xichen.yoru.util.Failures
import com.xichen.yoru.util.MediaTypes
import com.xichen.yoru.util.NaturalSort
import com.xichen.yoru.util.SmbAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * 文件浏览与读取走 smbj（SMB2/3）；jcifs 只保留给共享枚举这条 NetShareEnum 老路。
 *
 * 每个共享只保留一条 SMB 会话，浏览、播放、预取全部复用。
 * 极空间等 NAS 会限制同一账号的并发 SMB 会话数，按用途各开一条会被服务端踢掉，
 * 表现为拖动进度条后 “DiskShare has already been closed”。
 */
object Smb2Access {
    internal data class Holder(
        val client: SMBClient,
        val connection: Connection,
        val session: Session,
        val share: DiskShare,
        val ioLock: ReentrantLock,
        @Volatile var lastPath: String = ""
    )

    private val cache = ConcurrentHashMap<String, Holder>()
    private val connectLocks = ConcurrentHashMap<String, Any>()

    /**
     * 极空间等 NAS 会回收空闲 SMB 会话；播放器预读满后就停止读盘，几分钟后拖动会撞上已关闭的共享。
     * 定时对当前目录/文件做一次很小的 QUERY_INFO，让会话保活，避免每次拖动都重新握手。
     */
    private val keepAliveExecutor = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "yoru-smb-keepalive").apply { isDaemon = true }
    }

    init {
        keepAliveExecutor.scheduleWithFixedDelay({ keepAliveAll() }, 15, 20, TimeUnit.SECONDS)
    }

    private fun keepAliveAll() {
        cache.values.toSet().forEach { h ->
            if (!h.ioLock.tryLock()) return@forEach
            try {
                val path = h.lastPath
                if (path.isNotBlank()) {
                    h.share.getFileInformation(win(path), FileStandardInformation::class.java)
                }
            } catch (t: Exception) {
                Failures.log("Smb2Access·保活探测", t)
                if (isDead(t)) closeHolder(h)
            } finally {
                h.ioLock.unlock()
            }
        }
    }

    private fun key(conn: SmbConnection, share: String) =
        "${conn.id}|${conn.host}|${conn.username}|${conn.password}|$share"

    private fun holder(conn: SmbConnection, share: String): Holder {
        val cacheKey = key(conn, share)
        cache[cacheKey]?.let { return it }
        val keyLock = connectLocks.computeIfAbsent(cacheKey) { Any() }
        synchronized(keyLock) {
            cache[cacheKey]?.let { return it }
            val config = SmbConfig.builder()
                .withTimeout(20, TimeUnit.SECONDS)
                .withSoTimeout(35, TimeUnit.SECONDS)
                .build()
            val client = SMBClient(config)
            try {
                val host = SmbAddress.hostPart(conn.host)
                val port = SmbAddress.port(conn.host) ?: 445
                val connection = client.connect(host, port)
                val auth = if (conn.username.isBlank()) {
                    AuthenticationContext.guest()
                } else {
                    AuthenticationContext(conn.username, conn.password.toCharArray(), "")
                }
                val session = connection.authenticate(auth)
                val disk = session.connectShare(share) as? DiskShare
                    ?: throw SourceException(SourceErrorKind.NOT_FOUND, "这不是一个可浏览的共享文件夹。")
                val holder = Holder(client, connection, session, disk, ReentrantLock())
                cache[cacheKey] = holder
                android.util.Log.d("YORU-SMB2", "connected $host:$port share=$share")
                return holder
            } catch (e: SourceException) {
                runCatching { client.close() }
                throw e
            } catch (e: Exception) {
                runCatching { client.close() }
                throw mapError(e, "无法打开这个共享文件夹，请检查共享名与账号权限。")
            }
        }
    }

    fun list(
        conn: SmbConnection,
        share: String,
        path: String,
        includeSubtitles: Boolean
    ): List<MediaEntry> {
        val clean = path.trim('/')
        val rows = retry(conn, share) { h ->
            h.ioLock.lock()
            try {
                h.lastPath = clean
                h.share.list(win(clean))
            } finally {
                h.ioLock.unlock()
            }
        }
        try {
            return rows.asSequence()
                .mapNotNull { f -> toEntry(conn, share, clean, f, includeSubtitles) }
                .sortedWith(
                    compareByDescending<MediaEntry> { it.isDirectory }
                        .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
                )
                .toList()
        } catch (e: Exception) {
            throw mapError(e, "无法读取这个共享目录，请检查网络与权限。")
        }
    }

    private fun toEntry(
        conn: SmbConnection,
        share: String,
        parent: String,
        f: FileIdBothDirectoryInformation,
        includeSubtitles: Boolean
    ): MediaEntry? {
        val name = f.fileName
        if (name.isBlank() || name == "." || name == ".." || name.startsWith(".")) return null
        val isDir = (f.fileAttributes and FILE_ATTRIBUTE_DIRECTORY) != 0L
        if (!isDir && !MediaTypes.isVisibleInBrowser(name, false)) {
            if (!(includeSubtitles && MediaTypes.isSubtitle(name))) {
                return null
            }
        }
        val childPath = if (parent.isBlank()) name else "$parent/$name"
        val kind = when {
            isDir -> MediaKind.DIR
            MediaTypes.isVideo(name) -> MediaKind.VIDEO
            MediaTypes.isImage(name) -> MediaKind.IMAGE
            MediaTypes.isSubtitle(name) -> MediaKind.SUBTITLE
            else -> MediaKind.OTHER
        }
        return MediaEntry(
            name = name,
            path = childPath,
            isDirectory = isDir,
            sizeBytes = if (isDir) 0L else f.endOfFile,
            kind = kind,
            uri = SmbAccess.playableUri(conn, share, childPath),
            lastModifiedMs = runCatching { f.lastWriteTime.toEpochMillis() }.getOrDefault(0L)
        )
    }

    internal data class Child(
        val name: String,
        val path: String,
        val isDirectory: Boolean,
        val isReparsePoint: Boolean = false
    )

    /** 文件管理用的原始目录项：不过滤媒体类型，删除文件夹时需要看到全部内容。 */
    internal fun children(conn: SmbConnection, share: String, path: String): List<Child> {
        if (!DeleteSafety.isSafeSmbDeletePath(path)) {
            throw SourceException(SourceErrorKind.PERMISSION, "拒绝读取无效或根目录路径。")
        }
        val clean = path.trim('/')
        val rows = retry(conn, share) { h ->
            h.ioLock.lock()
            try {
                h.lastPath = clean
                h.share.list(win(clean))
            } finally {
                h.ioLock.unlock()
            }
        }
        return rows.mapNotNull { f ->
            val name = f.fileName
            if (name.isBlank() || name == "." || name == "..") {
                null
            } else {
                val isDir = (f.fileAttributes and FILE_ATTRIBUTE_DIRECTORY) != 0L
                val isReparse = (f.fileAttributes and FILE_ATTRIBUTE_REPARSE_POINT) != 0L
                val childPath = if (clean.isBlank()) name else "$clean/$name"
                Child(name, childPath, isDir, isReparse)
            }
        }
    }

    /** 删除单个文件或空目录；递归删除由调用方按 children 逐层推进。 */
    internal fun deletePath(
        conn: SmbConnection,
        share: String,
        path: String,
        isDirectory: Boolean
    ) {
        if (!DeleteSafety.isSafeSmbDeletePath(path)) {
            throw SourceException(SourceErrorKind.PERMISSION, "拒绝删除无效或根目录路径。")
        }
        retry(conn, share) { h ->
            h.ioLock.lock()
            try {
                if (isDirectory) {
                    h.share.rmdir(win(path), false)
                } else {
                    val file = h.share.openFile(
                        win(path),
                        setOf(AccessMask.DELETE),
                        setOf(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                        setOf(
                            SMB2ShareAccess.FILE_SHARE_READ,
                            SMB2ShareAccess.FILE_SHARE_WRITE,
                            SMB2ShareAccess.FILE_SHARE_DELETE
                        ),
                        SMB2CreateDisposition.FILE_OPEN,
                        setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
                    )
                    file.use { it.deleteOnClose() }
                }
                h.lastPath = ""
            } finally {
                h.ioLock.unlock()
            }
        }
    }

    internal data class ReadHandle(
        val file: File,
        val length: Long,
        internal val holder: Holder
    ) {
        private val lock = ReentrantLock()

        fun read(buffer: ByteArray, fileOffset: Long, offset: Int, count: Int): Int =
            lock.withLock { file.read(buffer, fileOffset, offset, count) }

        fun close() {
            lock.withLock { runCatching { file.close() } }
        }
    }

    internal fun open(conn: SmbConnection, share: String, path: String, lane: String = "media"): ReadHandle {
        // 预取只是锦上添花，失败时不能关闭正在给播放器供流的共享会话。
        return retry(conn, share, allowReconnect = lane != "prefetch") { h ->
            h.ioLock.lock()
            try {
                h.lastPath = path
                val file = h.share.openFile(
                    win(path),
                    setOf(AccessMask.GENERIC_READ),
                    setOf(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                    setOf(
                        SMB2ShareAccess.FILE_SHARE_READ,
                        SMB2ShareAccess.FILE_SHARE_WRITE,
                        SMB2ShareAccess.FILE_SHARE_DELETE
                    ),
                    SMB2CreateDisposition.FILE_OPEN,
                    setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
                )
                // getLength() 用 CREATE 响应里带回的文件信息，省一次 QUERY_INFO 往返。
                // 每次播放/预取/缩略图都要开文件，机械盘上这一趟往返同样要等磁头。
                val length = try {
                    runCatching { file.getLength() }.getOrElse {
                        h.share.getFileInformation(win(path), FileStandardInformation::class.java).endOfFile
                    }
                } catch (t: Throwable) {
                    runCatching { file.close() }
                    throw t
                }
                ReadHandle(file, length, h)
            } finally {
                h.ioLock.unlock()
            }
        }
    }

    private fun <T> retry(
        conn: SmbConnection,
        share: String,
        allowReconnect: Boolean = true,
        block: (Holder) -> T
    ): T {
        val first = holder(conn, share)
        return try {
            block(first)
        } catch (e: Exception) {
            if (!allowReconnect || !isDead(e)) throw e
            android.util.Log.w("YORU-SMB2", "connection died, reconnecting", e)
            closeHolder(first)
            block(holder(conn, share))
        }
    }

    internal fun isDead(e: Throwable): Boolean {
        // 播放器 seek 会中断正在进行的读；这是主动取消，不是连接坏了。
        if (generateSequence(e) { it.cause }.any { it is InterruptedException }) return false
        val text = generateSequence(e) { it.cause }.joinToString(" ") { it.message.orEmpty() }.lowercase()
        if (text.contains("interrupted")) return false
        return text.contains("diskshare has already been closed") ||
            text.contains("share has already been closed") ||
            text.contains("session has already been closed") ||
            text.contains("unable to deserialize") || text.contains("transportexception") ||
            text.contains("connection was closed") || text.contains("connection reset") ||
            text.contains("broken pipe")
    }

    /** 只关闭调用方实际用到的那条旧会话，避免误关其他线程刚建立的新会话。 */
    internal fun invalidate(handle: ReadHandle) {
        closeHolder(handle.holder)
    }

    private fun closeHolder(h: Holder) {
        val keys = cache.entries.filter { it.value === h }.map { it.key }
        keys.forEach { cacheKey ->
            if (cache.remove(cacheKey, h)) closeResources(h)
        }
    }

    private fun closeShareKey(cacheKey: String) {
        cache.remove(cacheKey)?.let(::closeResources)
    }

    private fun closeResources(h: Holder) {
        runCatching { h.share.close() }
        runCatching { h.session.close() }
        runCatching { h.connection.close() }
        runCatching { h.client.close() }
    }

    /** 整文件顺序读取，走 smbj 单会话；256KB 一块减少往返，超过上限直接放弃。 */
    internal fun readAll(
        conn: SmbConnection,
        share: String,
        path: String,
        maxBytes: Long
    ): ByteArray {
        val handle = open(conn, share, path, lane = "thumb")
        try {
            if (handle.length > maxBytes) {
                throw IOException("文件过大，跳过读取")
            }
            val out = ByteArrayOutputStream(handle.length.toInt().coerceAtMost(1 shl 20))
            val buffer = ByteArray(256 * 1024)
            var offset = 0L
            while (offset < handle.length) {
                val want = kotlin.math.min(buffer.size.toLong(), handle.length - offset).toInt()
                val read = handle.read(buffer, offset, 0, want)
                if (read <= 0) break
                out.write(buffer, 0, read)
                offset += read
            }
            return out.toByteArray()
        } finally {
            handle.close()
        }
    }

    /**
     * 整文件读取（漫画页、字幕、图片）。
     *
     * 走 smbj 那条共享会话，不再另开 jcifs 连接：一是极空间这类 NAS 对会话数有限制，
     * 二是共用 ioLock 后同一块盘上的请求是串行的，不会多个流同时把磁头拉来拉去。
     * 上限防止异常大的文件把内存一次吃光。
     */
    suspend fun readBytes(uri: String): ByteArray = withContext(Dispatchers.IO) {
        val target = SmbAccess.parse(uri)
            ?: throw SourceException(SourceErrorKind.NOT_FOUND, "文件地址无效。")
        var last: Exception? = null
        repeat(2) { attempt ->
            val currentHolder = cache[key(target.connection, target.share)]
            try {
                return@withContext readAll(
                    target.connection, target.share, target.path, MAX_READ_BYTES
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
                if (attempt == 0 && isDead(e)) {
                    // 只关本次实际使用的旧会话，避免误杀其他线程刚重建的健康会话。
                    if (currentHolder != null) closeHolder(currentHolder)
                } else {
                    throw mapError(e, "无法读取这个文件。")
                }
            }
        }
        throw mapError(last ?: IllegalStateException("SMB read failed"), "无法读取这个文件。")
    }

    fun invalidate(connectionId: String) {
        val keys = cache.keys.filter { it.startsWith("$connectionId|") }
        keys.forEach { closeShareKey(it) }
        connectLocks.keys.filter { it.startsWith("$connectionId|") }.forEach(connectLocks::remove)
    }

    private fun win(path: String): String = path.trim('/').replace('/', '\\')

    fun mapError(t: Throwable, fallback: String): SourceException {
        android.util.Log.w("YORU-SMB2", "SMB2 failure", t)
        val cause = generateSequence(t) { it.cause }.lastOrNull() ?: t
        val text = (t.message.orEmpty() + " " + cause.message.orEmpty()).lowercase()
        val kind = when {
            text.contains("logon_failure") || text.contains("logon failure") ||
                text.contains("authentication") || text.contains("status_logon_failure") ->
                SourceErrorKind.AUTH
            cause is UnknownHostException || text.contains("unknown host") ->
                SourceErrorKind.HOST
            cause is ConnectException || text.contains("connection refused") ->
                SourceErrorKind.CONNECT
            cause is SocketTimeoutException || text.contains("timeout") ||
                text.contains("timed out") -> SourceErrorKind.TIMEOUT
            text.contains("access_denied") || text.contains("access denied") ->
                SourceErrorKind.PERMISSION
            text.contains("bad_network_name") || text.contains("not_found") ||
                text.contains("not found") -> SourceErrorKind.NOT_FOUND
            else -> SourceErrorKind.UNKNOWN
        }
        val message = when (kind) {
            SourceErrorKind.AUTH -> "账号或密码不正确，请返回修改后重试。"
            SourceErrorKind.HOST -> "找不到这个地址，请检查 IP 或主机名。"
            SourceErrorKind.CONNECT -> "无法连接到 SMB 服务。请确认 NAS 已开启 SMB，地址和 445 端口都正确。"
            SourceErrorKind.TIMEOUT -> "连接超时。请确认手机与 NAS 在同一个局域网。"
            SourceErrorKind.PERMISSION -> "这个共享或目录没有访问权限，请检查账号权限。"
            SourceErrorKind.NOT_FOUND -> "找不到这个共享或目录，请检查名称。"
            else -> fallback
        }
        return SourceException(kind, message, t)
    }

    private const val FILE_ATTRIBUTE_DIRECTORY = 0x10L
    private const val FILE_ATTRIBUTE_REPARSE_POINT = 0x400L

    /** 整文件读的上限：漫画单页远小于这个数，异常大的文件宁可失败也别把内存撑爆。 */
    private const val MAX_READ_BYTES = 64L * 1024 * 1024
}
