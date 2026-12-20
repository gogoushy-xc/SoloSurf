package com.xichen.yoru.ui.browser

import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.BrowseScroll
import com.xichen.yoru.data.BrowseSort
import com.xichen.yoru.data.BrowseViewMode
import com.xichen.yoru.data.DeleteProgress
import com.xichen.yoru.data.DeleteSummary
import com.xichen.yoru.data.FavoriteRules
import com.xichen.yoru.data.LocalNetworkAccess
import com.xichen.yoru.data.MediaSource
import com.xichen.yoru.data.SourceErrorKind
import com.xichen.yoru.data.SourceException
import com.xichen.yoru.data.Sources
import com.xichen.yoru.data.StorageAccess
import com.xichen.yoru.data.Thumbnails
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.data.deleteResultMessage
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.model.MediaKind
import com.xichen.yoru.model.SourceRef
import com.xichen.yoru.model.SourceType
import com.xichen.yoru.ui.components.CircleIconButton
import com.xichen.yoru.ui.components.FileNameDialog
import com.xichen.yoru.ui.components.Hairline
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.components.SheetOption
import com.xichen.yoru.ui.components.SheetTitle
import com.xichen.yoru.ui.components.StagePhase
import com.xichen.yoru.ui.components.StageState
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.YoruDialog
import com.xichen.yoru.ui.components.YoruSheet
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.YoruViewModel
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.UiMetrics
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Failures
import com.xichen.yoru.util.ResumeRules
import com.xichen.yoru.util.sortEntries
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BrowserScreen(vm: YoruViewModel, screen: Screen.Browser) {
    val context = LocalContext.current
    val sourceLabel = if (screen.source.type == SourceType.SMB) "SMB" else "LOCAL"
    val connections by Yoru.connections.connections.collectAsStateWithLifecycle()
    val connection = remember(screen.source.connectionId, connections) {
        screen.source.connectionId?.let { id -> connections.firstOrNull { it.id == id } }
    }
    val records by Yoru.history.records.collectAsStateWithLifecycle()
    val mangaProgress by Yoru.manga.progress.collectAsStateWithLifecycle()
    val favorites by Yoru.favorites.items.collectAsStateWithLifecycle()
    val favorited = remember(favorites, screen.source, screen.path) {
        Yoru.favorites.contains(screen.source, screen.path)
    }

    var entries by remember { mutableStateOf<List<MediaEntry>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<SourceException?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var forceRefresh by remember { mutableStateOf(false) }
    var slow by remember { mutableStateOf(false) }
    var searchActive by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var mediaFilter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(BrowseMediaFilter.ALL) }
    var permissionBlocked by remember { mutableStateOf(false) }
    var selectionMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var selectedList by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(emptyList<String>()) }
    val selected = remember(selectedList) { selectedList.toSet() }
    fun updateSelected(next: Set<String>) { selectedList = next.toList() }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteProgress by remember { mutableStateOf<DeleteProgress?>(null) }
    var deleteTotal by remember { mutableIntStateOf(0) }
    var deleteJob by remember { mutableStateOf<Job?>(null) }
    var sortDialog by remember { mutableStateOf(false) }
    var pathSheet by remember { mutableStateOf(false) }
    var infoEntry by remember { mutableStateOf<MediaEntry?>(null) }
    val scope = rememberCoroutineScope()
    val sortMode by Yoru.browse.sort.collectAsStateWithLifecycle()
    val viewMode by Yoru.browse.view.collectAsStateWithLifecycle()
    val gridState = remember(screen.source, screen.path, viewMode, sortMode) {
        val saved = BrowseScroll.get(screen.source, screen.path, viewMode, sortMode)
        LazyGridState(
            firstVisibleItemIndex = saved?.first ?: 0,
            firstVisibleItemScrollOffset = saved?.second ?: 0
        )
    }
    var skipNextScrollSave by remember { mutableStateOf(false) }
    DisposableEffect(screen.source, screen.path, viewMode, sortMode) {
        onDispose {
            if (skipNextScrollSave) {
                skipNextScrollSave = false
            } else {
                BrowseScroll.put(
                    screen.source,
                    screen.path,
                    viewMode,
                    sortMode,
                    gridState.firstVisibleItemIndex,
                    gridState.firstVisibleItemScrollOffset
                )
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshKey++ }
    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshKey++ }

    val source: MediaSource? = remember(screen.source) {
        runCatching { Sources.forRef(screen.source) }.getOrElse {
            error = SourceException(SourceErrorKind.NOT_FOUND, it.message ?: "来源不可用。")
            null
        }
    }

    LaunchedEffect(loading, refreshKey) {
        slow = false
        if (loading) {
            delay(8_000)
            slow = true
        }
    }

    LaunchedEffect(screen.path, refreshKey) {
        val localOk = screen.source.type != SourceType.LOCAL || StorageAccess.hasAllFiles(context)
        val networkOk = screen.source.type != SourceType.SMB || LocalNetworkAccess.has(context)
        if (!localOk || !networkOk) {
            permissionBlocked = true
            loading = false
            return@LaunchedEffect
        }
        permissionBlocked = false
        if (source == null) {
            loading = false
            return@LaunchedEffect
        }
        if (!forceRefresh) {
            BrowseCache.get(screen.source, screen.path)?.let { cached ->
                entries = cached
                error = null
                loading = false
                return@LaunchedEffect
            }
        }
        forceRefresh = false
        loading = true
        error = null
        try {
            entries = withContext(Dispatchers.IO) { source.list(screen.path) }
            BrowseCache.put(screen.source, screen.path, entries.orEmpty())
            val favId = FavoriteRules.key(screen.source, screen.path)
            if (Yoru.favorites.contains(screen.source, screen.path)) {
                Yoru.favorites.clearInvalid(favId)
            }
        } catch (e: SourceException) {
            error = e
            entries = null
            if (e.kind == SourceErrorKind.NOT_FOUND && Yoru.favorites.contains(screen.source, screen.path)) {
                Yoru.favorites.markInvalid(FavoriteRules.key(screen.source, screen.path))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Failures.log("Browser·读取目录 ${screen.path}", e)
            error = SourceException(SourceErrorKind.UNKNOWN, e.message ?: "无法读取这个目录。", e)
            entries = null
        } finally {
            loading = false
        }
    }

    BackHandler(enabled = selectionMode || searchActive || pathSheet) {
        when {
            pathSheet -> pathSheet = false
            selectionMode -> {
                selectionMode = false
                updateSelected(emptySet())
            }
            else -> {
                searchActive = false
                query = ""
            }
        }
    }

    val all = entries.orEmpty()
    val sortedAll = remember(all, sortMode) { sortEntries(all, sortMode) }
    val filteredByMedia = remember(sortedAll, mediaFilter) {
        filterEntriesByMedia(sortedAll, mediaFilter)
    }
    val filtered = remember(filteredByMedia, query, searchActive) {
        if (!searchActive || query.isBlank()) filteredByMedia
        else filteredByMedia.filter { it.name.contains(query.trim(), ignoreCase = true) }
    }

    // 滚动静默预取：快速惯性滑动时不向缩略图队列派发新任务，停稳 120ms 后统一按 320px 预取，稳住 120Hz 且减少 NAS 寻道。
    LaunchedEffect(filtered, gridState) {
        if (filtered.isEmpty()) return@LaunchedEffect
        snapshotFlow { gridState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling) {
                    delay(120)
                    val first = gridState.firstVisibleItemIndex.coerceAtLeast(0)
                    val window = filtered.drop((first - 4).coerceAtLeast(0)).take(28)
                    if (window.isNotEmpty()) {
                        Thumbnails.prefetch(window, BROWSE_THUMBNAIL_PX)
                    }
                }
            }
    }

    val videos = remember(sortedAll) { sortedAll.filter { it.kind == MediaKind.VIDEO } }
    val images = remember(sortedAll) { sortedAll.filter { it.kind == MediaKind.IMAGE } }
    val hasManga = remember(images, sortedAll) {
        images.isNotEmpty() || sortedAll.any { isComicArchive(it.name) }
    }
    val showMediaFilterStrip = !selectionMode && !loading && error == null && (videos.isNotEmpty() || hasManga)
    val parentPath = remember(screen.source, screen.path) {
        if (Sources.isRoot(screen.source, screen.path)) null
        else Sources.parentOf(screen.source, screen.path)
    }
    val crumbs = remember(screen.source, screen.path) { buildCrumbs(screen.source, screen.path) }
    val allSelected = filtered.isNotEmpty() && filtered.all { it.uri in selected }

    fun clearSelection() {
        selectionMode = false
        updateSelected(emptySet())
    }

    fun applySort(mode: BrowseSort) {
        if (mode == sortMode) {
            sortDialog = false
            return
        }
        skipNextScrollSave = true
        BrowseScroll.clearPath(screen.source, screen.path)
        Yoru.browse.setSort(mode)
        sortDialog = false
    }

    fun applyView(mode: BrowseViewMode) {
        if (mode == viewMode) return
        skipNextScrollSave = true
        BrowseScroll.clearPath(screen.source, screen.path)
        Yoru.browse.setView(mode)
    }

    fun beginDelete(targets: List<MediaEntry>) {
        if (targets.isEmpty()) return
        val deletingSource = source
        if (deletingSource == null) {
            YoruMessenger.show("当前来源不可用")
            return
        }
        deleteTotal = targets.size
        deleteProgress = DeleteProgress("", 0, 0)
        deleteJob = scope.launch {
            var lastProgress = DeleteProgress("", 0, 0)
            var summary: DeleteSummary? = null
            var cancelled = false
            var failure: String? = null
            try {
                summary = deletingSource.delete(targets) { progress ->
                    lastProgress = progress
                    deleteProgress = progress
                }
            } catch (e: CancellationException) {
                cancelled = true
            } catch (t: Exception) {
                Failures.log("Browser·删除任务", t)
                failure = t.message ?: "删除失败"
            } finally {
                deleteProgress = null
                deleteJob = null
                clearSelection()
                BrowseCache.clearPrefix(screen.source, screen.path)
                if (screen.source.type == SourceType.SMB) {
                    com.xichen.yoru.data.SmbSource.invalidateListCache(screen.source.connectionId)
                }
                BrowseScroll.clearPath(screen.source, screen.path)
                forceRefresh = true
                refreshKey++
                scope.launch { gridState.scrollToItem(0) }

                val doneSummary = summary
                if (!cancelled && failure == null && doneSummary != null && doneSummary.deleted > 0 && doneSummary.failed == 0) {
                    val uris = targets.map { it.uri }.toSet()
                    val folderPaths = targets.filter { it.isDirectory }
                        .map { it.path.trimEnd('/') }
                        .toSet()
                    Yoru.history.removeMatching { record ->
                        ResumeRules.shouldDropHistory(record, uris, folderPaths, screen.source)
                    }
                }

                YoruMessenger.show(
                    deleteResultMessage(
                        cancelled = cancelled,
                        cancelledDeleted = lastProgress.deleted,
                        failure = failure,
                        summary = summary
                    )
                )
            }
        }
    }
    val folderTitle = FavoriteRules.folderName(screen.source, screen.path)

    Box(Modifier.fillMaxSize().background(Noir.Black)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = 1000.dp)
                        .fillMaxWidth()
                        .padding(horizontal = UiMetrics.gutter())
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = Rhythm.S2, bottom = Rhythm.S1),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (selectionMode) "已选 ${selected.size} 项" else folderTitle,
                            style = YoruType.T5Medium.copy(color = Noir.Bone),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!selectionMode) {
                            CircleIconButton(
                                icon = if (favorited) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                contentDescription = if (favorited) "取消收藏当前文件夹" else "收藏当前文件夹",
                                onClick = {
                                    Yoru.favorites.toggle(
                                        screen.source,
                                        screen.path,
                                        FavoriteRules.folderName(screen.source, screen.path),
                                        FavoriteRules.sourceLabel(screen.source, connection?.displayName),
                                        Sources.displayPath(screen.source, screen.path)
                                    )
                                },
                                size = 38.dp,
                                iconSize = 19.dp,
                                tint = if (favorited) Noir.Champagne else Noir.Bone56
                            )
                        }
                    }
                    if (!selectionMode) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Breadcrumbs(
                                source = screen.source,
                                path = screen.path,
                                onNavigate = { target ->
                                    if (!vm.popToBrowser(screen.source, target)) {
                                        vm.push(Screen.Browser(screen.source, target))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (screen.source.type == SourceType.SMB && connection != null) {
                                Spacer(Modifier.width(8.dp))
                                TextAction("换共享", {
                                    vm.push(Screen.SharePicker(connection.id))
                                })
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    } else {
                        Spacer(Modifier.height(6.dp))
                    }
                    Hairline(color = Noir.Hairline)
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    permissionBlocked -> {
                        val isLocal = screen.source.type == SourceType.LOCAL
                        StageState(
                            phase = StagePhase.OFFLINE,
                            title = if (isLocal) "需要存储权限" else "需要本地网络权限",
                            message = if (isLocal) {
                                "Android 11 起浏览本机任意目录需要「所有文件访问」权限。请在系统设置中允许独映访问文件后重试。"
                            } else {
                                "Android 17 起访问 SMB 等局域网设备需要「访问本地网络设备」权限。请在系统弹窗中允许后重试。"
                            },
                            retryLabel = "去授权",
                            onRetry = {
                                if (isLocal) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        permissionLauncher.launch(StorageAccess.requestIntent(context))
                                    } else {
                                        runtimeLauncher.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                                    }
                                } else {
                                    runtimeLauncher.launch(LocalNetworkAccess.permissionName())
                                }
                            },
                            secondaryLabel = "重试",
                            onSecondary = { refreshKey++ }
                        )
                    }
                    loading -> {
                        StageState(
                            phase = if (slow) StagePhase.SLOW else StagePhase.LOADING,
                            onRetry = {
                                forceRefresh = true
                                refreshKey++
                            },
                            onBack = { vm.pop() }
                        )
                    }
                    error != null -> {
                        val currentError = error
                        StageState(
                            phase = StagePhase.ERROR,
                            message = currentError?.message,
                            onRetry = { refreshKey++ },
                            secondaryLabel = if (screen.source.type == SourceType.SMB) "换共享" else null,
                            onSecondary = if (screen.source.type == SourceType.SMB && connection != null) {
                                {
                                    vm.push(Screen.SharePicker(connection.id))
                                }
                            } else null
                        )
                    }
                    else -> {
                        BrowserContent(
                            source = screen.source,
                            path = screen.path,
                            entries = filtered,
                            videos = videos,
                            images = images,
                            records = records,
                            mangaProgress = mangaProgress,
                            searchActive = searchActive,
                            query = query,
                            parentPath = parentPath,
                            sourceLabel = sourceLabel,
                            viewMode = viewMode,
                            gridState = gridState,
                            selectionMode = selectionMode,
                            selected = selected,
                            onToggleSelect = { entry ->
                                updateSelected(
                                    if (entry.uri in selected) selected - entry.uri else selected + entry.uri
                                )
                            },
                            onSelect = { entry ->
                                searchActive = false
                                query = ""
                                selectionMode = true
                                updateSelected(selected + entry.uri)
                            },
                            onOpenFolder = { entry -> vm.push(Screen.Browser(screen.source, entry.path)) },
                            onOpenVideo = { entry ->
                                val idx = videos.indexOfFirst { it.uri == entry.uri }.coerceAtLeast(0)
                                vm.openFeed(screen.source, screen.path, videos, idx)
                            },
                            onOpenImage = { entry ->
                                val idx = images.indexOfFirst { it.uri == entry.uri }.coerceAtLeast(0)
                                vm.push(
                                    Screen.Manga(
                                        screen.source,
                                        screen.path,
                                        images,
                                        idx,
                                        initialDirection = com.xichen.yoru.data.ComicDirection.WEBTOON
                                    )
                                )
                            },
                            onOpenArchive = { entry ->
                                vm.push(
                                    Screen.Manga(
                                        source = screen.source,
                                        dirPath = screen.path,
                                        images = emptyList(),
                                        startIndex = 0,
                                        archive = entry
                                    )
                                )
                            },
                            onOpenImageFeed = {
                                val start = images.firstOrNull()?.let { Yoru.manga.pageFor(it.uri) }
                                    ?.coerceIn(0, (images.size - 1).coerceAtLeast(0)) ?: 0
                                vm.push(
                                    Screen.Manga(
                                        screen.source,
                                        screen.path,
                                        images,
                                        start,
                                        initialDirection = com.xichen.yoru.data.ComicDirection.WEBTOON
                                    )
                                )
                            },
                            onPlayAll = {
                                val videoUris = videos.map { it.uri }.toSet()
                                val latestUri = records
                                    .filter { it.mediaUri in videoUris && it.isResumable }
                                    .maxByOrNull { it.timestamp }
                                    ?.mediaUri
                                val idx = if (latestUri != null) {
                                    videos.indexOfFirst { it.uri == latestUri }.coerceAtLeast(0)
                                } else 0
                                vm.openFeed(screen.source, screen.path, videos, idx)
                            },
                            onUp = {
                                if (parentPath != null) vm.upOneLevel(screen.source, parentPath)
                            },
                            onShowInfo = { infoEntry = it },
                            onUnsupported = { YoruMessenger.show("暂不支持播放该文件类型") }
                        )
                    }
                }
            }

            // 底部单手媒体筛选胶囊（紧贴拇指工具栏上方）
            if (showMediaFilterStrip && !searchActive) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Noir.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        Modifier
                            .widthIn(max = 1000.dp)
                            .fillMaxWidth()
                            .padding(horizontal = UiMetrics.gutter(), vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BrowseMediaFilter.entries.forEach { mode ->
                            val active = mediaFilter == mode
                            val pillShape = CircleShape
                            Pressable(onClick = { mediaFilter = mode }) {
                                Box(
                                    Modifier
                                        .clip(pillShape)
                                        .background(if (active) Noir.Champagne else Noir.Surface)
                                        .border(
                                            Rhythm.Hairline,
                                            if (active) Noir.Champagne else Noir.Hairline,
                                            pillShape
                                        )
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        mode.label,
                                        style = YoruType.T1.copy(
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (active) Noir.OnChampagne else Noir.Bone56
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (searchActive && !selectionMode) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Noir.Surface)
                        .padding(horizontal = UiMetrics.gutter(), vertical = 8.dp)
                ) {
                    SearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onClear = { query = "" }
                    )
                }
            }

            // 底部单手拇指操作条（返回 / 路径跳层 / 搜索 / 排序 / 视图 / 多选）
            Column(Modifier.fillMaxWidth().background(Noir.Black)) {
                Hairline()
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier
                            .widthIn(max = 1000.dp)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = UiMetrics.gutter(), vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Pressable(
                                onClick = {
                                    when {
                                        selectionMode -> clearSelection()
                                        searchActive -> {
                                            searchActive = false
                                            query = ""
                                        }
                                        else -> vm.pop()
                                    }
                                }
                            ) {
                                Row(
                                    Modifier
                                        .clip(RoundedCornerShape(Rhythm.CornerSmall))
                                        .background(Noir.Surface)
                                        .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerSmall))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (selectionMode) "取消" else "返回",
                                        style = YoruType.T3.copy(color = Noir.Bone)
                                    )
                                }
                            }
                            if (!selectionMode && crumbs.size > 1) {
                                Pressable(onClick = { pathSheet = true }) {
                                    Row(
                                        Modifier
                                            .clip(RoundedCornerShape(Rhythm.CornerSmall))
                                            .background(Noir.Surface)
                                            .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerSmall))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "路径 ▴",
                                            style = YoruType.T3.copy(color = Noir.Champagne)
                                        )
                                    }
                                }
                            }
                        }

                        if (selectionMode) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                if (filtered.isNotEmpty()) {
                                    TextAction(if (allSelected) "取消全选" else "全选", {
                                        updateSelected(
                                            if (allSelected) emptySet() else filtered.map { it.uri }.toSet()
                                        )
                                    })
                                }
                                TextAction(
                                    "删除 (${selected.size})",
                                    { if (selected.isNotEmpty()) confirmDelete = true },
                                    color = if (selected.isEmpty()) Noir.Bone40 else Noir.Danger
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CircleIconButton(
                                    icon = if (searchActive) Icons.Outlined.Close else Icons.Outlined.Search,
                                    contentDescription = if (searchActive) "关闭搜索" else "搜索",
                                    onClick = {
                                        searchActive = !searchActive
                                        if (!searchActive) query = ""
                                    },
                                    size = 38.dp,
                                    iconSize = 18.dp,
                                    tint = if (searchActive) Noir.Champagne else Noir.Bone56
                                )
                                CircleIconButton(
                                    icon = Icons.Outlined.SwapVert,
                                    contentDescription = "排序 · ${sortMode.label}",
                                    onClick = { sortDialog = true },
                                    size = 38.dp,
                                    iconSize = 18.dp,
                                    tint = Noir.Bone56
                                )
                                CircleIconButton(
                                    icon = when (viewMode) {
                                        BrowseViewMode.LIST -> Icons.Outlined.List
                                        BrowseViewMode.SMALL_ICONS -> Icons.Outlined.GridOn
                                        BrowseViewMode.LARGE_ICONS -> Icons.Outlined.Apps
                                    },
                                    contentDescription = "视图 · ${viewMode.label}",
                                    onClick = {
                                        applyView(
                                            when (viewMode) {
                                                BrowseViewMode.LIST -> BrowseViewMode.SMALL_ICONS
                                                BrowseViewMode.SMALL_ICONS -> BrowseViewMode.LARGE_ICONS
                                                BrowseViewMode.LARGE_ICONS -> BrowseViewMode.LIST
                                            }
                                        )
                                    },
                                    size = 38.dp,
                                    iconSize = 18.dp,
                                    tint = Noir.Bone56
                                )
                                if (filtered.isNotEmpty()) {
                                    Spacer(Modifier.width(4.dp))
                                    TextAction("选择", {
                                        searchActive = false
                                        query = ""
                                        selectionMode = true
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }

        if (pathSheet) {
            YoruSheet(visible = true, onDismiss = { pathSheet = false }, dialog = true) {
                SheetTitle(
                    title = "路径跳层",
                    subtitle = Sources.displayPath(screen.source, screen.path)
                )
                crumbs.forEachIndexed { index, (label, target) ->
                    val current = index == crumbs.lastIndex
                    SheetOption(
                        label = label,
                        selected = current,
                        index = (index + 1).toString().padStart(2, '0'),
                        onClick = {
                            pathSheet = false
                            if (!current && !vm.popToBrowser(screen.source, target)) {
                                vm.push(Screen.Browser(screen.source, target))
                            }
                        }
                    )
                }
            }
        }

        infoEntry?.let { entry ->
            FileNameDialog(
                name = entry.name,
                location = Sources.displayPath(screen.source, screen.path),
                onDismiss = { infoEntry = null }
            )
        }

        if (sortDialog) {
            SortDialog(
                current = sortMode,
                onSelect = { applySort(it) },
                onDismiss = { sortDialog = false }
            )
        }

        if (confirmDelete && selected.isNotEmpty()) {
            val targets = filtered.filter { it.uri in selected }
            val folders = targets.count { it.isDirectory }
            val files = targets.size - folders
            YoruDialog(onDismiss = { confirmDelete = false }) {
                Text(
                    "删除 ${targets.size} 项？",
                    style = YoruType.T7
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (folders > 0) {
                        "包含 $files 个文件、$folders 个文件夹。文件夹内的全部内容会一并删除，且无法恢复。"
                    } else {
                        "包含 $files 个文件，删除后无法恢复。"
                    },
                    style = YoruType.Body.copy(color = Noir.Bone56)
                )
                Spacer(Modifier.height(22.dp))
                Hairline()
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextAction("取消", { confirmDelete = false })
                    Spacer(Modifier.width(26.dp))
                    TextAction(
                        "删除",
                        {
                            confirmDelete = false
                            beginDelete(targets)
                        },
                        color = Noir.Danger
                    )
                }
            }
        }

        deleteProgress?.let { progress ->
            YoruDialog(onDismiss = {}) {
                Text(
                    "正在删除",
                    style = YoruType.T7
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "本次选择 $deleteTotal 项 · 已删除 ${progress.deleted} 项 · 失败 ${progress.failed} 项",
                    style = YoruType.Body.copy(color = Noir.Bone56)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    progress.currentName.ifBlank { "准备中…" },
                    style = YoruType.Time.copy(color = Noir.Bone40),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(22.dp))
                Hairline()
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextAction(
                        "取消",
                        { deleteJob?.cancel() },
                        color = Noir.Bone56
                    )
                }
            }
        }
    }
}

private object BrowseCache {
    private const val TTL_MS = 20_000L
    private const val MAX_ENTRIES = 64
    private val items = object : LinkedHashMap<String, Pair<Long, List<MediaEntry>>>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Pair<Long, List<MediaEntry>>>?
        ): Boolean = size > MAX_ENTRIES
    }

    private fun key(source: SourceRef, path: String): String =
        "${source.type}|${source.connectionId}|${source.shareName}|${path.trimEnd('/')}"

    @Synchronized
    fun get(source: SourceRef, path: String): List<MediaEntry>? {
        val k = key(source, path)
        val hit = items[k] ?: return null
        if (SystemClock.elapsedRealtime() - hit.first > TTL_MS) {
            items.remove(k)
            return null
        }
        return hit.second
    }

    @Synchronized
    fun put(source: SourceRef, path: String, list: List<MediaEntry>) {
        items[key(source, path)] = SystemClock.elapsedRealtime() to list
    }

    @Synchronized
    fun clearPrefix(source: SourceRef, path: String) {
        val prefix = key(source, path)
        val it = items.keys.iterator()
        while (it.hasNext()) {
            val k = it.next()
            if (k == prefix || k.startsWith("$prefix/")) it.remove()
        }
    }
}
