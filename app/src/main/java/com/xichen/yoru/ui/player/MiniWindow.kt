package com.xichen.yoru.ui.player

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xichen.yoru.Yoru
import com.xichen.yoru.ui.components.HdrBadgeDensity
import com.xichen.yoru.ui.components.TextAction
import com.xichen.yoru.ui.components.clickNoRipple
import com.xichen.yoru.ui.theme.LocalSkin
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * App 内小窗的窗体 Chrome 与手势（docs/03 §3.3/§3.4，design §3.6）。
 *
 * 浅色外壳下小窗依然承载暗色视频画面，因此窗内控件与暗底按钮固定使用白色高对比前景色，
 * 外框使用 1dp 清晰描边与 12dp 柔和阴影，避免在瓷白背景上发虚或按钮变黑。
 */
private val MiniOnScrim = Color.White
private val MiniOnScrimMuted = Color.White.copy(alpha = 0.72f)
private val MiniLightFrameBorder = Color.Black.copy(alpha = 0.24f)

/** 小窗入口图标：大矩形右下叠小矩形，1.5dp 描边线稿，不用 Material 默认图标。 */
@Composable
fun MiniWindowGlyph(modifier: Modifier = Modifier, color: Color = Noir.Bone) {
    Canvas(modifier) {
        val stroke = 1.5.dp.toPx()
        val inset = stroke / 2f
        val big = Rect(
            inset, inset,
            size.width * 0.74f, size.height * 0.78f
        )
        val small = Rect(
            size.width * 0.52f, size.height * 0.52f,
            size.width - inset, size.height - inset
        )
        drawRect(
            color = color,
            topLeft = Offset(big.left, big.top),
            size = Size(big.width, big.height),
            style = Stroke(width = stroke)
        )
        drawRect(
            color = color,
            topLeft = Offset(small.left, small.top),
            size = Size(small.width, small.height),
            style = Stroke(width = stroke)
        )
    }
}

@Composable
internal fun MiniWindow(
    rect: Rect,
    viewport: IntSize,
    onRestore: () -> Unit,
    onClose: () -> Unit
) {
    val controller = Yoru.playback
    val isPlaying by controller.isPlaying.collectAsStateWithLifecycle()
    val buffering by controller.buffering.collectAsStateWithLifecycle()
    val error by controller.error.collectAsStateWithLifecycle()
    val miniRect by controller.miniRect.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val skin = LocalSkin.current
    val tickState = rememberPlayerTick(controller.player)
    val context = LocalContext.current
    val audio = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    var volumeRev by remember { mutableIntStateOf(0) }
    val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val volume = remember(volumeRev) { audio.getStreamVolume(AudioManager.STREAM_MUSIC) }

    var machine by remember { mutableStateOf(MiniMachine.Initial) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    var dragOrigin by remember { mutableStateOf<Rect?>(null) }
    val latestRect = rememberUpdatedState(rect)

    LaunchedEffect(machine.phase, interactionTick, scrubbing) {
        if (machine.phase == MiniPhase.ControlsVisible && !scrubbing) {
            delay(3_000)
            machine = reduceMini(machine, MiniEvent.ControlsTimeout)
        }
    }

    LaunchedEffect(viewport) {
        machine = reduceMini(machine, MiniEvent.Rotate)
        dragOrigin = null
    }

    val handlesVisible = machine.phase == MiniPhase.ControlsVisible || machine.phase == MiniPhase.Resizing
    val widthPx = rect.width.coerceAtLeast(1f)
    val heightPx = rect.height.coerceAtLeast(1f)
    val frameBorder = if (skin.dark) Noir.HairlineStrong else MiniLightFrameBorder

    @Composable
    fun androidx.compose.foundation.layout.BoxScope.cornerHandle(corner: MiniCorner, alignment: Alignment) {
        Box(
            Modifier
                .align(alignment)
                .size(48.dp)
                .pointerInput(corner, viewport) {
                    detectDragGestures(
                        onDragStart = {
                            machine = reduceMini(machine, MiniEvent.Down(corner))
                            machine = reduceMini(machine, MiniEvent.Move(beyondSlop = true))
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            if (machine.phase == MiniPhase.Resizing && machine.activeCorner == corner &&
                                viewport.width > 0 && viewport.height > 0
                            ) {
                                controller.updateMiniRect(
                                    controller.resizeMiniRect(
                                        controller.miniRect.value,
                                        corner,
                                        drag.x / viewport.width,
                                        drag.y / viewport.height
                                    ),
                                    persist = false
                                )
                            }
                        },
                        onDragEnd = {
                            if (machine.phase == MiniPhase.Resizing) {
                                val snapped = controller.snapMiniRect(controller.miniRect.value)
                                controller.updateMiniRect(snapped, persist = true)
                            }
                            machine = reduceMini(machine, MiniEvent.Up)
                        },
                        onDragCancel = {
                            machine = reduceMini(machine, MiniEvent.Up)
                        }
                    )
                },
            contentAlignment = alignment
        ) {
            Canvas(Modifier.padding(2.dp).size(24.dp)) {
                val s = 1.5.dp.toPx()
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    when (corner) {
                        MiniCorner.TOP_LEFT -> { moveTo(0f, h); lineTo(0f, 0f); lineTo(w, 0f) }
                        MiniCorner.TOP_RIGHT -> { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h) }
                        MiniCorner.BOTTOM_RIGHT -> { moveTo(w, 0f); lineTo(w, h); lineTo(0f, h) }
                        MiniCorner.BOTTOM_LEFT -> { moveTo(w, h); lineTo(0f, h); lineTo(0f, 0f) }
                    }
                }
                drawPath(path, MiniOnScrimMuted, style = Stroke(width = s))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (machine.phase == MiniPhase.Dragging) {
            dragOrigin?.let { origin ->
                val ghostColor = Noir.Bone26
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = origin.left
                            translationY = origin.top
                        }
                ) {
                    val stroke = 1.dp.toPx()
                    drawRoundRect(
                        color = ghostColor,
                        topLeft = Offset.Zero,
                        size = Size(origin.width, origin.height),
                        cornerRadius = CornerRadius(6.dp.toPx()),
                        style = Stroke(
                            width = stroke,
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(6.dp.toPx(), 5.dp.toPx())
                            )
                        )
                    )
                }
            }
        }

        // 窗体：1dp 清晰描边 + 12dp 阴影，确保浅色瓷白底上边界利落。
        Box(
            Modifier
                .graphicsLayer {
                    translationX = rect.left
                    translationY = rect.top
                    shadowElevation = 12.dp.toPx()
                    shape = RoundedCornerShape(Rhythm.CornerMedium)
                    clip = true
                }
                .size(
                    with(density) { widthPx.toDp() },
                    with(density) { heightPx.toDp() }
                )
                .border(1.dp, frameBorder, RoundedCornerShape(Rhythm.CornerMedium))
                .pointerInput(viewport) {
                    detectTapGestures(
                        onTap = {
                            machine = reduceMini(machine, MiniEvent.Tap)
                            interactionTick++
                        },
                        onDoubleTap = {
                            if (controller.miniTransform.value.scale > 1f) {
                                controller.resetMiniTransform()
                            } else {
                                controller.updateMiniTransform(2f, 0f, 0f)
                            }
                            interactionTick++
                        }
                    )
                }
                .pointerInput(viewport) {
                    detectDragGestures(
                        onDragStart = {
                            if (controller.miniTransform.value.scale <= 1f) {
                                machine = reduceMini(machine, MiniEvent.Down())
                                machine = reduceMini(machine, MiniEvent.Move(beyondSlop = true))
                                dragOrigin = latestRect.value
                            }
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            val t = controller.miniTransform.value
                            if (t.scale > 1f) {
                                val maxX = (t.scale - 1f) * latestRect.value.width / 2f
                                val maxY = (t.scale - 1f) * latestRect.value.height / 2f
                                controller.updateMiniTransform(
                                    t.scale,
                                    (t.offsetX + drag.x).coerceIn(-maxX, maxX),
                                    (t.offsetY + drag.y).coerceIn(-maxY, maxY)
                                )
                            } else if (machine.phase == MiniPhase.Dragging && viewport.width > 0 && viewport.height > 0) {
                                val r = controller.miniRect.value
                                controller.updateMiniRect(
                                    r.copy(
                                        x = r.x + drag.x / viewport.width,
                                        y = r.y + drag.y / viewport.height
                                    ),
                                    persist = false
                                )
                            }
                        },
                        onDragEnd = {
                            if (machine.phase == MiniPhase.Dragging && controller.miniTransform.value.scale <= 1f) {
                                val snapped = controller.snapMiniRect(controller.miniRect.value)
                                controller.updateMiniRect(snapped, persist = true)
                            }
                            dragOrigin = null
                            if (machine.phase == MiniPhase.Dragging) {
                                machine = reduceMini(machine, MiniEvent.Up)
                            }
                        },
                        onDragCancel = {
                            dragOrigin = null
                            if (machine.phase == MiniPhase.Dragging) {
                                machine = reduceMini(machine, MiniEvent.Up)
                            }
                        }
                    )
                }
        ) {
            val compactChrome = widthPx < with(density) { 160.dp.toPx() }
            if (!compactChrome) {
                PlaybackHdrBadge(
                    controlsVisible = machine.phase == MiniPhase.ControlsVisible,
                    hideWhenControlsVisible = false,
                    density = HdrBadgeDensity.MICRO,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                )
            }

            if (buffering && error == null) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(22.dp),
                    color = MiniOnScrim,
                    strokeWidth = 1.5.dp,
                    trackColor = MiniOnScrim.copy(alpha = 0.2f)
                )
            }

            error?.let { errMsg ->
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.76f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        errMsg,
                        style = YoruType.BodySmall.copy(color = MiniOnScrimMuted, lineHeight = 16.sp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row {
                        TextAction("重试", {
                            controller.retryPlayback()
                            interactionTick++
                        }, color = skin.accentStage)
                        Spacer(Modifier.width(14.dp))
                        TextAction("关闭", onClose, color = MiniOnScrimMuted)
                    }
                }
            }
            AnimatedVisibility(
                visible = machine.phase == MiniPhase.ControlsVisible,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                            )
                        ),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (!compactChrome) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 0.dp)
                                .padding(bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            MiniSeekBar(
                                position = tickState.positionMs,
                                duration = tickState.durationMs,
                                onDraggingChange = { dragging ->
                                    scrubbing = dragging
                                    if (!dragging) interactionTick++
                                },
                                onSeek = { ms ->
                                    controller.player.seekTo(ms)
                                    interactionTick++
                                }
                            )
                            Spacer(Modifier.height(2.dp))
                            MiniVolumeBar(
                                volume = volume,
                                maxVolume = maxVolume,
                                onChange = { v ->
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                                    volumeRev++
                                    interactionTick++
                                }
                            )
                        }
                    }
                }
            }

            if (handlesVisible) {
                cornerHandle(MiniCorner.TOP_LEFT, Alignment.TopStart)
                if (machine.phase == MiniPhase.Resizing) {
                    cornerHandle(MiniCorner.TOP_RIGHT, Alignment.TopEnd)
                }
                cornerHandle(MiniCorner.BOTTOM_RIGHT, Alignment.BottomEnd)
                cornerHandle(MiniCorner.BOTTOM_LEFT, Alignment.BottomStart)
            }
        }

        if (machine.phase == MiniPhase.ControlsVisible) {
            val btnPx = with(density) { 32.dp.toPx() }
            val padPx = with(density) { 4.dp.toPx() }
            val canStep = controller.miniHasPlaylist
            val vpW = viewport.width.toFloat()
            val vpH = viewport.height.toFloat()

            @Composable
            fun chromeButton(
                slot: MiniChromeSlot,
                description: String,
                enabled: Boolean = true,
                onClick: () -> Unit,
                content: @Composable () -> Unit
            ) {
                val off = MiniWindowMath.chromeOffset(
                    slot = slot,
                    rectLeft = rect.left,
                    rectTop = rect.top,
                    rectRight = rect.right,
                    rectBottom = rect.bottom,
                    viewportW = vpW,
                    viewportH = vpH,
                    buttonPx = btnPx,
                    padPx = padPx
                )
                Box(
                    Modifier
                        .graphicsLayer {
                            translationX = off.x
                            translationY = off.y
                        }
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = if (enabled) 0.72f else 0.42f))
                        .clickNoRipple(enabled = enabled, onClick = onClick),
                    contentAlignment = Alignment.Center
                ) {
                    content()
                }
            }

            chromeButton(slot = MiniChromeSlot.CLOSE, description = "关闭", onClick = onClose) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "关闭",
                    tint = MiniOnScrim,
                    modifier = Modifier.size(16.dp)
                )
            }
            chromeButton(
                slot = MiniChromeSlot.PREV,
                description = "上一个",
                enabled = canStep,
                onClick = {
                    controller.miniStep(-1)
                    interactionTick++
                }
            ) {
                Icon(
                    Icons.Outlined.SkipPrevious,
                    contentDescription = "上一个",
                    tint = MiniOnScrim.copy(alpha = if (canStep) 1f else 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }
            chromeButton(
                slot = MiniChromeSlot.NEXT,
                description = "下一个",
                enabled = canStep,
                onClick = {
                    controller.miniStep(1)
                    interactionTick++
                }
            ) {
                Icon(
                    Icons.Outlined.SkipNext,
                    contentDescription = "下一个",
                    tint = MiniOnScrim.copy(alpha = if (canStep) 1f else 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }
            chromeButton(
                slot = MiniChromeSlot.PAUSE,
                description = if (isPlaying) "暂停" else "播放",
                onClick = {
                    controller.toggleMiniPause()
                    interactionTick++
                }
            ) {
                Icon(
                    if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "暂停" else "播放",
                    tint = MiniOnScrim,
                    modifier = Modifier.size(16.dp)
                )
            }
            chromeButton(
                slot = MiniChromeSlot.FULLSCREEN,
                description = "恢复全屏",
                onClick = {
                    machine = reduceMini(machine, MiniEvent.DoubleTap)
                    onRestore()
                }
            ) {
                Icon(
                    Icons.Outlined.Fullscreen,
                    contentDescription = "恢复全屏",
                    tint = MiniOnScrim,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (machine.phase == MiniPhase.Resizing) {
            Box(
                Modifier
                    .graphicsLayer {
                        translationX = rect.left
                        translationY = rect.bottom + 8.dp.toPx()
                    }
                    .width(with(density) { widthPx.toDp() }),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "${(miniRect.widthFraction * 100).roundToInt()}%",
                    style = YoruType.Time.copy(color = Noir.Bone72)
                )
            }
        }
    }
}
