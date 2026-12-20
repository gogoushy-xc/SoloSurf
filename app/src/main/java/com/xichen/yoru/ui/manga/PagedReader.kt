package com.xichen.yoru.ui.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.xichen.yoru.data.ComicDirection
import com.xichen.yoru.ui.player.VideoGestureState

/**
 * 横翻阅读器（右开 / 左开）。
 *
 * 左右 20% 边缘单击翻页（方向感知），中央 60% 唤醒控制条，横滑由 HorizontalPager 接管
 * （右开 reverseLayout，从右往左读）。双击 2x / 复原、捏合 1–5x 复用 [VideoGestureState]；
 * 放大态锁定翻页（userScrollEnabled=false，单击分区失效，拖动=平移）。
 * 控制条、页码滑杆、热区提示由 [MangaScreen] 统一浮在本层之上。
 */
@Composable
internal fun PagedReader(
    source: PageSource,
    direction: ComicDirection,
    page: Int,
    onPageChange: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    zoom: VideoGestureState,
    onZoomChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    val count = source.pageCount
    val pagerState = rememberPagerState(
        initialPage = ReaderRules.clampPage(page, count)
    ) { count }

    // lastReported 区分「用户翻页上报」与「外部跳页（滑杆/方向切换）」，避免互相滚动回弹。
    var lastReported by remember { mutableIntStateOf(ReaderRules.clampPage(page, count)) }

    LaunchedEffect(pagerState.settledPage) {
        val settled = pagerState.settledPage
        if (settled != lastReported) {
            lastReported = settled
            onPageChange(settled)
        }
    }
    LaunchedEffect(page, count) {
        val target = ReaderRules.clampPage(page, count)
        if (target != lastReported) {
            lastReported = target
            if (pagerState.currentPage != target) pagerState.scrollToPage(target)
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        if (zoom.isZoomed) {
            zoom.resetZoom()
            onZoomChanged()
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize().background(Color.Black),
        reverseLayout = direction == ComicDirection.RIGHT,
        userScrollEnabled = !zoom.isZoomed,
        beyondViewportPageCount = 1
    ) { p ->
        val ui = rememberPageFile(source, p)
        val active = p == pagerState.currentPage
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            ComicPageImage(
                ui = ui,
                contentDescription = source.pageName(p),
                modifier = Modifier.fillMaxSize(),
                imageModifier = if (active) {
                    Modifier.graphicsLayer(
                        scaleX = zoom.scale,
                        scaleY = zoom.scale,
                        translationX = zoom.offset.x,
                        translationY = zoom.offset.y
                    )
                } else Modifier
            )
            // 仅在图片就绪时挂全屏手势层，避免遮挡失败/慢加载态的「重试」按钮。
            if (active && ui.file != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .comicZoom(zoom, enabled = true, onZoomChanged = onZoomChanged)
                        .pointerInput(direction, zoom.isZoomed, p, count) {
                            detectTapGestures(
                                onTap = { pos ->
                                    // 放大态锁定翻页：边缘单击失效（design §5-3）。
                                    if (!zoom.isZoomed && size.width > 0) {
                                        when (ReaderRules.tapZone(pos.x / size.width, direction)) {
                                            TapZone.PREV -> onPageChange(ReaderRules.clampPage(p - 1, count))
                                            TapZone.NEXT -> onPageChange(ReaderRules.clampPage(p + 1, count))
                                            TapZone.CONTROLS -> onToggleChrome()
                                        }
                                    }
                                },
                                onDoubleTap = { pos ->
                                    if (zoom.isZoomed) zoom.resetZoom() else zoomToTap(zoom, pos)
                                    onZoomChanged()
                                }
                            )
                        }
                )
            }
        }
    }
}