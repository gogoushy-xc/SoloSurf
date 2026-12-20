package com.xichen.yoru.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import kotlinx.coroutines.delay

/**
 * 播放器 UI 的共用节奏。
 *
 * Media3 的 Player 不把 position 暴露成可观察状态，进度条与时间文本只能定时读；
 * 控制条的自动收起也是同一个套路。这两件事以前在 Feed 与全屏播放器各写一份，
 * 间隔、键、边界条件都靠人肉对齐，所以收到这里。
 */
data class PlayerTick(
    val positionMs: Long,
    val durationMs: Long
)

/**
 * 每 [intervalMs] 读一次播放位置。
 *
 * 立刻读第一帧，再进入间隔轮询；[player] 为空（页面还没建好播放器）时保持 0，
 * 不会让进度条闪回起点。
 */
@Composable
fun rememberPlayerTick(player: Player?, intervalMs: Long = TICK_INTERVAL_MS): PlayerTick {
    var positionMs by remember(player) { mutableLongStateOf(0L) }
    var durationMs by remember(player) { mutableLongStateOf(0L) }
    LaunchedEffect(player, intervalMs) {
        val p = player ?: return@LaunchedEffect
        while (true) {
            positionMs = p.currentPosition
            durationMs = p.duration.coerceAtLeast(0L)
            delay(intervalMs)
        }
    }
    return PlayerTick(positionMs, durationMs)
}

/**
 * 控制条自动收起：可见、在播、且没有被面板之类“按住”时才计时。
 * [wake] 每次变化（用户点了屏幕、切了轨道）都会重新开始倒计时。
 */
@Composable
fun autoHideControls(
    visible: Boolean,
    playing: Boolean,
    seconds: Int,
    wake: Any? = Unit,
    hold: Boolean = false,
    onHide: () -> Unit
) {
    LaunchedEffect(visible, playing, seconds, wake, hold) {
        if (visible && playing && !hold) {
            delay(seconds * 1_000L)
            onHide()
        }
    }
}

private const val TICK_INTERVAL_MS = 250L
