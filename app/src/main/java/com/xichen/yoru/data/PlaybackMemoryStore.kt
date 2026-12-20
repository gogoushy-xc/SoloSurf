package com.xichen.yoru.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class PlaybackPreference(
    val speed: Float = 1f,
    val audioLanguage: String = "",
    val audioLabel: String = "",
    val subtitleLanguage: String = "",
    val subtitleLabel: String = "",
    val subtitlesOff: Boolean = false,
    val aspectName: String = "",
    val hdrModeName: String = ""
)

/** 按文件记住音轨、字幕、倍速与比例；只在设置开启时写入。 */
class PlaybackMemoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("yoru_playback", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val lock = Any()
    private val _map = MutableStateFlow(load())
    val map: StateFlow<Map<String, PlaybackPreference>> = _map

    private fun load(): Map<String, PlaybackPreference> {
        val raw = prefs.getString("prefs", null) ?: return emptyMap()
        return runCatching {
            val type = object : TypeToken<Map<String?, PlaybackPreference?>>() {}.type
            gson.fromJson<Map<String?, PlaybackPreference?>>(raw, type).orEmpty()
                .mapNotNull { (k, v) ->
                    if (k.isNullOrBlank() || v == null) return@mapNotNull null
                    @Suppress("SENSELESS_COMPARISON")
                    k to PlaybackPreference(
                        speed = if (v.speed > 0f) v.speed else 1f,
                        audioLanguage = v.audioLanguage ?: "",
                        audioLabel = v.audioLabel ?: "",
                        subtitleLanguage = v.subtitleLanguage ?: "",
                        subtitleLabel = v.subtitleLabel ?: "",
                        subtitlesOff = v.subtitlesOff,
                        aspectName = v.aspectName ?: "",
                        hdrModeName = v.hdrModeName ?: ""
                    )
                }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun forUri(uri: String): PlaybackPreference? = _map.value[uri]

    fun save(uri: String, pref: PlaybackPreference) = synchronized(lock) {
        val next = _map.value.toMutableMap()
        next[uri] = pref
        val trimmed = next.entries.toList().takeLast(200).associate { it.key to it.value }
        prefs.edit().putString("prefs", gson.toJson(trimmed)).apply()
        _map.value = trimmed
    }
}
