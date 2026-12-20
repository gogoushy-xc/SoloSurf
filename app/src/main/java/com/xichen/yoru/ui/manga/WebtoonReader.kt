package com.xichen.yoru.ui.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * 条漫阅读器：无缝竖排（沿用旧连页骨架）。
 *
 * 竖滑连续阅读；单击唤醒/隐藏控制条；双击或双指开放大浮层（[ZoomOverlay]，由 MangaScreen 渲染）。
 * 滚动中控制条退场、页码浮标浮现由上层驱动。放大态的平移/返回仲裁在浮层内完成。
 */
@Composable
internal fun WebtoonReader(
    source: PageSource,
    page: Int,
    onPageChange: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onZoomPage: (Int, Offset) -> Unit,
    onScrollingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val count = source.pageCount
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = ReaderRules.clampPage(page, count)
    )

    val currentPage by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.firstOrNull {
                center >= it.offset && center <= it.offset + it.size
            }?.index ?: listState.firstVisibleItemIndex
        }
    }

    var lastReported by remember { mutableIntStateOf(ReaderRules.clampPage(page, count)) }

    LaunchedEffect(currentPage) {
        if (currentPage != lastReported) {
            lastReported = currentPage
            onPageChange(currentPage)
        }
    }
    LaunchedEffect(page, count) {
        val target = ReaderRules.clampPage(page, count)
        if (target != lastReported) {
            lastReported = target
            if (listState.firstVisibleItemIndex != target) listState.scrollToItem(target)
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { onScrollingChange(it) }
    }

    Box(modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
        ) {
            items(
                count = count,
                key = { index: Int -> index }
            ) { index: Int ->
                val ui = rememberPageFile(source, index)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(ui.ratio)
                        .background(Color.Black)
                ) {
                    ComicPageImage(ui, source.pageName(index), Modifier.fillMaxSize())
                    if (ui.file != null) Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(index) {
                                detectTapGestures(
                                    onTap = { onToggleChrome() },
                                    onDoubleTap = { pos ->
                                        if (size.width > 0 && size.height > 0) {
                                            onZoomPage(
                                                index,
                                                Offset(pos.x / size.width, pos.y / size.height)
                                            )
                                        }
                                    }
                                )
                            }
                            .pointerInput(index) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.changes.count { it.pressed } >= 2) {
                                            val centroid = event.calculateCentroid(useCurrent = true)
                                            if (size.width > 0 && size.height > 0) {
                                                onZoomPage(
                                                    index,
                                                    Offset(
                                                        (centroid.x / size.width).coerceIn(0f, 1f),
                                                        (centroid.y / size.height).coerceIn(0f, 1f)
                                                    )
                                                )
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                        if (event.changes.none { it.pressed }) break
                                    }
                                }
                            }
                    )
                }
            }
        }
    }
}
