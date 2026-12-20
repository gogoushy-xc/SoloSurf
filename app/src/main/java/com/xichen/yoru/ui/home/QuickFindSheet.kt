package com.xichen.yoru.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xichen.yoru.data.ComicRecord
import com.xichen.yoru.data.FavoriteFolder
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.components.Hairline
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.components.SheetTitle
import com.xichen.yoru.ui.components.YoruEmpty
import com.xichen.yoru.ui.components.YoruSheet
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Format

enum class QuickFindKind { VIDEO, COMIC, FAVORITE }

sealed class QuickFindHit {
    abstract val id: String
    abstract val kind: QuickFindKind
    abstract val title: String
    abstract val subtitle: String

    data class Video(val record: ResumeRecord) : QuickFindHit() {
        override val id: String = "video:${record.mediaUri}"
        override val kind: QuickFindKind = QuickFindKind.VIDEO
        override val title: String = record.fileName
        override val subtitle: String = buildString {
            append(if (record.sourceType == SourceType.SMB) "NAS" else "本机")
            append(" · ")
            append(Format.duration(record.positionMs))
            append(" / ")
            append(Format.duration(record.durationMs))
        }
    }

    data class Comic(val record: ComicRecord) : QuickFindHit() {
        override val id: String = "comic:${record.sourceId}"
        override val kind: QuickFindKind = QuickFindKind.COMIC
        override val title: String = record.title
        override val subtitle: String = buildString {
            append(if (record.sourceType == SourceType.SMB) "NAS" else "本机")
            append(" · 第 ")
            append(record.page + 1)
            append(" / ")
            append(record.pageCount.coerceAtLeast(1))
            append(" 页")
        }
    }

    data class Favorite(val folder: FavoriteFolder) : QuickFindHit() {
        override val id: String = "fav:${folder.id}"
        override val kind: QuickFindKind = QuickFindKind.FAVORITE
        override val title: String = folder.label
        override val subtitle: String = "${folder.sourceLabel} · ${folder.displayPath}"
    }
}

/**
 * 纯函数本地快找规则：仅检索本机内存中的历史、漫画和收藏，严禁发起任何 SMB 网络请求。
 */
object QuickFindRules {
    fun search(
        query: String,
        records: List<ResumeRecord>,
        comics: List<ComicRecord>,
        favorites: List<FavoriteFolder>,
        limit: Int = 24
    ): List<QuickFindHit> {
        val needle = query.trim()
        val result = ArrayList<QuickFindHit>(limit)
        if (needle.isEmpty()) {
            records.take(6).forEach { result.add(QuickFindHit.Video(it)) }
            comics.take(6).forEach { result.add(QuickFindHit.Comic(it)) }
            favorites.take(6).forEach { result.add(QuickFindHit.Favorite(it)) }
            return result.take(limit)
        }

        val tokens = needle.split(Regex("\\s+")).filter { it.isNotEmpty() }
        fun matches(vararg fields: String?): Boolean {
            return tokens.all { token ->
                fields.any { field -> field != null && field.contains(token, ignoreCase = true) }
            }
        }

        for (record in records) {
            if (result.size >= limit) return result
            if (matches(record.fileName, record.path, record.shareName)) {
                result.add(QuickFindHit.Video(record))
            }
        }
        for (comic in comics) {
            if (result.size >= limit) return result
            if (matches(comic.title, comic.path, comic.shareName)) {
                result.add(QuickFindHit.Comic(comic))
            }
        }
        for (fav in favorites) {
            if (result.size >= limit) return result
            if (matches(fav.label, fav.displayPath, fav.sourceLabel)) {
                result.add(QuickFindHit.Favorite(fav))
            }
        }
        return result
    }
}

/**
 * 本地 0ms 快找底栏抽屉：不触发 SMB 扫描，点击直接续播、续读或跳目录。
 */
@Composable
fun QuickFindSheet(
    visible: Boolean,
    records: List<ResumeRecord>,
    comics: List<ComicRecord>,
    favorites: List<FavoriteFolder>,
    onOpenVideo: (ResumeRecord) -> Unit,
    onOpenComic: (ComicRecord) -> Unit,
    onOpenFavorite: (FavoriteFolder) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val hits = remember(query, records, comics, favorites) {
        QuickFindRules.search(query, records, comics, favorites)
    }

    LaunchedEffect(visible) {
        kotlinx.coroutines.delay(120)
        runCatching { focusRequester.requestFocus() }
    }

    YoruSheet(visible = true, onDismiss = onDismiss, dialog = true) {
        SheetTitle(
            title = "本地快找",
            subtitle = "仅搜本机历史、在读漫画与收藏 · 不唤醒 NAS"
        )
        Spacer(Modifier.height(10.dp))
        val shape = RoundedCornerShape(Rhythm.CornerSmall)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Noir.Black)
                .border(Rhythm.Hairline, Noir.HairlineStrong, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.Search,
                contentDescription = null,
                tint = Noir.Bone40,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = YoruType.T4.copy(color = Noir.Bone),
                cursorBrush = SolidColor(Noir.Champagne),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text(
                                "搜片名、漫画名或常去目录",
                                style = YoruType.T4.copy(color = Noir.Bone40)
                            )
                        }
                        inner()
                    }
                }
            )
            if (query.isNotEmpty()) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clickNoRipple { query = "" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "清空",
                        tint = Noir.Bone56,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (hits.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                YoruEmpty(if (query.isBlank()) "暂无本地历史或收藏记录" else "没有匹配的本地记录")
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                hits.forEachIndexed { index, hit ->
                    QuickFindRow(
                        hit = hit,
                        onClick = {
                            onDismiss()
                            when (hit) {
                                is QuickFindHit.Video -> onOpenVideo(hit.record)
                                is QuickFindHit.Comic -> onOpenComic(hit.record)
                                is QuickFindHit.Favorite -> onOpenFavorite(hit.folder)
                            }
                        }
                    )
                    if (index < hits.lastIndex) {
                        Hairline()
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickFindRow(hit: QuickFindHit, onClick: () -> Unit) {
    val icon = when (hit.kind) {
        QuickFindKind.VIDEO -> Icons.Outlined.PlayArrow
        QuickFindKind.COMIC -> Icons.Outlined.MenuBook
        QuickFindKind.FAVORITE -> Icons.Outlined.Folder
    }
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(Rhythm.CornerSmall))
                    .background(Noir.Black)
                    .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerSmall)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (hit.kind == QuickFindKind.VIDEO) Noir.Champagne else Noir.Bone56,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    hit.title,
                    style = YoruType.T4.copy(color = Noir.Bone),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    hit.subtitle,
                    style = YoruType.T1.copy(color = Noir.Bone40),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
