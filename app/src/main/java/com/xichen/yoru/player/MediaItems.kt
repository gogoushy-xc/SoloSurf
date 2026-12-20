package com.xichen.yoru.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.util.MediaTypes

@UnstableApi
object MediaItems {
    fun build(
        entry: MediaEntry,
        subtitles: List<MediaEntry>,
        external: List<MediaItem.SubtitleConfiguration> = emptyList()
    ): MediaItem {
        val subtitleConfigs = subtitles.mapNotNull { sub ->
            val mime = MediaTypes.subtitleMime(sub.name) ?: return@mapNotNull null
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.uri))
                .setMimeType(mime)
                .setLanguage("und")
                .setLabel(sub.name)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }
        return MediaItem.Builder()
            .setUri(entry.uri)
            .setMediaId(entry.uri)
            .setSubtitleConfigurations(subtitleConfigs + external)
            .build()
    }

    fun subtitlesFor(
        entry: MediaEntry,
        subtitlesByBase: Map<String, List<MediaEntry>>
    ): List<MediaEntry> {
        val base = MediaTypes.baseName(entry.name).lowercase()
        return subtitlesByBase[base].orEmpty()
    }
}
