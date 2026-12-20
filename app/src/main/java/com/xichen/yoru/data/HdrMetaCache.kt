package com.xichen.yoru.data

import android.content.Context
import com.xichen.yoru.Yoru
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.util.CacheKeys
import com.xichen.yoru.util.HdrKind
import com.xichen.yoru.util.HdrRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * 零额外 NAS 盘读的本地 HDR 元数据缓存。
 *
 * 数据只来自两条已有的零额外 I/O 路径：
 * 1. 播放器 Media3 实际解码出的色彩信息（最高权威，可覆盖抽帧与文件名猜测）；
 * 2. Thumbnails 抽帧时顺带读取的 MediaMetadataRetriever 色彩传输曲线（不增加文件打开或寻道）。
 * 持久化在本地 SharedPreferences，按 uri + sizeBytes 建键，文件变更后自动失效。
 */
object HdrMetaCache {
    private const val PREFS_NAME = "yoru_hdr_meta_v1"
    private const val MAX_ENTRIES = 2000
    private const val SRC_THUMB = 1
    private const val SRC_PLAYBACK = 2

    private data class Record(val kind: HdrKind, val source: Int)

    private val memory = ConcurrentHashMap<String, Record>()
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision

    @Volatile
    private var loaded = false

    private val prefs by lazy {
        Yoru.context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            runCatching {
                prefs.all.forEach { (k, v) ->
                    val raw = v as? String ?: return@forEach
                    val sep = raw.indexOf(':')
                    if (sep <= 0) return@forEach
                    val src = raw.substring(0, sep).toIntOrNull() ?: return@forEach
                    val kind = runCatching { HdrKind.valueOf(raw.substring(sep + 1)) }.getOrNull()
                        ?: return@forEach
                    memory[k] = Record(kind, src)
                }
            }
            loaded = true
        }
    }

    private fun keyOf(uri: String, sizeBytes: Long): String =
        CacheKeys.thumbnailName(uri, sizeBytes, 0)

    /** 抽帧顺手采集：仅在未记录播放实测值时写入，且仅记录确认为 HDR 的片源。 */
    fun recordThumbnail(uri: String, sizeBytes: Long, kind: HdrKind) {
        if (!kind.isHdr) return
        ensureLoaded()
        val key = keyOf(uri, sizeBytes)
        val existing = memory[key]
        if (existing != null && existing.source >= SRC_PLAYBACK) return
        if (existing != null && existing.kind == kind && existing.source == SRC_THUMB) return
        writeRecord(key, Record(kind, SRC_THUMB))
    }

    /** 播放器 Media3 实测真值：权威度最高，覆盖抽帧与文件名猜测。 */
    fun recordPlayback(uri: String, sizeBytes: Long, rawKind: HdrKind) {
        ensureLoaded()
        val key = keyOf(uri, sizeBytes)
        val existing = memory[key]
        if (existing != null && existing.source == SRC_PLAYBACK && existing.kind == rawKind) return
        writeRecord(key, Record(rawKind, SRC_PLAYBACK))
    }

    private fun writeRecord(key: String, record: Record) {
        if (memory.size >= MAX_ENTRIES && !memory.containsKey(key)) {
            val dropKey = memory.keys.firstOrNull()
            if (dropKey != null) {
                memory.remove(dropKey)
                runCatching { prefs.edit().remove(dropKey).apply() }
            }
        }
        memory[key] = record
        runCatching {
            prefs.edit().putString(key, "${record.source}:${record.kind.name}").apply()
        }
        _revision.value = _revision.value + 1
    }

    /** 浏览列表/网格零 I/O 判定：合并播放实测 > 抽帧采集 > 文件名启发式。 */
    fun resolveForBrowse(entry: MediaEntry): HdrKind {
        if (entry.isDirectory) return HdrKind.NONE
        val nameKind = HdrRules.fromName(entry.name)
        if (entry.kind != MediaKind.VIDEO) return nameKind
        ensureLoaded()
        val cached = memory[keyOf(entry.uri, entry.sizeBytes)]
        return HdrRules.mergeBrowseKind(
            nameKind = nameKind,
            probedKind = cached?.kind,
            fromPlayback = cached?.source == SRC_PLAYBACK
        )
    }
}
