package com.xichen.yoru.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VolumeUp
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.Format
import kotlin.math.roundToInt

private val MiniScrimInk = Color.White
private val MiniScrimInk72 = Color.White.copy(alpha = 0.72f)
private val MiniScrimInk56 = Color.White.copy(alpha = 0.56f)

/** 控制态圆形按键（32dp）；点击动作由 [onClick] 提供，统一重置 3 秒退场计时。 */
@Composable
internal fun MiniControlButton(
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.62f))
            .border(Rhythm.Hairline, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickNoRipple(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
internal fun MiniSeekBar(
    position: Long,
    duration: Long,
    onDraggingChange: (Boolean) -> Unit = {},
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
    val shown = if (dragging && duration > 0) (dragFraction * duration).toLong() else position
    val track = MiniScrimInk
    Column(Modifier.fillMaxWidth()) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(18.dp)
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .pointerInput(duration) {
                    if (duration <= 0) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var started = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                val frac = (change.position.x / widthPx).coerceIn(0f, 1f)
                                if (!started) {
                                    started = true
                                    dragging = true
                                    onDraggingChange(true)
                                }
                                dragFraction = frac
                                if (!change.pressed) {
                                    onSeek((frac * duration).toLong())
                                    break
                                }
                            }
                        } finally {
                            if (started) onDraggingChange(false)
                            dragging = false
                        }
                    }
                }
        ) {
            val y = size.height / 2f
            drawLine(
                color = track.copy(alpha = 0.28f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            if (fraction > 0f) {
                drawLine(
                    color = track,
                    start = Offset(0f, y),
                    end = Offset(size.width * fraction, y),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawCircle(
                color = track,
                radius = if (dragging) 5.dp.toPx() else 3.5.dp.toPx(),
                center = Offset(size.width * fraction, y)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                Format.duration(shown),
                style = YoruType.T1.copy(fontFamily = FontFamily.Monospace, color = MiniScrimInk72)
            )
            Text(
                Format.duration(duration),
                style = YoruType.T1.copy(fontFamily = FontFamily.Monospace, color = MiniScrimInk56)
            )
        }
    }
}

@Composable
internal fun MiniVolumeBar(
    volume: Int,
    maxVolume: Int,
    onChange: (Int) -> Unit
) {
    var widthPx by remember { mutableIntStateOf(1) }
    val fraction = if (maxVolume <= 0) 0f else (volume.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
    val track = MiniScrimInk
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Outlined.VolumeUp,
            contentDescription = "音量",
            tint = MiniScrimInk72,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(6.dp))
        Canvas(
            Modifier
                .weight(1f)
                .height(18.dp)
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .pointerInput(maxVolume) {
                    if (maxVolume <= 0) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            val frac = (change.position.x / widthPx).coerceIn(0f, 1f)
                            onChange((frac * maxVolume).roundToInt().coerceIn(0, maxVolume))
                            if (!change.pressed) break
                        }
                    }
                }
        ) {
            val y = size.height / 2f
            drawLine(
                color = track.copy(alpha = 0.28f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            if (fraction > 0f) {
                drawLine(
                    color = track,
                    start = Offset(0f, y),
                    end = Offset(size.width * fraction, y),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawCircle(
                color = track,
                radius = 3.5.dp.toPx(),
                center = Offset(size.width * fraction, y)
            )
        }
    }
}
