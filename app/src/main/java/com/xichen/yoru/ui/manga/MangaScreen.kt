package com.xichen.yoru.ui.manga

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.xichen.yoru.Yoru
import com.xichen.yoru.data.ComicDirection
import com.xichen.yoru.data.ComicIds
import com.xichen.yoru.data.ComicRecord
import com.xichen.yoru.data.ComicSources
import com.xichen.yoru.data.SourceException
import com.xichen.yoru.data.Sources
import com.xichen.yoru.data.YoruMessenger
import com.xichen.yoru.ui.components.FileNameDialog
import com.xichen.yoru.ui.nav.KeepScreenOn
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.YoruViewModel
import com.xichen.yoru.ui.player.VideoGestureState
import com.xichen.yoru.util.Failures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 源加载四态（docs/06 §6）：加载 / 空 / 错误 / 就绪。慢加载由 [MangaScreen] 的计时器叠加。 */
private sealed interface LoadState {
    data object Loading : LoadState
    data class Empty(val archive: Boolean) : LoadState
    data class Error(val error: Throwable) : LoadState
    data class Ready(val source: PageSource, val title: String) : LoadState
}

/**
 * 漫画模式入口（W2 基础包）。
 *
 * archive 非空走压缩包漫画（ComicSources.open 传该 entry），为空走文件夹漫画（现有 images 列表）。
 * 方向三态（右开/左开/条漫）替代旧连页/单页：全局默认在设置，按本记忆覆盖全局。
 * 进度翻页即写、退出即存；预取后 2 页；缩放复用视频手势基建，放大态锁定翻页、返回键先退缩放。
 *
 * 集成约定（主会话补齐）：
 * - Screen.Manga.archive: MediaEntry?（W3a）；
 * - Yoru.settings.current.comicDefaultDirection: ComicDirection（主会话）；
 * - ComicSources.open(access, entry, cacheRoot)（W1），access 取 Sources.forRef(source)。
 */
@Composable
fun MangaScreen(vm: YoruViewModel, screen: Screen.Manga) {
    val archive = screen.archive
    val isArchive = archive != null
    val cacheRoot = remember { Yoru.context.cacheDir }
    val access = remember(screen.source) { Sources.forRef(screen.source) }

    val sourceId = remember(screen.source, screen.dirPath, archive) {
        val connection = screen.source.connectionId?.let { Yoru.connections.get(it) }
        val path = archive?.path ?: screen.dirPath
        ComicIds.of(
            type = screen.source.type,
            host = connection?.host,
            share = connection?.shareName ?: screen.source.shareName,
            path = path
        )
    }
    val folderTitle = remember(screen.dirPath) {
        screen.dirPath.trimEnd('/').substringAfterLast('/').ifBlank { "漫画" }
    }

    // ---- 源加载（压缩包索引在 IO；取消安全，用毕 close）----
    var reload by remember { mutableIntStateOf(0) }
    val load by produceState<LoadState>(LoadState.Loading, sourceId, reload) {
        value = LoadState.Loading
        value = try {
            withContext(Dispatchers.IO) {
                if (archive != null) {
                    val comic = ComicSources.open(archive, cacheRoot, Yoru.comicCache)
                    if (!currentCoroutineContext().isActive) {
                        comic.close()
                        throw CancellationException()
                    }
                    if (comic.pageCount == 0) {
                        comic.close()
                        LoadState.Empty(true)
                    } else {
                        LoadState.Ready(ArchivePageSource(comic), comic.title)
                    }
                } else if (screen.images.isEmpty()) {
                    LoadState.Empty(false)
                } else {
                    LoadState.Ready(FolderPageSource(screen.images, folderTitle), folderTitle)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SourceException) {
            if (isArchive && e.kind == com.xichen.yoru.data.SourceErrorKind.NOT_FOUND &&
                e.message == com.xichen.yoru.data.ComicErrors.EMPTY
            ) {
                LoadState.Empty(true)
            } else {
                Failures.log("ComicReader·打开源", e)
                LoadState.Error(e)
            }
        } catch (e: Exception) {
            Failures.log("ComicReader·打开源", e)
            LoadState.Error(e)
        }
    }

    // 就绪源用毕 close：reload 替换或退出屏幕都会触发 onDispose。
    DisposableEffect(load) {
        val ready = load as? LoadState.Ready
        onDispose { ready?.source?.close() }
    }

    // 压缩包索引 5 秒慢加载（图片解码 4 秒在 rememberPageFile 内）。
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(load, reload) {
        slow = false
        if (isArchive && load is LoadState.Loading) {
            delay(5_000)
            if (load is LoadState.Loading) slow = true
        }
    }

    // ---- 方向与页码（按本记忆覆盖全局默认）----
    val globalDefault = Yoru.settings.current.comicDefaultDirection
    var direction by remember(sourceId) {
        mutableStateOf(
            screen.initialDirection
                ?: ReaderRules.resolveDirection(Yoru.manga.directionFor(sourceId), globalDefault)
        )
    }
    var page by remember(sourceId) {
        mutableIntStateOf(
            ReaderRules.initialPage(
                startIndex = screen.startIndex,
                isArchive = screen.archive != null,
                savedPage = Yoru.manga.pageForSource(sourceId)
            )
        )
    }

    // ---- 缩放（横翻内联与条漫浮层共用一份状态）----
    val zoom = remember { VideoGestureState() }
    var zoomFocus by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    var webtoonZoomPage by remember { mutableStateOf<Int?>(null) }
    val zoomed = zoom.isZoomed || webtoonZoomPage != null

    // ---- 控制条 ----
    var chromeVisible by remember { mutableStateOf(false) }
    var chromeTick by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    // 顶栏标题点开的全名弹窗；null 表示关闭。
    var infoTitle by remember { mutableStateOf<String?>(null) }
    val chromeShown = chromeVisible && !zoomed
    fun toggleChrome() {
        chromeVisible = !chromeVisible
        chromeTick++
    }
    LaunchedEffect(chromeVisible, chromeTick, zoomed, scrubbing) {
        if (chromeVisible && !zoomed && !scrubbing) {
            delay(3_200)
            chromeVisible = false
        }
    }

    // ---- 条漫滚动浮标 ----
    var scrolling by remember { mutableStateOf(false) }
    var pagePill by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(scrolling, page, chromeShown) {
        if (scrolling && !chromeShown) {
            pagePill = page
        } else if (!scrolling && pagePill != null) {
            delay(1_200)
            pagePill = null
        }
    }

    // ---- 首次进入横翻的热区提示（1.6 秒淡出一次）----
    var hintDone by remember(sourceId) { mutableStateOf(false) }
    val ready = load as? LoadState.Ready
    val showHint = direction.isPaged && !hintDone && ready != null && !zoomed
    LaunchedEffect(showHint) {
        if (showHint) {
            delay(1_600)
            hintDone = true
        }
    }
    val hintAlpha by animateFloatAsState(
        targetValue = if (showHint) 0.6f else 0f,
        animationSpec = tween(if (showHint) 200 else 1_600),
        label = "edge-hint"
    )

    // ---- 返回键先退缩放，再退页（未放大时由 YoruRoot 统一 pop）----
    BackHandler(enabled = zoomed) {
        if (zoom.isZoomed) zoom.resetZoom()
        webtoonZoomPage = null
        chromeVisible = true
        chromeTick++
    }

    KeepScreenOn()

    // ---- 翻页即写 + 预取后 2 页 ----
    LaunchedEffect(ready?.source, page, direction) {
        val source = ready?.source ?: return@LaunchedEffect
        val count = source.pageCount
        val clamped = ReaderRules.clampPage(page, count)
        if (screen.saveProgress) {
            Yoru.manga.saveProgress(
                ComicRecord(
                    sourceId = sourceId,
                    title = source.title,
                    page = clamped,
                    pageCount = count,
                    direction = direction,
                    timestamp = System.currentTimeMillis(),
                    sourceType = screen.source.type,
                    connectionId = screen.source.connectionId,
                    shareName = screen.source.shareName,
                    path = archive?.path ?: screen.dirPath,
                    archive = isArchive
                )
            )
        }
        for (offset in 1..2) {
            val target = clamped + offset
            if (target < count) {
                launch(Dispatchers.IO) {
                    try {
                        source.pageFile(target)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Failures.log("ComicReader·预取页面", e)
                    }
                }
            }
        }
    }

    // ---- 退出即存（取最新页码/方向/源）----
    val latestPage by rememberUpdatedState(page)
    val latestDirection by rememberUpdatedState(direction)
    val latestReady by rememberUpdatedState(ready)
    DisposableEffect(sourceId, screen.saveProgress) {
        onDispose {
            val source = latestReady?.source
            if (screen.saveProgress && source != null) {
                Yoru.manga.saveProgress(
                    ComicRecord(
                        sourceId = sourceId,
                        title = source.title,
                        page = ReaderRules.clampPage(latestPage, source.pageCount),
                        pageCount = source.pageCount,
                        direction = latestDirection,
                        timestamp = System.currentTimeMillis(),
                        sourceType = screen.source.type,
                        connectionId = screen.source.connectionId,
                        shareName = screen.source.shareName,
                        path = archive?.path ?: screen.dirPath,
                        archive = isArchive
                    )
                )
            }
        }
    }

    fun changeDirection(next: ComicDirection) {
        if (next == direction) return
        direction = next
        zoom.resetZoom()
        webtoonZoomPage = null
        if (screen.saveProgress) Yoru.manga.saveDirection(sourceId, next)
        chromeVisible = true
        chromeTick++
    }

    val showFlow = !isArchive && screen.saveProgress
    val onFlow: () -> Unit = {
        // 图片流已并入阅读器：流浏览=切到条漫（竖滑）模式，定位当前页。
        changeDirection(ComicDirection.WEBTOON)
    }

    val landscape =
        LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (val state = load) {
            LoadState.Loading -> {
                if (slow && isArchive) {
                    StageSlow(
                        title = "仍在读取压缩包",
                        reason = "压缩包索引较慢，可以重试，或先返回上一层。",
                        onRetry = { reload++ },
                        onBack = { vm.pop() },
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp)
                    )
                } else {
                    StageLoading(
                        label = if (isArchive) "正在读取压缩包" else "正在解码页面",
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
            is LoadState.Empty -> StageEmpty(
                text = if (state.archive) ComicErrors.EMPTY_ARCHIVE else ComicErrors.EMPTY_FOLDER,
                hint = "返回上一层选择其它漫画。",
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp)
            )
            is LoadState.Error -> StageError(
                title = ComicErrors.openTitle(isArchive),
                reason = ComicErrors.reason(state.error),
                onRetry = { reload++ },
                onBack = { vm.pop() },
                modifier = Modifier.align(Alignment.Center)
            )
            is LoadState.Ready -> {
                val source = state.source
                LaunchedEffect(source.pageCount) {
                    page = ReaderRules.clampPage(page, source.pageCount)
                }
                if (direction == ComicDirection.WEBTOON) {
                    WebtoonReader(
                        source = source,
                        page = page,
                        onPageChange = { page = it },
                        onToggleChrome = { toggleChrome() },
                        onZoomPage = { index, focus ->
                            zoomFocus = focus
                            webtoonZoomPage = index
                            chromeVisible = false
                        },
                        onScrollingChange = { scrolling = it },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    PagedReader(
                        source = source,
                        direction = direction,
                        page = page,
                        onPageChange = { page = it },
                        onToggleChrome = { toggleChrome() },
                        zoom = zoom,
                        onZoomChanged = {
                            chromeVisible = !zoom.isZoomed
                            chromeTick++
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                AnimatedVisibility(
                    visible = chromeShown,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(140))
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(if (landscape) 150.dp else 210.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.88f),
                                            Color.Black.copy(alpha = 0.45f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        ReaderTopBar(
                            title = state.title,
                            page = ReaderRules.clampPage(page, source.pageCount),
                            pageCount = source.pageCount,
                            direction = direction,
                            onDirection = { changeDirection(it) },
                            onBack = { vm.pop() },
                            onShowInfo = { infoTitle = state.title },
                            showFlow = showFlow,
                            onFlow = onFlow,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        if (direction == ComicDirection.WEBTOON) {
                            WebtoonProgress(
                                page = ReaderRules.clampPage(page, source.pageCount),
                                pageCount = source.pageCount,
                                onPage = { page = it; chromeTick++ },
                                onDraggingChange = { dragging ->
                                    scrubbing = dragging
                                    if (!dragging) chromeTick++
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight()
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .padding(end = 4.dp, top = 72.dp, bottom = 24.dp)
                            )
                        }
                        if (direction.isPaged) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(if (landscape) 96.dp else 150.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.72f),
                                                Color.Black.copy(alpha = 0.9f)
                                            )
                                        )
                                    )
                            )
                            ReaderBottomSlider(
                                page = ReaderRules.clampPage(page, source.pageCount),
                                pageCount = source.pageCount,
                                onPage = { page = it; chromeTick++ },
                                onDraggingChange = { dragging ->
                                    scrubbing = dragging
                                    if (!dragging) chromeTick++
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .widthIn(max = 760.dp)
                                    .navigationBarsPadding()
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                            )
                        }
                    }
                }

                if (pagePill != null && !chromeShown && direction == ComicDirection.WEBTOON) {
                    PagePill(
                        page = ReaderRules.clampPage(page, source.pageCount),
                        pageCount = source.pageCount,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 22.dp)
                    )
                }

                if (hintAlpha > 0.01f && direction.isPaged) {
                    EdgeHint(direction, Modifier.graphicsLayer(alpha = hintAlpha))
                }

                webtoonZoomPage?.let { index ->
                    ZoomOverlay(
                        source = source,
                        index = index,
                        focus = zoomFocus,
                        zoom = zoom,
                        onClose = {
                            webtoonZoomPage = null
                            zoom.resetZoom()
                            chromeVisible = true
                            chromeTick++
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                infoTitle?.let { title ->
                    FileNameDialog(
                        name = title,
                        location = Sources.displayPath(screen.source, screen.dirPath),
                        onDismiss = { infoTitle = null }
                    )
                }
            }
        }
    }
}
