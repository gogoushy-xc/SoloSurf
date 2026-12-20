package com.xichen.yoru.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.util.ResumeRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class HistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("yoru_history", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val lock = Any()
    private val _records = MutableStateFlow(load())
    val records: StateFlow<List<ResumeRecord>> = _records

    val current: List<ResumeRecord> get() = _records.value

    private fun load(): List<ResumeRecord> {
        val raw = prefs.getString("records", null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<ResumeRecord?>>() {}.type
            gson.fromJson<List<ResumeRecord?>>(raw, type).orEmpty()
                .filterNotNull()
                .filter {
                    @Suppress("SENSELESS_COMPARISON")
                    it.mediaUri != null && it.fileName != null && it.sourceType != null &&
                        it.path != null && it.mediaType != null
                }
                .sortedByDescending { it.timestamp }
        }.getOrDefault(emptyList())
    }

    fun upsert(record: ResumeRecord) {
        if (record.mediaType != "video") return
        if (record.positionMs <= 0L || record.durationMs <= 0L) return
        synchronized(lock) {
            val merged = current.toMutableList()
            val old = merged.indexOfFirst { it.mediaUri == record.mediaUri }
            if (old >= 0) merged.removeAt(old)
            merged.add(record)
            val trimmed = merged.sortedByDescending { it.timestamp }.take(80)
            persistLocked(trimmed)
        }
    }

    fun recent(limit: Int = 20): List<ResumeRecord> = current.take(limit)

    fun resumeCandidate(): ResumeRecord? = ResumeRules.pickResume(current)

    fun resumeFor(uri: String): ResumeRecord? = current.firstOrNull { it.mediaUri == uri }

    fun forFile(name: String): ResumeRecord? = current.firstOrNull { it.fileName == name }

    fun clear() {
        synchronized(lock) {
            prefs.edit().remove("records").apply()
            _records.value = emptyList()
        }
    }

    /** 删除文件/文件夹后清掉对应的续播记录，避免首页留下打不开的进度。 */
    fun removeMatching(predicate: (ResumeRecord) -> Boolean) {
        synchronized(lock) {
            val next = current.filterNot(predicate)
            if (next.size != current.size) persistLocked(next)
        }
    }

    private fun persistLocked(records: List<ResumeRecord>) {
        prefs.edit().putString("records", gson.toJson(records)).apply()
        _records.value = records
    }
}
