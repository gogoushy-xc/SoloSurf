package com.xichen.yoru.ui.manga

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.data.ComicDirection
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.YoruSlider
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.player.VideoGestureState
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Failures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** 单页取页结果：等待给指示、慢加载给提示、失败给原因和重试，不留纯黑屏。 */
class PageFileUi(
    val file: File?,
    val ratio: Float,
    val failed: Boolean,
    val slow: Boolean,
    val onRetry: () -> Unit
)

/**
 * 取页 + 解码的状态钩子，横翻与条漫共用。
 *
 * 图片解码超过 4 秒（docs/06 §6.1）追加慢加载提示；协程随页离开视口取消，
 * CancellationException 原样抛出，不被 runCatching 吞掉。
 */
@Composable
fun rememberPageFile(source: PageSource, index: Int): PageFileUi {
    var retry by remember(source, index) { mutableIntStateOf(0) }
    var file by remember(source, index) { mutableStateOf<File?>(null) }
    var ratio by remember(source, index) { mutableFloatStateOf(0.7f) }
    var failed by remember(source, index) { mutableStateOf(false) }
    var slow by remember(source, index) { mutableStateOf(false) }

    LaunchedEffect(source, index, retry) {
        file = null
        failed = false
        slow = false
        val timer = launch {
            delay(4_000)
            if (file == null && !failed) slow = true
        }
        try {
            val decoded = source.pageFile(index)
            ratio = pageRatio(decoded)
            file = decoded
            slow = false
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            failed = true
            slow = false
            Failures.log("ComicReader·解码页面", e)
        } finally {
            timer.cancel()
        }
    }
    return PageFileUi(file, ratio, failed, slow) { retry++ }
}

/** 页内容渲染：加载 / 慢加载 / 失败 / 图片。舞台恒暗，文字走 forStage 后的 Noir。 */
@Composable
fun ComicPageImage(
    ui: PageFileUi,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        val file = ui.file
        when {
            file != null -> AsyncImage(
                model = file,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().then(imageModifier)
            )
            ui.failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    ComicErrors.PAGE_FAILED,
                    style = YoruType.T2.copy(color = Noir.Bone72)
                )
                Spacer(Modifier.height(8.dp))
                TextAction("重试", ui.onRetry, color = Noir.Champagne)
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    color = Noir.Bone72,
                    strokeWidth = 1.5.dp,
                    trackColor = Noir.Bone08
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    if (ui.slow) "解码较慢，可以重试" else "正在解码页面",
                    style = YoruType.MetaDim.copy(letterSpacing = 0.sp, color = Noir.Bone40)
                )
                if (ui.slow) {
                    Spacer(Modifier.height(8.dp))
                    TextAction("重试", ui.onRetry, color = Noir.Champagne)
                }
            }
        }
    }
}

/** 加载态：32dp 细环（1.5dp 描边，ink 色）+ 9sp 字距标签。 */
@Composable
fun StageLoading(label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            color = Noir.Bone72,
            strokeWidth = 1.5.dp,
            trackColor = Noir.Bone08
        )
        if (label.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            Text(
                label,
                style = YoruType.MetaDim.copy(letterSpacing = 0.sp, color = Noir.Bone40)
            )
        }
    }
}

/** 慢加载：环保留 + 19sp 标题 + 说明 + 重试 / 返回。 */
@Composable
fun StageSlow(
    title: String,
    reason: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        StageLoading("")
        Spacer(Modifier.height(18.dp))
        Text(title, style = YoruType.SectionTitle.copy(lineHeight = 24.sp, color = Noir.Bone))
        Spacer(Modifier.height(8.dp))
        Text(
            reason,
            style = YoruType.T2.copy(lineHeight = 16.sp, color = Noir.Bone56),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("重试", onRetry, color = Noir.Champagne)
            Spacer(Modifier.width(26.dp))
            TextAction("返回", onBack, color = Noir.Bone56)
        }
    }
}

/** 错误态：2dp 圆角暗卡，26sp 标题 + 原因（至多 3 行）+ 主操作（accent）+ 次操作（.56）。 */
@Composable
fun StageError(
    title: String,
    reason: String,
    onRetry: (() -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Rhythm.CornerMedium))
                .background(Noir.SurfaceRaised)
                .border(Rhythm.Hairline, Noir.Hairline, RoundedCornerShape(Rhythm.CornerMedium))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                title,
                style = YoruType.T7.copy(lineHeight = 24.sp, color = Noir.Bone),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                reason,
                style = YoruType.T2.copy(lineHeight = 16.sp, color = Noir.Bone56),
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onRetry != null) {
                    TextAction("重试", onRetry, color = Noir.Champagne)
                    Spacer(Modifier.width(26.dp))
                }
                TextAction("返回", onBack, color = Noir.Bone56)
            }
        }
    }
}

/** 空态：居中陈述句 + 一行说明，无插画。 */
@Composable
fun StageEmpty(text: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text,
            style = YoruType.T4.copy(lineHeight = 20.sp, color = Noir.Bone72),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            hint,
            style = YoruType.BodySmall.copy(lineHeight = 16.sp, color = Noir.Bone40),
            textAlign = TextAlign.Center
        )
    }
}

/** 顶栏：返回 + 漫画名 + 页码；下一行方向分段 + 流浏览（仅文件夹漫画）。 */
@Composable
fun ReaderTopBar(
    title: String,
    page: Int,
    pageCount: Int,
    direction: ComicDirection,
    onDirection: (ComicDirection) -> Unit,
    onBack: () -> Unit,
    onShowInfo: () -> Unit,
    showFlow: Boolean,
    onFlow: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .widthIn(max = 760.dp)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickNoRipple(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.ArrowBack,
                    contentDescription = "返回",
                    tint = Noir.Bone,
                    modifier = Modifier.size(23.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Row(
                Modifier.weight(1f).clickNoRipple(onClick = onShowInfo),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    style = YoruType.T2.copy(color = Noir.Bone),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = "查看完整名称",
                    tint = Noir.Bone56,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(Rhythm.Hairline, Noir.Bone14, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    "${page + 1} / $pageCount",
                    style = YoruType.Time.copy(color = Noir.Bone)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            DirectionSegment(direction, onDirection)
            if (showFlow) {
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(Rhythm.CornerMedium))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(Rhythm.Hairline, Noir.Bone14, RoundedCornerShape(Rhythm.CornerMedium))
                        .clickNoRipple(onClick = onFlow)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = Noir.Bone,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("流浏览", style = YoruType.BodySmall.copy(color = Noir.Bone))
                }
            }
        }
    }
}

/** 方向分段控件：右开 | 左开 | 条漫。选中态用 accent（accent 三用途之一）。 */
@Composable
fun DirectionSegment(
    direction: ComicDirection,
    onSelect: (ComicDirection) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .clip(RoundedCornerShape(Rhythm.CornerMedium))
            .background(Color.Black.copy(alpha = 0.55f))
            .border(Rhythm.Hairline, Noir.Bone14, RoundedCornerShape(Rhythm.CornerMedium))
    ) {
        ComicDirection.entries.forEach { item ->
            val selected = item == direction
            Box(
                Modifier
                    .background(if (selected) Noir.ChampagneSoft else Color.Transparent)
                    .clickNoRipple { onSelect(item) }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            ) {
                Text(
                    item.label,
                    style = YoruType.T1.copy(
                        color = if (selected) Noir.Champagne else Noir.Bone56
                    )
                )
            }
        }
    }
}

/** 底部页码滑杆：拖动跳页，中央浮现目标页码印章。 */
@Composable
fun ReaderBottomSlider(
    page: Int,
    pageCount: Int,
    onPage: (Int) -> Unit,
    onDraggingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var stamp by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(stamp) {
        if (stamp != null) {
            delay(900)
            stamp = null
        }
    }
    Box(modifier.fillMaxWidth()) {
        YoruSlider(
            value = page,
            range = 0..(pageCount - 1).coerceAtLeast(0),
            onChange = {
                stamp = it
                onPage(it)
            },
            onDraggingChange = onDraggingChange,
            modifier = Modifier.fillMaxWidth()
        )
        stamp?.let { target ->
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-36).dp)
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(Noir.SurfaceRaised)
                    .border(Rhythm.Hairline, Noir.HairlineStrong, RoundedCornerShape(Rhythm.CornerMedium))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    "${target + 1} / $pageCount",
                    style = YoruType.T2.copy(fontFamily = FontFamily.Monospace, color = Noir.Bone)
                )
            }
        }
    }
}

/** 滚动时的页码浮标（条漫），1.2 秒退场由调用方控制。 */
@Composable
fun PagePill(page: Int, pageCount: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            "${page + 1} / $pageCount",
            style = YoruType.MetaDim.copy(letterSpacing = 0.sp, color = Noir.Bone.copy(alpha = 0.9f))
        )
    }
}

/** 首次进入横翻的热区提示：左右半透明箭头，1.6 秒淡出（淡出由调用方驱动）。 */
@Composable
fun EdgeHint(direction: ComicDirection, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        HintArrow(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp),
            pointsLeft = true,
            label = if (direction == ComicDirection.RIGHT) "下一页" else "上一页"
        )
        HintArrow(
            Modifier.align(Alignment.CenterEnd).padding(end = 18.dp),
            pointsLeft = false,
            label = if (direction == ComicDirection.RIGHT) "上一页" else "下一页"
        )
    }
}

@Composable
private fun HintArrow(modifier: Modifier, pointsLeft: Boolean, label: String) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            if (pointsLeft) Icons.Outlined.ChevronLeft else Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = Noir.Bone.copy(alpha = 0.5f),
            modifier = Modifier.size(34.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = YoruType.MetaDim.copy(letterSpacing = 0.sp, color = Noir.Bone40)
        )
    }
}

/**
 * 条漫缩放浮层：满屏放大当前页，捏合 1–5x、拖动平移、双击或捏回 1x 退出。
 * 系统返回键先退缩放由上层 BackHandler 统一仲裁。
 */
@Composable
fun ZoomOverlay(
    source: PageSource,
    index: Int,
    focus: Offset,
    zoom: VideoGestureState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ui = rememberPageFile(source, index)
    var initialized by remember(index) { mutableStateOf(false) }

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        LaunchedEffect(zoom.pageSize, index) {
            if (!initialized && zoom.pageSize.width > 0 && zoom.pageSize.height > 0) {
                initialized = true
                zoom.resetZoom()
                zoomToTap(
                    zoom,
                    Offset(focus.x * zoom.pageSize.width, focus.y * zoom.pageSize.height)
                )
            }
        }
        val file = ui.file
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = source.pageName(index),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = zoom.scale,
                        scaleY = zoom.scale,
                        translationX = zoom.offset.x,
                        translationY = zoom.offset.y
                    )
            )
        } else {
            ComicPageImage(ui, source.pageName(index), Modifier.fillMaxSize())
        }

        if (file != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .comicZoom(zoom, enabled = true, onZoomChanged = { if (!zoom.isZoomed) onClose() })
                    .pointerInput(index) {
                        detectTapGestures(onDoubleTap = { onClose() })
                    }
            )
        }

        Row(
            Modifier
                .statusBarsPadding()
                .padding(start = 12.dp, top = 16.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickNoRipple(onClick = onClose)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.ArrowBack,
                contentDescription = "返回漫画",
                tint = Noir.Bone,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text("返回漫画", style = YoruType.T1.copy(color = Noir.Bone))
            Spacer(Modifier.width(10.dp))
            Text(
                "${index + 1} / ${source.pageCount}",
                style = YoruType.Time.copy(color = Noir.Bone56)
            )
        }

        if (zoom.isZoomed) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 24.dp)
                    .clip(RoundedCornerShape(Rhythm.CornerMedium))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    String.format(java.util.Locale.US, "%.1fx", zoom.scale),
                    style = YoruType.Time.copy(color = Noir.Bone.copy(alpha = 0.85f))
                )
            }
        }
    }
}


/** 条漫右侧细进度：点击或拖动可跳到对应页。 */
@Composable
internal fun WebtoonProgress(
    page: Int,
    pageCount: Int,
    onPage: (Int) -> Unit,
    onDraggingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val last = (pageCount - 1).coerceAtLeast(0)
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var heightPx by remember { mutableIntStateOf(1) }
    val latestOnPage by androidx.compose.runtime.rememberUpdatedState(onPage)
    val latestOnDragging by androidx.compose.runtime.rememberUpdatedState(onDraggingChange)
    val fraction = if (dragging) {
        dragFraction
    } else if (last <= 0) {
        0f
    } else {
        (page.toFloat() / last.toFloat()).coerceIn(0f, 1f)
    }

    val track = Noir.Bone
    Canvas(
        modifier
            .width(28.dp)
            .fillMaxHeight()
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .pointerInput(pageCount) {
                if (pageCount <= 1) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var started = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            val frac = (change.position.y / heightPx).coerceIn(0f, 1f)
                            if (!started) {
                                started = true
                                dragging = true
                                latestOnDragging(true)
                            }
                            dragFraction = frac
                            if (!change.pressed) {
                                latestOnPage((frac * last).toInt().coerceIn(0, last))
                                break
                            }
                        }
                    } finally {
                        if (started) latestOnDragging(false)
                        dragging = false
                    }
                }
            }
    ) {
        val x = size.width / 2f
        val pad = 12.dp.toPx()
        val top = pad
        val bottom = size.height - pad
        val h = (bottom - top).coerceAtLeast(1f)
        drawLine(
            color = track.copy(alpha = 0.22f),
            start = Offset(x, top),
            end = Offset(x, bottom),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
        val y = top + h * fraction
        drawLine(
            color = track,
            start = Offset(x, top),
            end = Offset(x, y),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = track,
            radius = if (dragging) 5.dp.toPx() else 3.5.dp.toPx(),
            center = Offset(x, y)
        )
    }
}
