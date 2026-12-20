package com.xichen.yoru.ui.player

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Forward5
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Forward30
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Replay5
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Replay30
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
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
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Format
import kotlin.math.abs

/**
 * 播放器控制条与进度条。
 *
 * 从 PlayerScreen 拆出：屏幕状态、手势与面板路由留在 PlayerScreen，
 * 这里只放纯展示的顶栏、底栏（竖屏/横屏）和可拖动的进度条。
 */
@Composable
internal fun PlayerTopBar(
    title: String,
    isLandscape: Boolean,
    onBack: () -> Unit,
    onPlaylist: () -> Unit,
    onSettings: () -> Unit,
    onFullscreen: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                )
            )
            .statusBarsPadding()
            .padding(start = 36.dp, end = 48.dp, top = 30.dp, bottom = 22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickNoRipple(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.ArrowBack,
                    contentDescription = "返回",
                    tint = Noir.Bone,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                style = YoruType.RowTitle.copy(color = Noir.Bone),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            PlaybackInlineHdrBadge(modifier = Modifier.padding(start = 8.dp, end = 4.dp))
            PlayerBarIcon(Icons.Outlined.PlaylistPlay, "播放列表", onPlaylist)
            PlayerBarIcon(Icons.Outlined.Settings, "设置", onSettings)
            if (isLandscape) {
                PlayerBarIcon(Icons.Outlined.FullscreenExit, "退出全屏", onFullscreen)
            }
        }
    }
}

@Composable
internal fun PlayerBarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickNoRipple(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = Noir.Bone, modifier = Modifier.size(21.dp))
    }
}

@Composable
internal fun PortraitBottomBar(
    player: ExoPlayer,
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onScrub: (Long) -> Unit,
    onFullscreen: () -> Unit,
    stepSeconds: Int,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onMiniWindow: (() -> Unit)? = null
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                )
            )
            .navigationBarsPadding()
            .padding(start = 28.dp, end = 28.dp, bottom = 6.dp, top = 40.dp)
    ) {
        PlayerSeekBar(
            position = position,
            duration = duration,
            onSeek = onSeek,
            onScrub = onScrub,
            trackHeight = 2.dp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Row(
            Modifier.fillMaxWidth().height(44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerBottomIcon(
                icon = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                description = if (isPlaying) "暂停" else "播放",
                onClick = onTogglePlay,
                size = 26.dp
            )
            Spacer(Modifier.width(10.dp))
            PlayerBottomIcon(
                icon = stepBackIcon(stepSeconds),
                description = "后退 $stepSeconds 秒",
                onClick = onSeekBack,
                size = 21.dp
            )
            Spacer(Modifier.width(6.dp))
            PlayerBottomIcon(
                icon = stepForwardIcon(stepSeconds),
                description = "前进 $stepSeconds 秒",
                onClick = onSeekForward,
                size = 21.dp
            )
            Spacer(Modifier.weight(1f))
            Text(
                "${Format.duration(position)}/${Format.duration(duration)}",
                style = YoruType.Time.copy(color = Noir.Bone72)
            )
            Spacer(Modifier.width(14.dp))
            if (onMiniWindow != null) {
                // 小窗键在全屏键左侧，互为镜像（design §3.5）。
                PlayerMiniWindowIcon(onMiniWindow)
                Spacer(Modifier.width(14.dp))
            }
            PlayerBottomIcon(
                icon = Icons.Outlined.Fullscreen,
                description = "全屏",
                onClick = onFullscreen,
                size = 22.dp
            )
        }
    }
}

@Composable
internal fun LandscapeBottomBar(
    player: ExoPlayer,
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    videoLabel: String,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onScrub: (Long) -> Unit,
    stepSeconds: Int,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onPlaylist: () -> Unit,
    onSpeed: () -> Unit,
    onTrack: () -> Unit,
    onMiniWindow: (() -> Unit)? = null
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 48.dp, vertical = 2.dp)
    ) {
        Text(
            "${Format.duration(position)}/${Format.duration(duration)}",
            style = YoruType.Time.copy(color = Noir.Bone72)
        )
        Spacer(Modifier.height(2.dp))
        PlayerSeekBar(
            position = position,
            duration = duration,
            onSeek = onSeek,
            onScrub = onScrub,
            trackHeight = 3.dp
        )
        Row(
            Modifier.fillMaxWidth().height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerBottomIcon(
                icon = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                description = if (isPlaying) "暂停" else "播放",
                onClick = onTogglePlay,
                size = 28.dp
            )
            PlayerBottomIcon(
                icon = Icons.Outlined.SkipNext,
                description = "下一个",
                onClick = onNext,
                size = 24.dp
            )
            PlayerBottomIcon(
                icon = stepBackIcon(stepSeconds),
                description = "后退 $stepSeconds 秒",
                onClick = onSeekBack,
                size = 22.dp
            )
            PlayerBottomIcon(
                icon = stepForwardIcon(stepSeconds),
                description = "前进 $stepSeconds 秒",
                onClick = onSeekForward,
                size = 22.dp
            )
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BarTextAction("播放列表", onPlaylist)
                BarTextAction("速度", onSpeed)
                BarTextAction(videoLabel, onTrack)
                if (onMiniWindow != null) {
                    PlayerMiniWindowIcon(onMiniWindow)
                }
            }
        }
    }
}

@Composable
internal fun BarTextAction(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = YoruType.BodySmall.copy(color = Noir.Bone72),
        modifier = Modifier
            .clickNoRipple(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    )
}

@Composable
internal fun PlayerBottomIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp
) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickNoRipple(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = Noir.Bone, modifier = Modifier.size(size))
    }
}

/** 小窗键：自绘线稿图标（大矩形右下叠小矩形），与底栏其它键同触区节奏。 */
@Composable
internal fun PlayerMiniWindowIcon(onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickNoRipple(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MiniWindowGlyph(Modifier.size(21.dp), Noir.Bone)
    }
}

@Composable
internal fun PlayerSeekBar(
    position: Long,
    duration: Long,
    onSeek: (Long) -> Unit,
    onScrub: ((Long) -> Unit)? = null,
    trackHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableIntStateOf(1) }
    val fraction = when {
        dragging -> dragFraction
        duration > 0 -> (position.toFloat() / duration).coerceIn(0f, 1f)
        else -> 0f
    }
    val latestOnSeek by androidx.compose.runtime.rememberUpdatedState(onSeek)
    val latestOnScrub by androidx.compose.runtime.rememberUpdatedState(onScrub)
    val noirBone = Noir.Bone
    val noirChampagne = Noir.Champagne
    Canvas(
        modifier
            .fillMaxWidth()
            .height(26.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(duration) {
                if (duration <= 0) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downX = down.position.x
                    latestOnScrub?.invoke((downX / widthPx * duration).toLong())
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
                                    latestOnScrub?.invoke((fraction * duration).toLong())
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
                                        latestOnScrub?.invoke((dragFraction * duration).toLong())
                                    }
                                    dy > viewConfiguration.touchSlop -> abandoned = true
                                }
                            }
                            if (dragStarted) {
                                change.consume()
                                dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                                latestOnScrub?.invoke((dragFraction * duration).toLong())
                            }
                        }
                    } finally {
                        dragging = false
                    }
                }
            }
    ) {
        val y = size.height - 6.dp.toPx()
        // 机械刻度飞梭：轻刻度 + 主题强调色播放头
        val ticks = 40
        for (i in 0..ticks) {
            val tx = size.width * i / ticks
            val major = i % 5 == 0
            val th = if (major) 8.dp.toPx() else 4.dp.toPx()
            drawLine(
                color = noirBone.copy(alpha = if (major) 0.34f else 0.16f),
                start = Offset(tx, y - th),
                end = Offset(tx, y),
                strokeWidth = 1.dp.toPx()
            )
        }
        drawLine(
            color = noirBone.copy(alpha = 0.22f),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = trackHeight.toPx(),
            cap = StrokeCap.Round
        )
        if (fraction > 0f) {
            drawLine(
                color = noirChampagne,
                start = Offset(0f, y),
                end = Offset(size.width * fraction, y),
                strokeWidth = trackHeight.toPx(),
                cap = StrokeCap.Round
            )
        }
        val thumbW = if (dragging) 8.dp.toPx() else 5.dp.toPx()
        val thumbH = if (dragging) 18.dp.toPx() else 14.dp.toPx()
        val px = (size.width * fraction).coerceIn(0f, size.width)
        drawRoundRect(
            color = noirChampagne,
            topLeft = Offset((px - thumbW / 2f).coerceIn(0f, size.width - thumbW), y - thumbH + 3.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(thumbW, thumbH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
    }
}

/** 步长图标：Material 只有 5/10/30 的数字图标，其它步长（含默认 15）退回通用快进快退。 */
internal fun stepBackIcon(stepSeconds: Int): androidx.compose.ui.graphics.vector.ImageVector =
    when (stepSeconds) {
        5 -> Icons.Outlined.Replay5
        10 -> Icons.Outlined.Replay10
        30 -> Icons.Outlined.Replay30
        else -> Icons.Outlined.FastRewind
    }

internal fun stepForwardIcon(stepSeconds: Int): androidx.compose.ui.graphics.vector.ImageVector =
    when (stepSeconds) {
        5 -> Icons.Outlined.Forward5
        10 -> Icons.Outlined.Forward10
        30 -> Icons.Outlined.Forward30
        else -> Icons.Outlined.FastForward
    }
