package com.xichen.yoru.data

import android.content.Context
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class BrowseSort(val label: String) {
    NAME_ASC("名称 · A → Z"),
    NAME_DESC("名称 · Z → A"),
    DATE_DESC("时间 · 新 → 旧"),
    DATE_ASC("时间 · 旧 → 新"),
    SIZE_DESC("大小 · 大 → 小"),
    SIZE_ASC("大小 · 小 → 大")
}

enum class BrowseViewMode(val label: String) {
    LIST("列表"),
    SMALL_ICONS("小图标"),
    LARGE_ICONS("大图标")
}

/** 目录级 Feed 模式记忆：上次在这个目录刷的是视频还是图片。 */
enum class FeedMode { VIDEO, IMAGE }

class BrowsePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("yoru_browser", Context.MODE_PRIVATE)
    private val _sort = MutableStateFlow(
        enumOrDefault(prefs.getString("sort", null), BrowseSort.NAME_ASC)
    )
    val sort: StateFlow<BrowseSort> = _sort
    private val _view = MutableStateFlow(
        enumOrDefault(prefs.getString("view", null), BrowseViewMode.LIST)
    )
    val view: StateFlow<BrowseViewMode> = _view

    fun setSort(mode: BrowseSort) {
        if (mode == _sort.value) return
        prefs.edit().putString("sort", mode.name).apply()
        _sort.value = mode
    }

    fun setView(mode: BrowseViewMode) {
        if (mode == _view.value) return
        prefs.edit().putString("view", mode.name).apply()
        _view.value = mode
    }

    /** 读取目录上次使用的 Feed 模式；没有记忆时默认视频流。 */
    fun feedModeFor(source: SourceRef, path: String): FeedMode {
        val raw = prefs.getString(feedModeKey(source, path), null) ?: return FeedMode.VIDEO
        return runCatching { FeedMode.valueOf(raw) }.getOrDefault(FeedMode.VIDEO)
    }

    /** 记忆目录的 Feed 模式：进入图片流写 IMAGE，视频侧由主会话集成写 VIDEO。 */
    fun setFeedMode(source: SourceRef, path: String, mode: FeedMode) {
        prefs.edit().putString(feedModeKey(source, path), mode.name).apply()
    }

    private fun feedModeKey(source: SourceRef, path: String): String =
        "feed_mode:${source.type}|${source.connectionId}|${source.shareName}|$path"

    private inline fun <reified T : Enum<T>> enumOrDefault(value: String?, fallback: T): T {
        if (value == null) return fallback
        return runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)
    }
}

/** 浏览页滚动位置只在内存里保留；进程被杀后回到顶部是可以接受的。 */
object BrowseScroll {
    private data class Key(
        val sourceType: SourceType,
        val connectionId: String?,
        val shareName: String?,
        val path: String,
        val view: BrowseViewMode,
        val sort: BrowseSort
    )

    private data class Offset(val index: Int, val pixels: Int)

    private val positions = mutableMapOf<Key, Offset>()

    private fun key(
        source: SourceRef,
        path: String,
        view: BrowseViewMode,
        sort: BrowseSort
    ) = Key(source.type, source.connectionId, source.shareName, path, view, sort)

    @Synchronized
    fun get(
        source: SourceRef,
        path: String,
        view: BrowseViewMode,
        sort: BrowseSort
    ): Pair<Int, Int>? {
        val offset = positions[key(source, path, view, sort)] ?: return null
        return offset.index to offset.pixels
    }

    @Synchronized
    fun put(
        source: SourceRef,
        path: String,
        view: BrowseViewMode,
        sort: BrowseSort,
        index: Int,
        pixels: Int
    ) {
        positions[key(source, path, view, sort)] = Offset(index, pixels)
    }

    @Synchronized
    fun clearPath(source: SourceRef, path: String) {
        positions.keys.removeAll { key ->
            key.sourceType == source.type &&
                key.connectionId == source.connectionId &&
                key.shareName == source.shareName &&
                key.path == path
        }
    }
}
