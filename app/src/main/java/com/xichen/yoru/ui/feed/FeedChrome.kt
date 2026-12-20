package com.xichen.yoru.ui.feed

import androidx.compose.ui.text.font.FontWeight
import android.content.res.Configuration
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.Yoru
import com.xichen.yoru.model.MediaEntry
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.player.PlaybackInlineHdrBadge
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Format
import kotlin.math.abs

/**
 * Feed 的控制条：右侧竖排/横排按钮、底部进度条与续播提示。
 *
 * 从 FeedScreen 拆出。手势与播放器生命周期留在 FeedScreen/FeedPage，
 * 这里只按状态画控件；横屏时控制条从竖排改成横排也只看这一份。
 */
@Composable
internal fun FeedOverlay(
    entry: MediaEntry,
    index: Int,
    count: Int,
    sourceLabel: String,
    player: ExoPlayer?,
    isPlaying: Boolean,
    speed: Float,
    crop: Boolean,
    hasText: Boolean,
    subtitlesOn: Boolean,
    position: Long,
    duration: Long,
    isLandscape: Boolean,
    onBack: () -> Unit,
    onShowInfo: () -> Unit,
    onTogglePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleCrop: () -> Unit,
    onToggleSubtitles: () -> Unit,
    onOpenPlayer: () -> Unit,
    onMiniWindow: () -> Unit,
    onSeek: (Long) -> Unit,
    onInteract: () -> Unit
) {
    // 右侧默认只留暂停、小窗、更多；倍速/画面/字幕/完整播放器收进更多，避免一排图标挡住画面。
    var moreOpen by remember { mutableStateOf(false) }
    val rail: @Composable () -> Unit = @Composable {
        RailButton(
            icon = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
            label = if (isPlaying) "暂停" else "播放",
            onClick = onTogglePlay
        )
        RailButton(
            icon = Icons.Outlined.PictureInPictureAlt,
            label = "小窗",
            onClick = onMiniWindow
        )
        if (moreOpen) {
            RailButton(
                icon = Icons.Outlined.Speed,
                label = when (speed) {
                    1f -> "1.0x"
                    1.5f -> "1.5x"
                    else -> "2.0x"
                },
                onClick = onCycleSpeed
            )
            RailButton(
                icon = Icons.Outlined.AspectRatio,
                label = if (crop) "适应" else "原始",
                onClick = onToggleCrop
            )
            if (hasText) {
                RailButton(
                    icon = Icons.Outlined.Subtitles,
                    label = if (subtitlesOn) "字幕" else "无字幕",
                    onClick = onToggleSubtitles
                )
            }
            RailButton(
                icon = Icons.Outlined.Movie,
                label = "播放器",
                onClick = onOpenPlayer
            )
        }
        RailButton(
            icon = Icons.Outlined.MoreVert,
            label = if (moreOpen) "收起" else "更多",
            onClick = {
                moreOpen = !moreOpen
                onInteract()
            }
        )
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (isLandscape) 92.dp else 170.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.86f), Color.Black.copy(alpha = 0.32f), Color.Transparent)
                    )
                )
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (isLandscape) 132.dp else 200.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.88f))
                    )
                )
        )

        Box(
            Modifier
                .widthIn(max = if (isLandscape) 1040.dp else 600.dp)
                .fillMaxHeight()
                .align(Alignment.Center)
        ) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    start = if (isLandscape) 24.dp else 36.dp,
                    end = if (isLandscape) 24.dp else 36.dp,
                    top = if (isLandscape) 10.dp else 30.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .border(Rhythm.Hairline, Noir.Bone26, CircleShape)
                    .pointerInput(onBack) { detectTapGestures { onBack() } },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.ArrowBack,
                    contentDescription = "返回",
                    tint = Noir.Bone,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    entry.name,
                    style = YoruType.T4.copy(color = Noir.Bone),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "第 ${index + 1} / $count 条  ·  $sourceLabel",
                        style = YoruType.T1.copy(color = Noir.Bone56, letterSpacing = 0.sp),
                        color = Noir.Bone56
                    )
                    PlaybackInlineHdrBadge()
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .border(Rhythm.Hairline, Noir.Bone26, CircleShape)
                    .pointerInput(onShowInfo) { detectTapGestures { onShowInfo() } },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = "查看完整名称",
                    tint = Noir.Bone56,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        if (isLandscape) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 28.dp, bottom = 76.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Bottom
            ) { rail() }
        } else {
            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 44.dp, bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) { rail() }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    start = if (isLandscape) 20.dp else 28.dp,
                    end = if (isLandscape) 20.dp else 28.dp,
                    bottom = if (isLandscape) 10.dp else 12.dp
                )
        ) {
            FeedSeek(
                player = player,
                position = position,
                duration = duration,
                onSeek = onSeek
            )
        }
        }
    }
}

@Composable
internal fun RailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pointerInput(onClick) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var released = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            released = true
                            break
                        }
                    }
                    if (released) onClick()
                }
            }
            .padding(vertical = 2.dp)
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.50f))
                .border(Rhythm.Hairline, Noir.Bone26, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Noir.Bone, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = YoruType.T1.copy(color = Noir.Bone56, letterSpacing = 0.sp),
            color = Noir.Bone72
        )
    }
}

@Composable
internal fun FeedSeek(
    player: ExoPlayer?,
    position: Long,
    duration: Long,
    onSeek: (Long) -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableIntStateOf(1) }
    val fraction = if (dragging) {
        dragFraction
    } else if (duration > 0) {
        (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val shownPosition = if (dragging && duration > 0) (dragFraction * duration).toLong() else position

    val latestOnSeek by androidx.compose.runtime.rememberUpdatedState(onSeek)
    Column(Modifier.fillMaxWidth()) {
        val noirBone = Noir.Bone
        val noirChampagne = Noir.Champagne
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .pointerInput(duration) {
                    if (duration <= 0) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        var dragStarted = false
                        var abandoned = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    if (!abandoned) {
                                        val fraction = (
                                            if (dragStarted) dragFraction
                                            else downX / widthPx
                                            ).coerceIn(0f, 1f)
                                        latestOnSeek((fraction * duration).toLong())
                                    }
                                    break
                                }
                                val dx = kotlin.math.abs(change.position.x - downX)
                                val dy = kotlin.math.abs(change.position.y - down.position.y)
                                if (!dragStarted && !abandoned) {
                                    when {
                                        dx > viewConfiguration.touchSlop && dx >= dy -> {
                                            dragStarted = true
                                            dragging = true
                                            dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                                        }
                                        dy > viewConfiguration.touchSlop -> abandoned = true
                                    }
                                }
                                if (dragStarted) {
                                    change.consume()
                                    dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                                }
                            }
                        } finally {
                            dragging = false
                        }
                    }
                }
        ) {
            val y = size.height / 2f
            drawLine(
                color = noirBone.copy(alpha = 0.20f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
            if (fraction > 0f) {
                drawLine(
                    color = noirChampagne,
                    start = Offset(0f, y),
                    end = Offset(size.width * fraction, y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawCircle(
                color = noirChampagne,
                radius = if (dragging) 7.dp.toPx() else 4.5.dp.toPx(),
                center = Offset(size.width * fraction, y)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                Format.duration(shownPosition),
                style = YoruType.Time.copy(color = Noir.Bone72)
            )
            Text(
                Format.duration(duration),
                style = YoruType.Time.copy(color = Noir.Bone40)
            )
        }
    }
}

@Composable
internal fun ResumePill(positionMs: Long, modifier: Modifier = Modifier, onFromStart: () -> Unit) {
    Row(
        modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.62f))
            .border(Rhythm.Hairline, Noir.Bone14, CircleShape)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "已从 ${Format.duration(positionMs)} 继续",
            style = YoruType.BodySmall.copy(color = Noir.Bone)
        )
        Spacer(Modifier.width(14.dp))
        Box(Modifier.width(1.dp).height(12.dp).background(Noir.Bone26))
        Spacer(Modifier.width(14.dp))
        val latestOnFromStart by androidx.compose.runtime.rememberUpdatedState(onFromStart)
        Text(
            "从头",
            style = YoruType.T1.copy(fontWeight = FontWeight.Medium, color = Noir.Champagne),
            modifier = Modifier.pointerInput(Unit) { detectTapGestures { latestOnFromStart() } }
        )
    }
}

