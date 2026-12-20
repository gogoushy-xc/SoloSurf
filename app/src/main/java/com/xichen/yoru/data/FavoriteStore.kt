package com.xichen.yoru.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.xichen.yoru.model.SourceRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 文件夹收藏：SharedPreferences + Gson，单 JSON key。
 * 与其他 Store 一致：内存 StateFlow 立即生效，apply() 异步落盘，应用重启后 load() 恢复。
 */
class FavoriteStore(context: Context) {
    private val prefs = context.getSharedPreferences("yoru_favorites", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val lock = Any()

    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<FavoriteFolder>> = _items
    val current: List<FavoriteFolder> get() = _items.value

    /** 打开失败后被标记的收藏 id；保留条目，由用户在首页移除或重试。 */
    private val _invalid = MutableStateFlow(loadInvalid())
    val invalid: StateFlow<Set<String>> = _invalid

    private fun load(): List<FavoriteFolder> {
        val raw = prefs.getString("favorites", null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<FavoriteFolder?>>() {}.type
            gson.fromJson<List<FavoriteFolder?>>(raw, type).orEmpty()
                .filterNotNull()
                .filter {
                    @Suppress("SENSELESS_COMPARISON")
                    it.id != null && it.id.isNotBlank() && it.sourceType != null &&
                        it.path != null && it.label != null
                }
                .sortedByDescending { it.addedAt }
        }.getOrDefault(emptyList())
    }

    private fun loadInvalid(): Set<String> {
        val raw = prefs.getString("invalid_ids", null) ?: return emptySet()
        return runCatching {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(raw, type).orEmpty().filter { it.isNotBlank() }.toSet()
        }.getOrDefault(emptySet())
    }

    fun contains(source: SourceRef, path: String): Boolean =
        current.any { it.id == FavoriteRules.key(source, path) }

    /** 返回 true = 新增成功；false = 已收藏（不重复添加）。 */
    fun add(
        source: SourceRef,
        path: String,
        label: String,
        sourceLabel: String,
        displayPath: String
    ): Boolean = synchronized(lock) {
        val id = FavoriteRules.key(source, path)
        if (current.any { it.id == id }) return@synchronized false
        val item = FavoriteFolder(
            id = id,
            sourceType = source.type,
            connectionId = source.connectionId,
            shareName = source.shareName,
            path = path,
            label = label,
            sourceLabel = sourceLabel,
            displayPath = displayPath,
            addedAt = System.currentTimeMillis()
        )
        persist(FavoriteRules.merge(current, item))
        if (_invalid.value.contains(id)) {
            persistInvalid(FavoriteRules.clearInvalid(_invalid.value, id))
        }
        true
    }

    fun remove(id: String) = synchronized(lock) {
        val next = current.filterNot { it.id == id }
        if (next.size != current.size) persist(next)
        if (_invalid.value.contains(id)) {
            persistInvalid(FavoriteRules.clearInvalid(_invalid.value, id))
        }
    }

    /** 浏览器星标：未收藏则添加，已收藏则取消。返回 true 表示当前处于已收藏状态。 */
    fun toggle(
        source: SourceRef,
        path: String,
        label: String,
        sourceLabel: String,
        displayPath: String
    ): Boolean {
        val id = FavoriteRules.key(source, path)
        return if (contains(source, path)) {
            remove(id)
            false
        } else {
            add(source, path, label, sourceLabel, displayPath)
            true
        }
    }

    fun markInvalid(id: String) = synchronized(lock) {
        persistInvalid(FavoriteRules.markInvalid(_invalid.value, id))
    }

    fun clearInvalid(id: String) = synchronized(lock) {
        if (!_invalid.value.contains(id)) return@synchronized
        persistInvalid(FavoriteRules.clearInvalid(_invalid.value, id))
    }

    fun clear() = synchronized(lock) {
        prefs.edit().remove("favorites").remove("invalid_ids").apply()
        _items.value = emptyList()
        _invalid.value = emptySet()
    }

    private fun persist(items: List<FavoriteFolder>) {
        prefs.edit().putString("favorites", gson.toJson(items)).apply()
        _items.value = items
    }

    private fun persistInvalid(ids: Set<String>) {
        prefs.edit().putString("invalid_ids", gson.toJson(ids.toList())).apply()
        _invalid.value = ids
    }
}
