package com.xichen.yoru.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType
import com.xichen.yoru.util.GestureArbiter
import java.util.Locale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 单击、双击与侧边长按加速共用同一套点按检测，避免两套 pointerInput 互相抢事件。
 * 长按一旦生效，松开时不再当成单击，控制条不会跟着闪一下。
 */
fun Modifier.videoTapAndHold(
    holdEnabled: Boolean,
    isZoomed: Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
): Modifier = composed {
    val latestTap by rememberUpdatedState(onTap)
    val latestDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestHoldStart by rememberUpdatedState(onHoldStart)
    val latestHoldEnd by rememberUpdatedState(onHoldEnd)
    val latestHoldEnabled by rememberUpdatedState(holdEnabled)
    val latestZoomed by rememberUpdatedState(isZoomed)
    pointerInput(Unit) {
        var heldThisPress = false
        detectTapGestures(
            onTap = {
                if (!heldThisPress) latestTap()
                heldThisPress = false
            },
            onDoubleTap = { latestDoubleTap() },
            onPress = { offset ->
                heldThisPress = false
                val canHold = latestHoldEnabled &&
                    !latestZoomed &&
                    GestureArbiter.isLongPressEdge(offset.x, size.width.toFloat())
                if (!canHold) {
                    tryAwaitRelease()
                    return@detectTapGestures
                }
                coroutineScope {
                    val job = launch {
                        delay(GestureArbiter.LONG_PRESS_TIMEOUT_MS)
                        heldThisPress = true
                        latestHoldStart()
                    }
                    try {
                        tryAwaitRelease()
                    } finally {
                        val started = heldThisPress
                        job.cancel()
                        if (started) {
                            heldThisPress = false
                            latestHoldEnd()
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun HoldSpeedHud(rate: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(Rhythm.CornerMedium))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(Rhythm.Hairline, Noir.Bone26, RoundedCornerShape(Rhythm.CornerMedium))
            .padding(horizontal = 22.dp, vertical = 12.dp)
    ) {
        Text(
            String.format(Locale.US, "%.1fx", rate),
            style = YoruType.T7.copy(fontFamily = FontFamily.Monospace, color = Noir.Bone)
        )
    }
}

/**
 * 双击放大/复原的角标。
 *
 * 画面缩放本身是渐进的，双击后如果没有任何提示，用户会以为没生效。
 * 只在手势落下瞬间闪一下倍率，和长按倍速用同一套视觉。
 */
@Composable
fun ZoomHud(zoomed: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(Rhythm.CornerMedium))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(Rhythm.Hairline, Noir.Bone26, RoundedCornerShape(Rhythm.CornerMedium))
            .padding(horizontal = 22.dp, vertical = 12.dp)
    ) {
        Text(
            if (zoomed) "2×" else "1×",
            style = YoruType.T7.copy(fontFamily = FontFamily.Monospace, color = Noir.Bone)
        )
    }
}
