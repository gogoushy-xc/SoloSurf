package com.xichen.yoru.ui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.xichen.yoru.util.GestureArbiter
import androidx.media3.common.Player
import kotlin.math.abs

/**
 * 视频画面手势的唯一实现处。
 *
 * Feed 与全屏播放器要的是同一套规则：双指捏合缩放、放大后拖动画面、
 * 横向拖动 scrub 快进快退（松手落点、期间暂停）。此前两份近 140 行的重复代码
 * 各自演化，改一处忘一处的风险很高，所以状态和数学都收在这里。
 */
@Stable
class VideoGestureState {
    /** 画面缩放倍率，1f 表示未放大。 */
    var scale by mutableFloatStateOf(1f)
        private set

    /** 放大后的平移偏移。 */
    var offset by mutableStateOf(Offset.Zero)
        private set

    /** 手势层尺寸，缩放边界和 scrub 距离都以它为准。 */
    var pageSize by mutableStateOf(IntSize.Zero)
        private set

    /** scrub 期间的目标落点（毫秒）；null 表示当前没有在拖动进度。 */
    var seekTargetMs by mutableStateOf<Long?>(null)
        private set

    /** scrub 相对起点的位移（毫秒），用于 HUD 上的 ±N 秒提示。 */
    var seekDeltaMs by mutableLongStateOf(0L)
        private set

    val isZoomed: Boolean get() = scale > 1f

    fun setSize(size: IntSize) {
        pageSize = size
    }

    fun resetZoom() {
        scale = 1f
        offset = Offset.Zero
    }

    /**
     * 双击语义：未放大时放大到 [factor]，已放大时复原。
     * 与捏合共用同一条缩放链路，返回当前是否处于放大态。
     */
    fun toggleZoom(factor: Float = DOUBLE_TAP_SCALE): Boolean {
        if (pageSize.width == 0 || pageSize.height == 0) return false
        return if (isZoomed) {
            resetZoom()
            false
        } else {
            applyPinch(factor, Offset.Zero)
            true
        }
    }

    fun applyPinch(zoom: Float, pan: Offset) {
        if (pageSize.width == 0 || pageSize.height == 0) return
        val next = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val maxX = pageSize.width * (next - 1f) / 2f
        val maxY = pageSize.height * (next - 1f) / 2f
        scale = next
        offset = if (next <= 1f) {
            Offset.Zero
        } else {
            Offset(
                (offset.x + pan.x).coerceIn(-maxX, maxX),
                (offset.y + pan.y).coerceIn(-maxY, maxY)
            )
        }
    }

    fun panBy(drag: Offset) {
        if (!isZoomed) return
        val maxX = pageSize.width * (scale - 1f) / 2f
        val maxY = pageSize.height * (scale - 1f) / 2f
        offset = Offset(
            (offset.x + drag.x).coerceIn(-maxX, maxX),
            (offset.y + drag.y).coerceIn(-maxY, maxY)
        )
    }

    /** 横向拖动的跨度：整屏宽度对应 [SEEK_SPAN_MS]（片长不足时取片长）。 */
    fun updateSeek(deltaPx: Float, startPosMs: Long, durationMs: Long) {
        if (durationMs <= 0L || pageSize.width == 0) return
        val span = minOf(durationMs, SEEK_SPAN_MS)
        val target = (startPosMs + (deltaPx / pageSize.width) * span)
            .toLong()
            .coerceIn(0L, durationMs)
        seekTargetMs = target
        seekDeltaMs = target - startPosMs
    }

    fun beginSeek(positionMs: Long) {
        seekTargetMs = positionMs
        seekDeltaMs = 0L
    }

    fun endSeek() {
        seekTargetMs = null
    }

    companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 5f
        const val DOUBLE_TAP_SCALE = GestureArbiter.ZOOM_FACTOR
        const val SEEK_SPAN_MS = 180_000L
    }
}

/**
 * 把缩放、平移与横向 scrub 绑到手势层上。
 *
 * @param enabled 这一层是否接管手势：Feed 只有当前页接管，播放器面板展开时让位。
 * @param bottomExclusion 底部留给进度条的高度，落点在这里不做 scrub。
 * @param onSeekCommit 松手时的目标毫秒数，由调用方决定 seek 与是否顺带预取。
 */
fun Modifier.videoGestures(
    state: VideoGestureState,
    player: Player,
    enabled: Boolean,
    bottomExclusion: Dp,
    zoomEnabled: Boolean = true,
    onSeekingChange: (Boolean) -> Unit = {},
    onSeekCommit: (Long) -> Unit
): Modifier = this
    .onSizeChanged { state.setSize(it) }
    .pointerInput(state, enabled, zoomEnabled) {
        if (!enabled || !zoomEnabled) return@pointerInput
        pinch(state)
    }
    .pointerInput(state, enabled, state.scale) {
        if (!enabled || !state.isZoomed) return@pointerInput
        detectDragGestures { change, drag ->
            change.consume()
            state.panBy(drag)
        }
    }
    .pointerInput(state, enabled, state.scale) {
        if (!enabled || state.isZoomed) return@pointerInput
        horizontalSeek(state, player, bottomExclusion, onSeekingChange, onSeekCommit)
    }

private suspend fun PointerInputScope.pinch(state: VideoGestureState) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } >= 2) {
                val zoom = event.calculateZoom()
                val pan = event.calculatePan()
                if (zoom != 1f || pan != Offset.Zero) {
                    state.applyPinch(zoom, pan)
                    event.changes.forEach { it.consume() }
                }
            }
            if (event.changes.none { it.pressed }) break
        }
    }
}

private suspend fun PointerInputScope.horizontalSeek(
    state: VideoGestureState,
    player: Player,
    bottomExclusion: Dp,
    onSeekingChange: (Boolean) -> Unit,
    onSeekCommit: (Long) -> Unit
) {
    val bottomLimit = size.height - bottomExclusion.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.position.y > bottomLimit) return@awaitEachGesture
        var active = false
        var abandoned = false
        var startPos = 0L
        var wasPlaying = false
        var target = 0L
        try {
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } > 1) {
                    abandoned = true
                    break
                }
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (active) {
                        change.consume()
                        onSeekCommit(target)
                        if (wasPlaying) player.play()
                    }
                    break
                }
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                if (!active && !abandoned) {
                    if (abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy)) {
                        val duration = player.duration
                        if (duration > 0L) {
                            active = true
                            onSeekingChange(true)
                            startPos = player.currentPosition
                            wasPlaying = player.isPlaying
                            target = startPos
                            state.beginSeek(startPos)
                            if (wasPlaying) player.pause()
                        } else {
                            abandoned = true
                        }
                    } else if (abs(dy) > viewConfiguration.touchSlop) {
                        abandoned = true
                    }
                }
                if (active) {
                    change.consume()
                    target = seekTargetOf(state, dx, startPos, player.duration)
                }
            }
        } finally {
            state.endSeek()
            onSeekingChange(false)
            if (active && wasPlaying) player.play()
        }
    }
}

/** 拖动过程中把像素位移换算成落点，并写回状态供 HUD 读取。 */
private fun seekTargetOf(state: VideoGestureState, deltaPx: Float, startPosMs: Long, durationMs: Long): Long {
    if (durationMs <= 0L) return startPosMs
    state.updateSeek(deltaPx, startPosMs, durationMs)
    return state.seekTargetMs ?: startPosMs
}
