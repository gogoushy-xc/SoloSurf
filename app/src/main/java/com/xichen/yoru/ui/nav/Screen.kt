package com.xichen.yoru.ui.nav

import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.MediaEntry

enum class SettingsPageKey { PLAYBACK, SUBTITLES, STORAGE, ABOUT }

sealed interface Screen {
    data object Home : Screen
    data object Library : Screen
    data object SettingsHome : Screen
    data class SettingsPage(val page: SettingsPageKey) : Screen

    data class Browser(val source: SourceRef, val path: String) : Screen
    data class SharePicker(val connectionId: String) : Screen

    data class Feed(
        val source: SourceRef,
        val dirPath: String,
        val videos: List<MediaEntry>,
        val startIndex: Int
    ) : Screen

    data class Player(
        val source: SourceRef,
        val dirPath: String,
        val playlist: List<MediaEntry>,
        val startIndex: Int,
        val startPositionMs: Long,
        val fromFeed: Boolean
    ) : Screen

    /** 统一图片/漫画阅读器。图片浏览与漫画共用此屏（条漫=竖滑图片流）。 */
    data class Manga(
        val source: SourceRef,
        val dirPath: String,
        val images: List<MediaEntry>,
        val startIndex: Int,
        val saveProgress: Boolean = true,
        /** 非空表示压缩包漫画（zip/cbz/rar/cbr/7z/cb7/epub），此时 [images] 可为空。 */
        val archive: MediaEntry? = null,
        /** 非空时覆盖记忆/全局默认方向（图片浏览入口传 WEBTOON=竖滑）。 */
        val initialDirection: com.xichen.yoru.data.ComicDirection? = null
    ) : Screen
}

/** 两个并存的导航栈。顶部「首页 / 资料库」切换的是栈，不是页面。 */
enum class TabId { HOME, LIBRARY }

data class NavEntry(val id: Long, val screen: Screen, val tab: TabId)
