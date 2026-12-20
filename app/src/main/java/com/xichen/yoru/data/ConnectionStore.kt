package com.xichen.yoru.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.xichen.yoru.model.SmbConnection
import com.xichen.yoru.util.Failures
import com.xichen.yoru.util.SmbAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

class ConnectionStore(context: Context) {
    private val prefs = context.getSharedPreferences("yoru_connections", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val lock = Any()
    /** 保留每个连接已落盘的密文，非改密操作直接复用，避免一次 KeyStore 异常清空全部密码。 */
    private val cipherCache = HashMap<String, String>()
    private val _connections = MutableStateFlow(load())
    val connections: StateFlow<List<SmbConnection>> = _connections

    private data class Dto(
        val id: String = "",
        val name: String = "",
        val host: String = "",
        val username: String = "",
        val encPassword: String = "",
        val shareName: String? = null
    )

    val current: List<SmbConnection> get() = _connections.value

    private fun load(): List<SmbConnection> {
        val raw = prefs.getString("connections", null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<Dto>>() {}.type
            gson.fromJson<List<Dto>>(raw, type).orEmpty().mapNotNull { dto ->
                if (dto.id.isBlank() || dto.host.isBlank()) return@mapNotNull null
                cipherCache[dto.id] = dto.encPassword
                SmbConnection(
                    id = dto.id,
                    name = dto.name.ifBlank { dto.host },
                    host = dto.host,
                    username = dto.username,
                    password = SecretBox.decrypt(dto.encPassword),
                    shareName = dto.shareName
                )
            }
        }.getOrDefault(emptyList())
    }

    fun get(id: String): SmbConnection? = current.firstOrNull { it.id == id }

    fun findDuplicate(host: String, username: String): SmbConnection? =
        current.firstOrNull {
            it.host.equals(host, ignoreCase = true) && it.username == username
        }

    fun add(host: String, username: String, password: String, name: String = ""): SmbConnection {
        synchronized(lock) {
            val normalized = SmbAddress.normalize(host)
            val connection = SmbConnection(
                id = UUID.randomUUID().toString(),
                name = name.ifBlank { normalized },
                host = normalized,
                username = username.trim(),
                password = password,
                shareName = null
            )
            val encrypted = try {
                SecretBox.encryptOrThrow(password)
            } catch (e: Exception) {
                Failures.log("ConnectionStore·密码加密失败", e)
                throw IllegalStateException("无法安全加密保存密码，请稍后重试。", e)
            }
            val nextCipher = HashMap(cipherCache).apply { put(connection.id, encrypted) }
            persistLocked(current + connection, nextCipher)
            return connection
        }
    }

    fun updateShare(id: String, shareName: String) {
        synchronized(lock) {
            persistLocked(
                current.map { if (it.id == id) it.copy(shareName = shareName) else it },
                cipherCache
            )
        }
    }

    fun clearShare(id: String) {
        synchronized(lock) {
            persistLocked(
                current.map { if (it.id == id) it.copy(shareName = null) else it },
                cipherCache
            )
        }
    }

    fun delete(id: String) {
        synchronized(lock) {
            val nextCipher = HashMap(cipherCache).apply { remove(id) }
            persistLocked(current.filterNot { it.id == id }, nextCipher)
        }
        Smb2Access.invalidate(id)
        SmbAccess.invalidate(id)
        SmbSource.invalidateListCache(id)
    }

    private fun persistLocked(list: List<SmbConnection>, ciphers: Map<String, String>) {
        val resolvedCiphers = HashMap<String, String>(list.size)
        val dtos = list.map { conn ->
            val enc = ciphers[conn.id] ?: try {
                SecretBox.encryptOrThrow(conn.password)
            } catch (e: Exception) {
                Failures.log("ConnectionStore·持久化加密失败", e)
                throw IllegalStateException("无法安全加密保存密码，已中止写入以免丢失凭据。", e)
            }
            resolvedCiphers[conn.id] = enc
            Dto(
                id = conn.id,
                name = conn.name,
                host = conn.host,
                username = conn.username,
                encPassword = enc,
                shareName = conn.shareName
            )
        }
        prefs.edit().putString("connections", gson.toJson(dtos)).apply()
        cipherCache.clear()
        cipherCache.putAll(resolvedCiphers)
        _connections.value = list
    }
}
