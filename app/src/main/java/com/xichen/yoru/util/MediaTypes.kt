package com.xichen.yoru.util

import com.xichen.yoru.model.MediaKind

object MediaTypes {
    /**
     * 只保留 Media3 能真正解析容器的扩展名。
     * flv / wmv / iso 之前也在列表里，点了必然失败，属于假入口，已移除。
     */
    private val video = setOf(
        "mp4", "mkv", "m2ts", "m2t", "mts", "3gp", "avi", "mov", "ts", "webm", "vob"
    )
    private val image = setOf("bmp", "jpg", "jpeg", "png", "webp", "heif", "heic", "avif")
    private val subtitle = setOf("srt", "ass", "ssa", "vtt")
    private val audio = setOf("mp3", "flac", "wav", "aac", "ogg", "opus", "m4a", "wma")
    /** 漫画压缩包：列表里以漫画角标呈现，点击进漫画阅读器（docs/03 §浏览器）。 */
    private val archive = setOf("zip", "cbz", "rar", "cbr", "7z", "cb7", "epub")

    fun extensionOf(name: String): String {
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return ""
        return name.substring(dot + 1).lowercase()
    }

    fun kindOf(name: String): MediaKind = when (extensionOf(name)) {
        in video -> MediaKind.VIDEO
        in image -> MediaKind.IMAGE
        in subtitle -> MediaKind.SUBTITLE
        else -> MediaKind.OTHER
    }

    fun isVideo(name: String) = extensionOf(name) in video
    fun isImage(name: String) = extensionOf(name) in image
    fun isSubtitle(name: String) = extensionOf(name) in subtitle
    fun isAudio(name: String) = extensionOf(name) in audio
    fun isArchive(name: String) = extensionOf(name) in archive

    /** 列表里展示目录、视频、图片与漫画压缩包；音频、字幕与其它文件不占视线。 */
    fun isVisibleInBrowser(name: String, isDirectory: Boolean): Boolean {
        if (isDirectory) return true
        return isVideo(name) || isImage(name) || isArchive(name)
    }

    fun subtitleMime(name: String): String? = when (extensionOf(name)) {
        "srt" -> "application/x-subrip"
        "ass", "ssa" -> "text/x-ssa"
        "vtt" -> "text/vtt"
        else -> null
    }

    fun baseName(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) else name
    }
}
