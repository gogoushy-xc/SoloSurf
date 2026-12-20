package com.xichen.yoru.ui.browser

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.xichen.yoru.R
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.BrowseSort
import com.xichen.yoru.data.BrowseViewMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xichen.yoru.data.HdrMetaCache
import com.xichen.yoru.data.Thumbnails
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.ResumeRecord
import com.xichen.yoru.ui.components.Hairline
import com.xichen.yoru.ui.components.HdrBadge
import com.xichen.yoru.ui.components.HdrBadgeDensity
import com.xichen.yoru.ui.components.HdrBadgeSurface
import com.xichen.yoru.ui.components.PlayGlyph
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.components.ProgressLine
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.YoruDialog
import com.xichen.yoru.ui.components.YoruEmpty
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.UiMetrics
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Format
import com.xichen.yoru.util.HdrRules
import java.io.File

/** 统一缩略图缓存尺寸：列表/小图标/大图标共用同一份磁盘缓存，切换视图 0 重复抽帧、0 额外 NAS 读取。 */
internal const val BROWSE_THUMBNAIL_PX = 320

enum class BrowseMediaFilter(val label: String) {
    ALL("全部"),
    VIDEO("仅视频"),
    MANGA("仅漫画")
}

internal fun filterEntriesByMedia(
    entries: List<MediaEntry>,
    filter: BrowseMediaFilter
): List<MediaEntry> = when (filter) {
    BrowseMediaFilter.ALL -> entries
    BrowseMediaFilter.VIDEO -> entries.filter { it.kind == MediaKind.VIDEO }
    BrowseMediaFilter.MANGA -> entries.filter { it.kind == MediaKind.IMAGE || isComicArchive(it.name) }
}

/**
 * 浏览页的展示件：搜索框、工具栏、三种视图的条目与快捷入口。
 */
@Composable
internal fun SearchField(query: String, onQueryChange: (String) -> Unit, onClear: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(120)
        focus.requestFocus()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Outlined.Search,
            contentDescription = null,
            tint = Noir.Bone40,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = YoruType.T5.copy(color = Noir.Bone),
            cursorBrush = SolidColor(Noir.Champagne),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus),
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            "在当前目录中搜索",
                            style = YoruType.Body.copy(color = Noir.Bone40)
                        )
                    }
                    inner()
                }
            }
        )
        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(40.dp)
                    .clickNoRipple(onClick = onClear),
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
    Hairline()
}

@Composable
internal fun BrowserContent(
    source: com.xichen.yoru.model.SourceRef,
    path: String,
    entries: List<MediaEntry>,
    videos: List<MediaEntry>,
    images: List<MediaEntry>,
    records: List<ResumeRecord>,
    mangaProgress: Map<String, Int>,
    searchActive: Boolean,
    query: String,
    parentPath: String?,
    sourceLabel: String,
    viewMode: BrowseViewMode,
    gridState: LazyGridState,
    selectionMode: Boolean,
    selected: Set<String>,
    onToggleSelect: (MediaEntry) -> Unit,
    onSelect: (MediaEntry) -> Unit,
    onOpenFolder: (MediaEntry) -> Unit,
    onOpenVideo: (MediaEntry) -> Unit,
    onOpenImage: (MediaEntry) -> Unit,
    onOpenArchive: (MediaEntry) -> Unit,
    onOpenImageFeed: () -> Unit,
    onPlayAll: () -> Unit,
    onUp: () -> Unit,
    onShowInfo: (MediaEntry) -> Unit,
    onUnsupported: () -> Unit
) {
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
    val landscape =
        androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val columns = when (viewMode) {
        BrowseViewMode.LIST -> 1
        BrowseViewMode.SMALL_ICONS -> if (wide) 6 else 4
        BrowseViewMode.LARGE_ICONS -> if (wide) 4 else 2
    }
    val columnSpacing = when (viewMode) {
        BrowseViewMode.LIST -> 0.dp
        BrowseViewMode.SMALL_ICONS -> 10.dp
        BrowseViewMode.LARGE_ICONS -> 16.dp
    }
    // 预建 O(1) 历史索引，避免随目录条目数量增长做 O(N*M) 线性扫描。
    val recordsByUri = remember(records) { records.associateBy { it.mediaUri } }
    val resumeForDir = remember(videos, recordsByUri) {
        videos.mapNotNull { v -> recordsByUri[v.uri]?.takeIf { it.isResumable } }
            .maxByOrNull { it.timestamp }
    }
    val mangaPage = remember(images, mangaProgress) {
        images.firstOrNull()?.let { mangaProgress[Yoru.manga.key(it.uri)] }
    }
    val isScrolling by remember(gridState) { derivedStateOf { gridState.isScrollInProgress } }
    val hdrMetaRev by HdrMetaCache.revision.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = UiMetrics.gutter(),
                end = UiMetrics.gutter(),
                top = if (landscape) 8.dp else 14.dp,
                bottom = if (selectionMode) {
                    if (landscape) 80.dp else 120.dp
                } else if (landscape) 24.dp else 40.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(columnSpacing)
        ) {
            if (parentPath != null && !searchActive && !selectionMode) {
                item(key = "nav_up", contentType = "header_up", span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickNoRipple(onClick = onUp)
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                                .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.ArrowUpward,
                                contentDescription = null,
                                tint = Noir.Bone40,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text("返回上一级", style = YoruType.T5.copy(color = Noir.Bone56))
                    }
                    Hairline()
                }
            }

            if (!searchActive && !selectionMode && videos.isNotEmpty()) {
                item(key = "shortcut_video", contentType = "shortcut_video", span = { GridItemSpan(maxLineSpan) }) {
                    Spacer(Modifier.height(6.dp))
                    VideoShortcut(videos.size, resumeForDir, onPlayAll)
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (!searchActive && !selectionMode && images.isNotEmpty()) {
                item(key = "shortcut_image", contentType = "shortcut_image", span = { GridItemSpan(maxLineSpan) }) {
                    ImageShortcut(images.size, mangaPage, onOpenImageFeed)
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (!searchActive && !selectionMode && (videos.isNotEmpty() || images.isNotEmpty())) {
                item(key = "shortcut_spacer", contentType = "spacer", span = { GridItemSpan(maxLineSpan) }) {
                    Spacer(Modifier.height(2.dp))
                }
            }

            itemsIndexed(
                items = entries,
                key = { _, item -> item.uri },
                contentType = { _, item -> item.kind },
                span = { _, _ -> GridItemSpan(1) }
            ) { _, entry ->
                val onOpen: () -> Unit = {
                    if (selectionMode) {
                        onToggleSelect(entry)
                    } else {
                        when {
                            entry.isDirectory -> onOpenFolder(entry)
                            isComicArchive(entry.name) -> onOpenArchive(entry)
                            entry.kind == MediaKind.VIDEO -> onOpenVideo(entry)
                            entry.kind == MediaKind.IMAGE -> onOpenImage(entry)
                            else -> onUnsupported()
                        }
                    }
                }
                if (viewMode == BrowseViewMode.LIST) {
                    FileRow(
                        entry = entry,
                        selected = entry.uri in selected,
                        selectionMode = selectionMode,
                        isScrolling = isScrolling,
                        hdrMetaRev = hdrMetaRev,
                        onClick = onOpen,
                        onLongClick = { onSelect(entry) },
                        onShowInfo = { onShowInfo(entry) }
                    )
                } else {
                    FileTile(
                        entry = entry,
                        selected = entry.uri in selected,
                        selectionMode = selectionMode,
                        large = viewMode == BrowseViewMode.LARGE_ICONS,
                        isScrolling = isScrolling,
                        hdrMetaRev = hdrMetaRev,
                        onClick = onOpen,
                        onLongClick = { onSelect(entry) },
                        onShowInfo = { onShowInfo(entry) }
                    )
                }
            }

            if (entries.isEmpty()) {
                item(key = "empty_state", contentType = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 80.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        YoruEmpty(if (searchActive) "没有找到匹配的文件" else "当前筛选下没有内容")
                    }
                }
            }
        }
    }
}

@Composable
internal fun FileKindGlyph(kind: MediaKind, modifier: Modifier) {
    val res = when (kind) {
        MediaKind.DIR -> R.drawable.ic_file_folder
        MediaKind.VIDEO -> R.drawable.ic_file_video
        MediaKind.IMAGE -> R.drawable.ic_file_image
        else -> R.drawable.ic_file_other
    }
    Image(
        painter = painterResource(res),
        contentDescription = null,
        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Noir.Bone56),
        modifier = modifier
    )
}

@Composable
internal fun BrowseToolbar(
    sortMode: BrowseSort,
    viewMode: BrowseViewMode,
    onSort: () -> Unit,
    onView: (BrowseViewMode) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                .clickNoRipple(onClick = onSort)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.SwapVert,
                contentDescription = null,
                tint = Noir.Bone40,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                "排序 · ${sortMode.label}",
                style = YoruType.BodySmall.copy(color = Noir.Bone56),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        ViewModeChoice(
            mode = BrowseViewMode.LIST,
            icon = Icons.Outlined.List,
            current = viewMode,
            onClick = onView
        )
        Spacer(Modifier.width(3.dp))
        ViewModeChoice(
            mode = BrowseViewMode.SMALL_ICONS,
            icon = Icons.Outlined.GridOn,
            current = viewMode,
            onClick = onView
        )
        Spacer(Modifier.width(3.dp))
        ViewModeChoice(
            mode = BrowseViewMode.LARGE_ICONS,
            icon = Icons.Outlined.Apps,
            current = viewMode,
            onClick = onView
        )
    }
}

@Composable
internal fun ViewModeChoice(
    mode: BrowseViewMode,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    current: BrowseViewMode,
    onClick: (BrowseViewMode) -> Unit
) {
    val active = mode == current
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (active) Noir.ChampagneSoft else Color.Transparent)
            .border(
                1.dp,
                if (active) Noir.Champagne.copy(alpha = 0.34f) else Noir.Hairline,
                CircleShape
            )
            .clickNoRipple { onClick(mode) },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = mode.label,
            tint = if (active) Noir.Champagne else Noir.Bone40,
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
internal fun SortDialog(
    current: BrowseSort,
    onSelect: (BrowseSort) -> Unit,
    onDismiss: () -> Unit
) {
    YoruDialog(onDismiss = onDismiss) {
        Text("排序方式", style = YoruType.T7)
        Spacer(Modifier.height(8.dp))
        BrowseSort.entries.forEach { mode ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickNoRipple { onSelect(mode) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    mode.label,
                    style = YoruType.T4.copy(
                        color = if (mode == current) Noir.Bone else Noir.Bone56
                    )
                )
                Spacer(Modifier.weight(1f))
                if (mode == current) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = "当前排序",
                        tint = Noir.Champagne,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Hairline()
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction("取消", onDismiss)
        }
    }
}

private val MediaScrim = Color.Black.copy(alpha = 0.62f)
private val MediaScrimOn = Color.White

@Composable
internal fun FileTile(
    entry: MediaEntry,
    selected: Boolean,
    selectionMode: Boolean,
    large: Boolean,
    isScrolling: Boolean = false,
    hdrMetaRev: Int = 0,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onShowInfo: () -> Unit
) {
    val px = BROWSE_THUMBNAIL_PX
    val cachedThumb = remember(entry.uri, entry.sizeBytes, px) {
        Thumbnails.peekCached(entry, px)
    }
    val thumbnail by produceState<File?>(
        initialValue = cachedThumb,
        entry.uri,
        entry.sizeBytes,
        isScrolling
    ) {
        if (value != null || isScrolling) return@produceState
        value = Thumbnails.await(entry, px)
    }
    val hdrKind = remember(entry.uri, entry.sizeBytes, entry.name, hdrMetaRev) {
        HdrMetaCache.resolveForBrowse(entry)
    }
    val failed = thumbnail == null && Thumbnails.isFailed(entry, px)
    val latestClick by androidx.compose.runtime.rememberUpdatedState(onClick)
    val latestLongClick by androidx.compose.runtime.rememberUpdatedState(onLongClick)
    val latestShowInfo by androidx.compose.runtime.rememberUpdatedState(onShowInfo)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Rhythm.CornerMedium))
            .background(if (selected) Noir.ChampagneSoft else Color.Transparent)
            .pointerInput(selectionMode, entry.uri) {
                detectTapGestures(
                    onTap = { latestClick() },
                    onLongPress = { latestLongClick() }
                )
            }
            .padding(6.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(if (large) 4f / 3f else 1f)
                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                .background(
                    when {
                        thumbnail != null -> Noir.Surface
                        failed -> Noir.Danger.copy(alpha = 0.10f)
                        entry.kind == MediaKind.VIDEO -> Noir.Champagne.copy(alpha = 0.07f)
                        entry.kind == MediaKind.DIR -> Noir.SurfaceRaised
                        else -> Noir.Surface
                    }
                )
                .border(
                    1.dp,
                    when {
                        thumbnail != null -> Noir.Hairline
                        failed -> Noir.Danger.copy(alpha = 0.45f)
                        entry.kind == MediaKind.VIDEO -> Noir.Champagne.copy(alpha = 0.30f)
                        else -> Noir.Hairline
                    },
                    RoundedCornerShape(Rhythm.CornerMedium)
                ),
            contentAlignment = Alignment.Center
        ) {
            val image = thumbnail
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (entry.kind == MediaKind.VIDEO) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(5.dp)
                            .size(18.dp)
                            .background(MediaScrim, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayGlyph(Modifier.size(7.dp), color = MediaScrimOn)
                    }
                }
            } else {
                FileKindGlyph(
                    entry.kind,
                    Modifier.size(if (large) 42.dp else 26.dp)
                )
            }
            if (isComicArchive(entry.name)) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                        .size(18.dp)
                        .background(MediaScrim, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.MenuBook,
                        contentDescription = "压缩包漫画",
                        tint = MediaScrimOn,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
            if (hdrKind.isHdr) {
                HdrBadge(
                    kind = hdrKind,
                    surface = HdrBadgeSurface.STAGE,
                    density = HdrBadgeDensity.MICRO,
                    shortLabel = !large,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (large) 5.dp else 4.dp)
                )
            }
            if (!selectionMode) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(36.dp)
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { latestShowInfo() })
                        }
                        .padding(5.dp),
                    contentAlignment = Alignment.TopEnd
                ) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .background(MediaScrim, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = "查看完整名称",
                            tint = MediaScrimOn,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
            if (selectionMode) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(18.dp)
                        .background(MediaScrim, CircleShape)
                        .border(
                            1.dp,
                            if (selected) Noir.Champagne else Noir.HairlineStrong,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (selected) Icons.Outlined.CheckCircle
                        else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (selected) "已选择" else "未选择",
                        tint = if (selected) Noir.Champagne else MediaScrimOn,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            entry.name,
            style = if (large) {
                YoruType.RowTitle.copy(lineHeight = 16.sp)
            } else {
                YoruType.BodySmall.copy(lineHeight = 16.sp)
            },
            color = if (selected) Noir.Bone else Noir.Bone72,
            maxLines = if (large) 3 else 2,
            overflow = TextOverflow.Ellipsis
        )
        if (large && !entry.isDirectory && entry.sizeBytes > 0) {
            Spacer(Modifier.height(2.dp))
            Text(
                Format.size(entry.sizeBytes),
                style = YoruType.Time.copy(color = Noir.Bone40)
            )
        }
    }
}

@Composable
internal fun VideoShortcut(count: Int, resume: ResumeRecord?, onClick: () -> Unit) {
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                .background(Noir.Surface)
                .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(Rhythm.CornerMedium))
                .padding(start = 14.dp, end = 12.dp, top = 13.dp, bottom = 13.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(Rhythm.CornerMedium))
                        .background(Noir.Champagne),
                    contentAlignment = Alignment.Center
                ) {
                    PlayGlyph(Modifier.size(16.dp), color = Noir.OnChampagne)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("视频流", style = YoruType.T6)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (resume != null) "$count 条 · 上次看到 ${resume.fileName}"
                        else "$count 条 · 上滑切换",
                        style = YoruType.BodySmall.copy(color = Noir.Bone40),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    Icons.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Noir.Champagne,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (resume != null && resume.durationMs > 0) {
                Spacer(Modifier.height(9.dp))
                ProgressLine(
                    progress = (resume.positionMs.toFloat() / resume.durationMs).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth().height(2.dp)
                )
            }
        }
    }
}

@Composable
internal fun ImageShortcut(count: Int, page: Int?, onClick: () -> Unit) {
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                .background(Noir.Surface)
                .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(Rhythm.CornerMedium))
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(Rhythm.CornerMedium)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Image,
                    contentDescription = null,
                    tint = Noir.Bone56,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("图片 / 漫画", style = YoruType.T6)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (page != null && page > 0) "上次读到第 ${page + 1} 页 · 继续阅读" else "$count 张 · 连续阅读",
                    style = YoruType.BodySmall.copy(color = Noir.Bone40)
                )
            }
            Icon(
                Icons.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = Noir.Champagne,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun FileRow(
    entry: MediaEntry,
    selected: Boolean,
    selectionMode: Boolean,
    isScrolling: Boolean = false,
    hdrMetaRev: Int = 0,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onShowInfo: () -> Unit
) {
    val px = BROWSE_THUMBNAIL_PX
    val cachedThumb = remember(entry.uri, entry.sizeBytes, px) {
        Thumbnails.peekCached(entry, px)
    }
    val thumbnail by produceState<File?>(
        initialValue = cachedThumb,
        entry.uri,
        entry.sizeBytes,
        isScrolling
    ) {
        if (value != null || isScrolling) return@produceState
        value = Thumbnails.await(entry, px)
    }
    val failed = thumbnail == null && Thumbnails.isFailed(entry, px)
    val latestClick by androidx.compose.runtime.rememberUpdatedState(onClick)
    val latestLongClick by androidx.compose.runtime.rememberUpdatedState(onLongClick)
    val latestShowInfo by androidx.compose.runtime.rememberUpdatedState(onShowInfo)
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) Noir.ChampagneSoft else Color.Transparent)
            .pointerInput(selectionMode, entry.uri) {
                detectTapGestures(
                    onTap = { latestClick() },
                    onLongPress = { latestLongClick() }
                )
            }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                .background(
                    when {
                        thumbnail != null -> Noir.Surface
                        failed -> Noir.Danger.copy(alpha = 0.10f)
                        entry.kind == MediaKind.VIDEO -> Noir.Champagne.copy(alpha = 0.07f)
                        entry.kind == MediaKind.IMAGE -> Noir.Surface
                        else -> Color.Transparent
                    }
                )
                .border(
                    1.dp,
                    when {
                        thumbnail != null -> Noir.Hairline
                        failed -> Noir.Danger.copy(alpha = 0.45f)
                        entry.kind == MediaKind.VIDEO -> Noir.Champagne.copy(alpha = 0.30f)
                        else -> Noir.Hairline
                    },
                    RoundedCornerShape(Rhythm.CornerMedium)
                ),
            contentAlignment = Alignment.Center
        ) {
            val image = thumbnail
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (entry.kind == MediaKind.VIDEO) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(3.dp)
                            .size(15.dp)
                            .background(MediaScrim, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayGlyph(Modifier.size(6.dp), color = MediaScrimOn)
                    }
                }
            } else {
                FileKindGlyph(entry.kind, Modifier.size(24.dp))
            }
            if (isComicArchive(entry.name)) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(3.dp)
                        .size(15.dp)
                        .background(MediaScrim, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.MenuBook,
                        contentDescription = "压缩包漫画",
                        tint = MediaScrimOn,
                        modifier = Modifier.size(8.dp)
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                style = YoruType.T4.copy(color = Noir.Bone),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            val hdrKind = remember(entry.uri, entry.sizeBytes, entry.name, hdrMetaRev) {
                HdrMetaCache.resolveForBrowse(entry)
            }
            val showSize = !entry.isDirectory && entry.sizeBytes > 0
            if (showSize || hdrKind.isHdr) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showSize) {
                        Text(
                            Format.size(entry.sizeBytes),
                            style = YoruType.Time.copy(color = Noir.Bone40)
                        )
                    }
                    if (hdrKind.isHdr) {
                        HdrBadge(
                            kind = hdrKind,
                            surface = HdrBadgeSurface.SHELL,
                            density = HdrBadgeDensity.COMPACT
                        )
                    }
                }
            }
        }
        if (selectionMode) {
            Icon(
                if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) "已选择" else "未选择",
                tint = if (selected) Noir.Champagne else Noir.Bone26,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Box(
                Modifier
                    .size(40.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { latestShowInfo() })
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = "查看完整名称",
                    tint = Noir.Bone40,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
    Hairline()
}
