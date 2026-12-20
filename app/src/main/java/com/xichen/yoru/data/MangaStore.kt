package com.xichen.yoru.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.xichen.yoru.model.SourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 漫画阅读方向三态，替代旧的连页/单页二态。
 *
 * [RIGHT] 右开（日漫惯例，从右往左读），全局默认；[LEFT] 左开（从左往右）；
 * [WEBTOON] 条漫（无缝竖排）。全局默认存 SettingsStore.comicDefaultDirection，
 * 单本记忆存 yoru_manga 的 direction:<sourceId>，按本覆盖全局。
 */
enum class ComicDirection(val label: String) {
    RIGHT("右开"),
    LEFT("左开"),
    WEBTOON("条漫");

    val isPaged: Boolean get() = this != WEBTOON

    companion object {
        /** 容错解析：未知或空值返回 null，由调用方回退到全局默认。 */
        fun fromName(name: String?): ComicDirection? =
            if (name == null) null else entries.firstOrNull { it.name == name }
    }
}

/**
 * sourceId 与持久化键的纯函数规则（docs/04 §2.2）。
 *
 * 本机 = 绝对路径；SMB = unc 路径（\\host\share\path）；压缩包 = 包文件路径（不含条目）。
 * 文件夹漫画用目录路径，压缩包漫画用包文件路径，二者格式一致，只是 path 语义不同。
 * 不依赖 Yoru 单例，便于 JVM 单测锁住边界。
 */
object ComicIds {
    fun of(type: SourceType, host: String?, share: String?, path: String): String = when (type) {
        SourceType.LOCAL -> path
        SourceType.SMB -> buildString {
            append("\\\\")
            append(host.orEmpty())
            append('\\')
            append(share.orEmpty())
            append('\\')
            append(path.trim('/').replace('/', '\\'))
        }
    }

    fun pageKey(sourceId: String): String = "page:$sourceId"
    fun directionKey(sourceId: String): String = "direction:$sourceId"
}

/**
 * 漫画续读记录，供媒体库最近区与首页书架渲染（主会话集成渲染）。
 *
 * 与 HistoryStore 的 ResumeRecord 分离：HistoryStore.upsert 只收 video，
 * 漫画记录由本存储自管，结构含 sourceId/title/page/pageCount/方向/时间。
 */
data class ComicRecord(
    val sourceId: String,
    val title: String,
    val page: Int,
    val pageCount: Int,
    val direction: ComicDirection,
    val timestamp: Long,
    val sourceType: SourceType,
    val connectionId: String?,
    val shareName: String?,
    val path: String,
    val archive: Boolean
)

class MangaStore(context: Context) {
    private val prefs = context.getSharedPreferences("yoru_manga", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _progress = MutableStateFlow(loadProgress())
    val progress: StateFlow<Map<String, Int>> = _progress

    private val _directions = MutableStateFlow(loadDirections())
    val directions: StateFlow<Map<String, ComicDirection>> = _directions

    private val _records = MutableStateFlow(loadRecords())
    val records: StateFlow<List<ComicRecord>> = _records

    private fun loadProgress(): Map<String, Int> {
        val raw = prefs.getString("pages", null) ?: return emptyMap()
        return runCatching {
            val type = object : TypeToken<Map<String, Int>>() {}.type
            gson.fromJson<Map<String, Int>>(raw, type).orEmpty()
        }.getOrDefault(emptyMap())
    }

    private fun loadDirections(): Map<String, ComicDirection> {
        val raw = prefs.getString("directions", null) ?: return emptyMap()
        val names = runCatching {
            val type = object : TypeToken<Map<String, String>>() {}.type
            gson.fromJson<Map<String, String>>(raw, type).orEmpty()
        }.getOrDefault(emptyMap())
        return names.mapNotNull { (key, name) ->
            ComicDirection.fromName(name)?.let { key to it }
        }.toMap()
    }

    private val lock = Any()

    private fun loadRecords(): List<ComicRecord> {
        val raw = prefs.getString("records", null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<ComicRecord?>>() {}.type
            gson.fromJson<List<ComicRecord?>>(raw, type).orEmpty()
                .filterNotNull()
                .filter {
                    @Suppress("SENSELESS_COMPARISON")
                    it.sourceId != null && it.title != null && it.sourceType != null &&
                        it.path != null && it.direction != null
                }
                .sortedByDescending { it.timestamp }
        }.getOrDefault(emptyList())
    }

    // ---- 旧接口（浏览器捷径卡仍在用，保留以兼容；新代码走 sourceId 接口）----

    /** key = 第一张图 URI，整个目录共用一份进度。 */
    fun key(firstImageUri: String): String = "page:$firstImageUri"

    fun pageFor(firstImageUri: String): Int = _progress.value[key(firstImageUri)] ?: 0

    fun save(firstImageUri: String, pageIndex: Int) {
        writePage(key(firstImageUri), pageIndex)
    }

    // ---- sourceId 接口（W2 漫画模式）----

    fun pageForSource(sourceId: String): Int = _progress.value[ComicIds.pageKey(sourceId)] ?: 0

    /** 按本记忆方向；无记忆返回 null，由阅读器回退全局默认。 */
    fun directionFor(sourceId: String): ComicDirection? =
        _directions.value[ComicIds.directionKey(sourceId)]

    fun saveDirection(sourceId: String, direction: ComicDirection) = synchronized(lock) {
        val key = ComicIds.directionKey(sourceId)
        val next = _directions.value.toMutableMap()
        next[key] = direction
        prefs.edit().putString(
            "directions",
            gson.toJson(next.mapValues { it.value.name })
        ).apply()
        _directions.value = next
    }

    /** 翻页即写、退出即存：落页码并更新续读记录（方向随记录一起存）。 */
    fun saveProgress(record: ComicRecord) = synchronized(lock) {
        writePageLocked(ComicIds.pageKey(record.sourceId), record.page)
        upsertRecordLocked(record)
    }

    fun recordFor(sourceId: String): ComicRecord? =
        _records.value.firstOrNull { it.sourceId == sourceId }

    fun recentComics(limit: Int = 20): List<ComicRecord> = _records.value.take(limit)

    fun clearRecords() = synchronized(lock) {
        prefs.edit().remove("records").apply()
        _records.value = emptyList()
    }

    private fun writePage(key: String, pageIndex: Int) = synchronized(lock) {
        writePageLocked(key, pageIndex)
    }

    private fun writePageLocked(key: String, pageIndex: Int) {
        val next = _progress.value.toMutableMap()
        next[key] = pageIndex.coerceAtLeast(0)
        prefs.edit().putString("pages", gson.toJson(next)).apply()
        _progress.value = next
    }

    private fun upsertRecordLocked(record: ComicRecord) {
        val merged = _records.value.toMutableList()
        val old = merged.indexOfFirst { it.sourceId == record.sourceId }
        if (old >= 0) merged.removeAt(old)
        merged.add(record)
        val trimmed = merged.sortedByDescending { it.timestamp }.take(80)
        prefs.edit().putString("records", gson.toJson(trimmed)).apply()
        _records.value = trimmed
    }
}