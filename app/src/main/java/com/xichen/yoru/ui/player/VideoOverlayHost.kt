package com.xichen.yoru.ui.player

import android.view.View
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.xichen.yoru.Yoru
import com.xichen.yoru.player.PlayMode
import com.xichen.yoru.player.applySubtitleStyle
import com.xichen.yoru.player.YoruPlayerViews
import com.xichen.yoru.ui.nav.KeepScreenOn
import com.xichen.yoru.ui.nav.Screen
import com.xichen.yoru.ui.nav.YoruViewModel

/**
 * 全局视频浮层（docs/03 §3.2）。
 *
 * 唯一 AndroidView(PlayerView/TextureView) 常驻在 YoruRoot 根 Box、AnimatedContent 之外，
 * 任何导航转场都不重建画面。几何由 Animatable<Rect> 驱动：
 * - FULLSCREEN：播放器页对齐 Chrome 上报的占位矩形；Feed 页跟随 pager 偏移平移；
 * - MINI：归一化持久化矩形 × 视口，240ms fast-out-slow-in 收缩/展开。
 *
 * 层级契约「nav 内容 < 视频 < 播放器 Chrome < MessageHost」用单视图动态 zIndex 达成：
 * 全屏态 zIndex=-1 沉到导航内容之下，舞台页面透明透出画面，Chrome 天然压在视频上；
 * 小窗态 zIndex=1 浮到所有页面/面板之上（MessageHost zIndex=2 仍可盖过小窗）。
 * 视图只有一个槽位，zIndex 变化只改绘制顺序，不触发 detach/重建。
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoOverlayHost(vm: YoruViewModel, modifier: Modifier = Modifier) {
    val controller = Yoru.playback
    val mode by controller.mode.collectAsStateWithLifecycle()
    val miniRect by controller.miniRect.collectAsStateWithLifecycle()
    val videoAspect by controller.videoAspect.collectAsStateWithLifecycle()
    val transform by controller.transform.collectAsStateWithLifecycle()
    val miniTransform by controller.miniTransform.collectAsStateWithLifecycle()
    val resizeMode by controller.resizeMode.collectAsStateWithLifecycle()
    val preferSurface by controller.preferSurfaceView.collectAsStateWithLifecycle()
    val stageRect by controller.stageRect.collectAsStateWithLifecycle()
    val feedOffset by controller.feedOffset.collectAsStateWithLifecycle()
    val isPlaying by controller.isPlaying.collectAsStateWithLifecycle()
    val settings by Yoru.settings.state.collectAsStateWithLifecycle()

    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LaunchedEffect(viewport, statusTop, navBottom, density) {
        if (viewport.width == 0 || viewport.height == 0) return@LaunchedEffect
        with(density) {
            controller.setViewport(
                viewport.width.toFloat(),
                viewport.height.toFloat(),
                density.density,
                statusTop.toPx(),
                navBottom.toPx()
            )
        }
    }

    val topScreen = vm.stack.lastOrNull()?.screen
    val w = viewport.width.toFloat()
    val h = viewport.height.toFloat()
    val target: Rect? = when {
        mode == PlayMode.HIDDEN -> null
        mode == PlayMode.MINI -> {
            if (w <= 0f || h <= 0f) null else {
                val width = miniRect.widthFraction * w
                val height = width / videoAspect.coerceAtLeast(0.1f)
                Rect(miniRect.x * w, miniRect.y * h, miniRect.x * w + width, miniRect.y * h + height)
            }
        }
        topScreen is Screen.Player -> stageRect?.let {
            Rect(it.left, it.top, it.left + it.width, it.top + it.height)
        }
        topScreen is Screen.Feed -> {
            if (w <= 0f || h <= 0f) null else {
                // 当前页随 pager 偏移平移：页顶 = -offsetFraction * 页高。
                val top = -feedOffset * h
                Rect(0f, top, w, top + h)
            }
        }
        else -> null
    }

    val animRect = remember {
        Animatable(
            Rect.Zero,
            TwoWayConverter(
                convertToVector = { r: Rect -> AnimationVector4D(r.left, r.top, r.right, r.bottom) },
                convertFromVector = { v: AnimationVector4D -> Rect(v.v1, v.v2, v.v3, v.v4) }
            )
        )
    }
    var initialized by remember { mutableStateOf(false) }
    var lastMode by remember { mutableStateOf(PlayMode.HIDDEN) }
    var miniSettled by remember { mutableStateOf(false) }

    LaunchedEffect(mode, target) {
        val t = target ?: run {
            if (mode != PlayMode.MINI) miniSettled = false
            return@LaunchedEffect
        }
        if (!initialized || animRect.value == Rect.Zero) {
            animRect.snapTo(t)
            initialized = true
            lastMode = mode
            miniSettled = mode == PlayMode.MINI
            return@LaunchedEffect
        }
        if (mode != lastMode) {
            lastMode = mode
            if (mode == PlayMode.MINI) miniSettled = false
            // 收缩/展开 240ms fast-out-slow-in（动效时长表）。
            animRect.animateTo(t, tween(240, easing = FastOutSlowInEasing))
            miniSettled = mode == PlayMode.MINI
        } else if (mode == PlayMode.MINI && !miniSettled) {
            // 转场进行中视口/安全区变化：平滑重定向，不截断动画。
            animRect.animateTo(t, tween(240, easing = FastOutSlowInEasing))
            miniSettled = true
        } else {
            // Feed 跟手偏移、拖动小窗、布局上报：1:1 跟随，不做动画。
            animRect.snapTo(t)
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (target != null) 1f else 0f,
        animationSpec = tween(140),
        label = "video-overlay-alpha"
    )

    // 播放期间保持亮屏：所有权上提后从 Feed/Player 页面收归这里，
    // 小窗跨页存活时也不会被页面退场关掉。
    if (mode != PlayMode.HIDDEN && isPlaying) KeepScreenOn()

    val rect = animRect.value
    val widthDp = with(density) { rect.width.coerceAtLeast(0f).toDp() }
    val heightDp = with(density) { rect.height.coerceAtLeast(0f).toDp() }
    val activeTransform = if (mode == PlayMode.MINI) miniTransform else transform
    // SurfaceView 是独立窗口，Compose 的缩放/位移带不动它；小窗也恒用 TextureView。
    val useSurface = preferSurface && mode == PlayMode.FULLSCREEN

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it }
            .zIndex(if (mode == PlayMode.MINI) 1f else -1f)
            .let { base ->
                // 真 HDR 稳定全屏/Feed 时不额外建离屏 graphicsLayer，避免 HyperOS/ColorOS 打回 SDR。
                if (!useSurface || alpha < 0.99f) base.graphicsLayer { this.alpha = alpha } else base
            }
    ) {
        val positionModifier = if (useSurface) {
            Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(widthDp, heightDp)
        } else {
            Modifier
                .graphicsLayer {
                    translationX = rect.left
                    translationY = rect.top
                    clip = true
                }
                .size(widthDp, heightDp)
        }
        val viewModifier = if (useSurface) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = activeTransform.scale
                    scaleY = activeTransform.scale
                    translationX = activeTransform.offsetX
                    translationY = activeTransform.offsetY
                }
        }
        Box(positionModifier) {
            AndroidView(
                factory = { ctx ->
                    YoruPlayerViews(ctx).let { views -> views.container.apply { tag = views } }
                },
                onRelease = { container ->
                    (container.tag as? YoruPlayerViews)?.release()
                },
                update = { container ->
                    val views = container.tag as? YoruPlayerViews ?: return@AndroidView
                    // 小窗恒 FIT（原比例）；全屏/Feed 跟随页面设置的 resize 模式。
                    val effectiveResize = if (mode == PlayMode.MINI) {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    } else {
                        resizeMode
                    }
                    val view = views.attach(controller.player, useSurface, effectiveResize)
                    container.visibility = if (mode == PlayMode.HIDDEN && alpha <= 0.01f) View.GONE else View.VISIBLE
                    if (mode == PlayMode.MINI && viewport.width > 0) {
                        // 小窗里按窗宽缩放字幕字号，避免 22sp 字幕糊满 160dp 小窗。
                        val scale = (rect.width / viewport.width).coerceIn(0.25f, 1f)
                        view.applySubtitleStyle(
                            settings.copy(
                                subtitleFontSize = (settings.subtitleFontSize * scale).toInt().coerceAtLeast(8)
                            )
                        )
                    } else {
                        view.applySubtitleStyle(settings)
                    }
                },
                modifier = viewModifier
            )
        }

        if (mode == PlayMode.MINI && miniSettled && alpha > 0.9f && viewport.width > 0) {
            MiniWindow(
                rect = rect,
                viewport = viewport,
                onRestore = { vm.restoreMini() },
                onClose = {
                    controller.closeMini()
                    vm.clearMiniReturn()
                }
            )
        }
    }
}