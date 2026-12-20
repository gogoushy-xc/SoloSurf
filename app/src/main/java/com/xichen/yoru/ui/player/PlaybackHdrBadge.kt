package com.xichen.yoru.ui.player

import android.content.res.Configuration
import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xichen.yoru.Yoru
import com.xichen.yoru.ui.components.HdrBadge
import com.xichen.yoru.ui.components.HdrBadgeDensity
import com.xichen.yoru.ui.components.HdrBadgeSurface
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

/** 右上角 HDR 角标的通用安全边距（dp），纯数据结果，可 JVM 单测。 */
data class HdrBadgeCornerPadding(
    val topDp: Int,
    val endDp: Int
)

/**
 * 跨设备通用安全角距计算（覆盖小米 17 Pro Max 大 R 角、OPPO Find X8 微曲挖孔、Redmi K Pad 无挖孔大屏等）：
 * - 不将状态栏/挖孔 inset 与防圆角保底值硬相加，避免竖屏下移 60dp+ 骑在黑边接缝上；
 * - 优先读取系统硬件右上角圆角半径 [cornerRadiusDp]（Android 12+ RoundedCorner API），
 *   按内切弦安全系数换算防裁切边距，并与挖孔/状态栏取 max；
 * - 状态栏可见时（topInsetDp > 0）紧贴状态栏下方 6dp，稳稳落在上方黑边区内；
 * - 沉浸隐藏状态栏时（topInsetDp == 0）按圆角保底贴合右上角，不裁切也不飘在画面中央。
 */
internal fun computeHdrBadgeCornerPadding(
    topInsetDp: Int,
    endInsetDp: Int,
    cornerRadiusDp: Int,
    isTablet: Boolean,
    isLandscape: Boolean
): HdrBadgeCornerPadding {
    val effectiveRadius = if (cornerRadiusDp > 0) {
        cornerRadiusDp
    } else {
        if (isTablet) 16 else 34
    }
    val cornerTopClearance = (effectiveRadius * 0.45f).roundToInt().coerceIn(12, 22)
    val cornerEndClearance = (effectiveRadius * 0.65f).roundToInt().coerceIn(14, 28)

    val topDp = if (topInsetDp > 0) {
        max(topInsetDp + 6, cornerTopClearance)
    } else {
        max(cornerTopClearance, if (isLandscape) 14 else 16)
    }

    val endDp = if (endInsetDp > 0) {
        max(endInsetDp + 8, cornerEndClearance)
    } else {
        if (isLandscape) cornerEndClearance else max(16, (cornerEndClearance * 0.72f).roundToInt())
    }

    return HdrBadgeCornerPadding(topDp = topDp, endDp = endDp)
}

/**
 * 硬件感知右上角安全边距：动态读取 statusBars、displayCutout 与 Android 12+ 硬件 RoundedCorner，
 * 在手机竖屏、横屏左右挖孔、大圆角屏与 16:10 平板上均保持贴角、防裁切且不骑跨画面黑边。
 */
fun Modifier.playbackHdrBadgeSafePadding(): Modifier = composed {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val config = LocalConfiguration.current
    val view = LocalView.current

    val statusTopPx = WindowInsets.statusBars.getTop(density)
    val cutoutTopPx = WindowInsets.displayCutout.getTop(density)
    val cutoutEndPx = if (layoutDirection == LayoutDirection.Rtl) {
        WindowInsets.displayCutout.getLeft(density, layoutDirection)
    } else {
        WindowInsets.displayCutout.getRight(density, layoutDirection)
    }

    val cornerRadiusPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val pos = if (layoutDirection == LayoutDirection.Rtl) {
            RoundedCorner.POSITION_TOP_LEFT
        } else {
            RoundedCorner.POSITION_TOP_RIGHT
        }
        view.rootWindowInsets?.getRoundedCorner(pos)?.radius ?: 0
    } else {
        0
    }

    val topInsetDp = with(density) { max(statusTopPx, cutoutTopPx).toDp().value.roundToInt() }
    val endInsetDp = with(density) { cutoutEndPx.toDp().value.roundToInt() }
    val cornerRadiusDp = with(density) { cornerRadiusPx.toDp().value.roundToInt() }
    val isTablet = config.smallestScreenWidthDp >= 600
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE

    val safe = computeHdrBadgeCornerPadding(
        topInsetDp = topInsetDp,
        endInsetDp = endInsetDp,
        cornerRadiusDp = cornerRadiusDp,
        isTablet = isTablet,
        isLandscape = isLandscape
    )
    padding(top = safe.topDp.dp, end = safe.endDp.dp)
}

/**
 * 播放画面角落的瞬时 HDR 指示胶囊：
 * - 起播或色彩模式切换时轻柔浮现 3 秒后自动隐去，不遮挡正片；
 * - 在全屏播放器与 Feed 中设置 [hideWhenControlsVisible] = true，控制栏展开时自动让位给顶栏内置胶囊，
 *   彻底消除右上角与设置/信息按钮重叠的问题；
 * - 小窗模式传 [hideWhenControlsVisible] = false 与 [HdrBadgeDensity.MICRO]，始终使用暗房玻璃材质。
 */
@Composable
fun PlaybackHdrBadge(
    controlsVisible: Boolean,
    modifier: Modifier = Modifier,
    hideWhenControlsVisible: Boolean = true,
    density: HdrBadgeDensity = HdrBadgeDensity.COMPACT
) {
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    val hdr by Yoru.playback.hdr.collectAsStateWithLifecycle()
    val state by Yoru.playback.hdrState.collectAsStateWithLifecycle()
    val hdrMode by Yoru.playback.hdrColorMode.collectAsStateWithLifecycle()
    val session by Yoru.playback.session.collectAsStateWithLifecycle()
    var flashVisible by remember { mutableStateOf(false) }

    LaunchedEffect(session?.entry?.uri, hdr, state, hdrMode, settings.showHdrBadge) {
        if (settings.showHdrBadge && hdr.isHdr) {
            flashVisible = true
            delay(3_000L)
            flashVisible = false
        } else {
            flashVisible = false
        }
    }

    val visible = settings.showHdrBadge && hdr.isHdr && if (hideWhenControlsVisible) {
        !controlsVisible && flashVisible
    } else {
        controlsVisible || flashVisible
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(240)),
        modifier = modifier
    ) {
        HdrBadge(
            kind = hdr,
            state = state,
            surface = HdrBadgeSurface.STAGE,
            density = density
        )
    }
}

/**
 * 嵌入播放器顶栏与 Feed 信息行的原生 HDR 指示胶囊。
 * 控制栏可见时直接随顶栏排版对齐，不漂浮、不抢按钮位置。
 */
@Composable
fun PlaybackInlineHdrBadge(
    modifier: Modifier = Modifier,
    density: HdrBadgeDensity = HdrBadgeDensity.COMPACT
) {
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()
    val hdr by Yoru.playback.hdr.collectAsStateWithLifecycle()
    val state by Yoru.playback.hdrState.collectAsStateWithLifecycle()
    if (!settings.showHdrBadge || !hdr.isHdr) return
    HdrBadge(
        kind = hdr,
        state = state,
        modifier = modifier,
        surface = HdrBadgeSurface.STAGE,
        density = density
    )
}
