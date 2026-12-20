package com.xichen.yoru.data

import android.net.Uri
import com.xichen.yoru.Yoru
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.SmbConnection
import com.xichen.yoru.util.MediaTypes
import com.xichen.yoru.util.NaturalSort
import jcifs.CIFSContext
import jcifs.SmbConstants
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbException
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URLEncoder
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap

data class SmbTarget(val connection: SmbConnection, val share: String, val path: String)

object SmbAccess {
    private val contexts = ConcurrentHashMap<String, CIFSContext>()

    fun contextFor(conn: SmbConnection): CIFSContext {
        val key = listOf(conn.id, conn.host, conn.username, conn.password).joinToString("|")
        return contexts.getOrPut(key) {
            val props = Properties().apply {
                setProperty("jcifs.smb.client.enableSMB2", "true")
                setProperty("jcifs.smb.client.minVersion", "SMB202")
                setProperty("jcifs.smb.client.maxVersion", "SMB311")
                setProperty("jcifs.smb.client.connTimeout", "20000")
                setProperty("jcifs.smb.client.soTimeout", "35000")
                setProperty("jcifs.smb.client.responseTimeout", "30000")
                setProperty("jcifs.smb.client.dfs.disabled", "false")
            }
            val base = BaseContext(PropertyConfiguration(props))
            if (conn.username.isBlank()) {
                base.withAnonymousCredentials()
            } else {
                base.withCredentials(
                    NtlmPasswordAuthenticator(null, conn.username, conn.password)
                )
            }
        }
    }

    fun invalidate(connectionId: String) {
        contexts.keys.filter { it.startsWith("$connectionId|") }.forEach { k ->
            contexts.remove(k)?.let { ctx -> runCatching { ctx.close() } }
        }
    }

    fun encodeSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun smbUrl(conn: SmbConnection, share: String, path: String): String {
        val host = conn.host
        val safeShare = encodeSegment(share)
        val cleanPath = path.trim('/')
        val base = "smb://$host/$safeShare"
        return if (cleanPath.isEmpty()) {
            "$base/"
        } else {
            base + "/" + cleanPath.split('/').filter { it.isNotEmpty() }
                .joinToString("/") { encodeSegment(it) }
        }
    }

    fun playableUri(conn: SmbConnection, share: String, path: String): String {
        val clean = path.trim('/')
        val segments = buildList {
            add(encodeSegment(share))
            addAll(clean.split('/').filter { it.isNotEmpty() }.map(::encodeSegment))
        }
        return "yoru-smb://${conn.id}/" + segments.joinToString("/")
    }

    fun parse(uri: String): SmbTarget? {
        val parsed = Uri.parse(uri)
        if (parsed.scheme != "yoru-smb") return null
        val connId = parsed.authority ?: return null
        val connection = Yoru.connections.get(connId) ?: return null
        val segments = parsed.pathSegments
        if (segments.isEmpty()) return null
        val share = segments.first()
        val path = segments.drop(1).joinToString("/")
        return SmbTarget(connection, share, path)
    }

    fun openStream(target: SmbTarget): InputStream {
        val file = SmbFile(smbUrl(target.connection, target.share, target.path), contextFor(target.connection))
        return file.openInputStream()
    }

    fun mapError(t: Throwable, fallback: String): SourceException {
        android.util.Log.w("YORU-SMB", "SMB failure", t)
        val cause = generateSequence(t) { it.cause }.last()
        val text = (t.message.orEmpty() + " " + cause.message.orEmpty()).lowercase()
        val kind = when {
            t is SmbAuthException || text.contains("logon failure") || text.contains("authentication") ->
                SourceErrorKind.AUTH
            cause is UnknownHostException || text.contains("unknown host") ||
                text.contains("name or service not known") -> SourceErrorKind.HOST
            cause is ConnectException || text.contains("connection refused") -> SourceErrorKind.CONNECT
            cause is SocketTimeoutException || text.contains("timeout") ||
                text.contains("timed out") -> SourceErrorKind.TIMEOUT
            text.contains("access denied") || text.contains("permission") -> SourceErrorKind.PERMISSION
            text.contains("bad_network_name") || text.contains("not found") ||
                text.contains("cannot find") -> SourceErrorKind.NOT_FOUND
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
}

class SmbSource(private val connection: SmbConnection) : MediaSource {

    override suspend fun list(path: String, includeSubtitles: Boolean): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val share = connection.shareName
                ?: throw SourceException(SourceErrorKind.NOT_FOUND, "还没有选择共享文件夹。")
            val key = "${connection.id}|$share|${path.trim('/')}|$includeSubtitles"
            synchronized(listCache) {
                listCache[key]?.let { (at, cached) ->
                    if (android.os.SystemClock.elapsedRealtime() - at < LIST_CACHE_MS) {
                        return@withContext cached
                    }
                }
            }
            val fresh = Smb2Access.list(connection, share, path, includeSubtitles)
            synchronized(listCache) {
                listCache[key] = android.os.SystemClock.elapsedRealtime() to fresh
            }
            fresh
        }

    override fun uriFor(path: String): String {
        val share = connection.shareName ?: ""
        return SmbAccess.playableUri(connection, share, path)
    }

    override suspend fun readBytes(uri: String): ByteArray = Smb2Access.readBytes(uri)


    override suspend fun delete(
        entries: List<MediaEntry>,
        onProgress: (DeleteProgress) -> Unit
    ): DeleteSummary = withContext(Dispatchers.IO) {
        val share = connection.shareName
            ?: throw SourceException(SourceErrorKind.NOT_FOUND, "还没有选择共享文件夹。")
        var deleted = 0
        var failed = 0
        var firstError: String? = null
        var aborted = false

        suspend fun walk(path: String, name: String, isDirectory: Boolean, isReparsePoint: Boolean = false) {
            currentCoroutineContext().ensureActive()
            if (aborted) return
            if (!DeleteSafety.isSafeSmbDeletePath(path)) {
                failed++
                if (firstError == null) firstError = "拒绝删除无效或根目录路径：$name"
                onProgress(DeleteProgress(path, deleted, failed))
                return
            }
            // 符号链接 / Junction 不递归展开，只删除链接本身，避免跨目录误删或循环链接。
            if (isDirectory && !isReparsePoint) {
                val children = try {
                    Smb2Access.children(connection, share, path)
                } catch (t: Exception) {
                    failed++
                    if (firstError == null) {
                        firstError = Smb2Access.mapError(t, "无法读取文件夹内容。").message
                    }
                    if (Smb2Access.isDead(t)) aborted = true
                    onProgress(DeleteProgress(path, deleted, failed))
                    return
                }
                for (child in children) {
                    walk(child.path, child.name, child.isDirectory, child.isReparsePoint)
                    if (aborted) return
                }
            }
            try {
                Smb2Access.deletePath(connection, share, path, isDirectory)
                deleted++
            } catch (t: Exception) {
                failed++
                if (firstError == null) {
                    firstError = Smb2Access.mapError(t, "无法删除 $name。").message
                }
                if (Smb2Access.isDead(t)) aborted = true
            }
            onProgress(DeleteProgress(path, deleted, failed))
        }

        try {
            for (entry in entries) {
                currentCoroutineContext().ensureActive()
                val target = if (entry.uri.isNotBlank()) SmbAccess.parse(entry.uri) else null
                if (entry.uri.isNotBlank() && (target == null || target.connection.id != connection.id || target.share != share)) {
                    failed++
                    if (firstError == null) firstError = "文件路径与当前共享不一致，已跳过删除：${entry.name}"
                    onProgress(DeleteProgress(entry.path, deleted, failed))
                    continue
                }
                walk(entry.path, entry.name, entry.isDirectory)
                if (aborted) break
            }
        } finally {
            // 有删除成功或目录内容变化时，别让 60 秒目录缓存继续返回旧条目。
            invalidateListCache()
        }
        DeleteSummary(deleted, failed, firstError)
    }

    companion object {
        private const val LIST_CACHE_MS = 60_000L

        /** 目录缓存要封顶：翻过几百个目录后，旧条目不该一直占着内存。 */
        private const val LIST_CACHE_MAX = 64

        private val listCache = object : LinkedHashMap<String, Pair<Long, List<MediaEntry>>>(16, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, Pair<Long, List<MediaEntry>>>?
            ): Boolean = size > LIST_CACHE_MAX
        }

        fun invalidateListCache(connectionId: String? = null) {
            synchronized(listCache) {
                if (connectionId == null) {
                    listCache.clear()
                } else {
                    val prefix = "$connectionId|"
                    val it = listCache.keys.iterator()
                    while (it.hasNext()) {
                        if (it.next().startsWith(prefix)) it.remove()
                    }
                }
            }
        }
    }

    suspend fun listShares(): List<String> = withContext(Dispatchers.IO) {
        try {
            val root = SmbFile("smb://${connection.host}/", SmbAccess.contextFor(connection))
            root.listFiles()
                .asSequence()
                .mapNotNull { file ->
                    val name = file.name.trimEnd('/')
                    if (name.isBlank() || name.endsWith("$", ignoreCase = true) ||
                        name.equals("IPC$", true) || name.contains("print", true)
                    ) {
                        return@mapNotNull null
                    }
                    // 单条失效/特殊共享的 getType() 可能触发 treeConnect 并报 BAD_NETWORK_NAME，
                    // 必须单条隔离，避免拖垮整台 NAS 的其他正常共享。
                    val isShare = runCatching { file.type == SmbConstants.TYPE_SHARE }.getOrDefault(false)
                    if (isShare) name else null
                }
                .distinct()
                .sortedWith(NaturalSort)
                .toList()
        } catch (e: SmbAuthException) {
            throw SmbAccess.mapError(e, "无法读取共享列表，请检查账号与 NAS 的 SMB 设置。")
        } catch (e: Exception) {
            throw SmbAccess.mapError(e, "无法读取共享列表，请检查账号与 NAS 的 SMB 设置。")
        }
    }
}
