package com.xichen.yoru.ui.manga

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import com.xichen.yoru.data.ComicDirection
import com.xichen.yoru.ui.player.VideoGestureState

/** 横翻单击分区（design §3.4.1 / §5-7）。条漫单击一律唤醒控制条。 */
enum class TapZone { PREV, NEXT, CONTROLS }

/**
 * 阅读器纯规则，无 Android 依赖，JVM 可测。
 *
 * 仲裁遵循 design §5：放大态锁定翻页由调用方用 [VideoGestureState.isZoomed] 守卫；
 * 这里只给出未放大时的分区与方向语义。
 */
object ReaderRules {
    /** 左右各 20% 为翻页热区，中央 60% 唤醒控制条。 */
    const val EDGE_FRACTION = 0.20f

    /** 双击放大倍率（design §5：图片/漫画双击 = 2x）。 */
    const val DOUBLE_TAP_SCALE = 2f

    /**
     * 单击落点 → 动作。
     * 右开：点左缘前进、点右缘后退；左开相反；中央唤醒控制条；条漫全幅唤醒。
     */
    fun tapZone(fractionX: Float, direction: ComicDirection): TapZone {
        if (direction == ComicDirection.WEBTOON) return TapZone.CONTROLS
        val x = fractionX.coerceIn(0f, 1f)
        val left = x < EDGE_FRACTION
        val right = x > 1f - EDGE_FRACTION
        if (!left && !right) return TapZone.CONTROLS
        return if (direction == ComicDirection.RIGHT) {
            if (left) TapZone.NEXT else TapZone.PREV
        } else {
            if (left) TapZone.PREV else TapZone.NEXT
        }
    }

    /** 按本记忆覆盖全局默认；无记忆走全局。 */
    fun resolveDirection(saved: ComicDirection?, global: ComicDirection): ComicDirection =
        saved ?: global

    /** 页码夹取：空源回 0，否则落在 [0, count-1]。 */
    fun clampPage(page: Int, count: Int): Int =
        if (count <= 0) 0 else page.coerceIn(0, count - 1)

    /**
     * 打开阅读器的起始页。图片流始终尊重传入的 [startIndex]
     * （0 表示第一张，不能当成「未指定」）。
     * 压缩包从浏览页打开时常传 0，此时才回落到按本记忆。
     */
    fun initialPage(startIndex: Int, isArchive: Boolean, savedPage: Int): Int =
        if (isArchive && startIndex == 0) savedPage else startIndex
}

/**
 * 双击落点放大：以双击点为中心放大到 [ReaderRules.DOUBLE_TAP_SCALE]。
 * 复用 [VideoGestureState.applyPinch] 的钳制数学（1–5x、平移边界），不另造一套。
 */
fun zoomToTap(state: VideoGestureState, tap: Offset) {
    val size = state.pageSize
    if (size.width == 0 || size.height == 0) return
    val next = ReaderRules.DOUBLE_TAP_SCALE
    val pan = Offset(
        (size.width / 2f - tap.x) * (next - 1f),
        (size.height / 2f - tap.y) * (next - 1f)
    )
    state.applyPinch(next, pan)
}

/**
 * 漫画舞台的缩放/平移手势层，复用视频手势基建 [VideoGestureState]。
 *
 * 捏合 1–5x；放大态单指拖动 = 平移（边界钳制、无回弹）；未放大时拖动不接管，
 * 交给 HorizontalPager（横翻）或 LazyColumn（条漫）翻页。单击/双击分区由调用方
 * 另挂 detectTapGestures，落在控件上的触摸由控件先消费（design §5-2）。
 *
 * @param enabled 仅当前页接管（横翻只有活动页挂手势）。
 * @param onZoomChanged 倍率跨越 1x 时回调，供上层退场控制条、先退缩放的返回仲裁。
 */
fun Modifier.comicZoom(
    state: VideoGestureState,
    enabled: Boolean,
    onZoomChanged: () -> Unit = {}
): Modifier = this
    .onSizeChanged { state.setSize(it) }
    .pointerInput(state, enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } >= 2) {
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    if (zoom != 1f || pan != Offset.Zero) {
                        val wasZoomed = state.isZoomed
                        state.applyPinch(zoom, pan)
                        event.changes.forEach { it.consume() }
                        if (wasZoomed != state.isZoomed) onZoomChanged()
                    }
                }
                if (event.changes.none { it.pressed }) break
            }
        }
    }
    .pointerInput(state, enabled, state.isZoomed) {
        if (!enabled || !state.isZoomed) return@pointerInput
        detectDragGestures { change, drag ->
            change.consume()
            state.panBy(drag)
        }
    }