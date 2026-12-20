package com.xichen.yoru.util

/** 全局手势仲裁顺序，数字越小优先级越高；所有页面共用，禁止页内自定义覆盖。 */
enum class GestureLayer(val priority: Int) {
    MINI_WINDOW(0),
    EXPLICIT_CONTROL(1),
    ZOOMED(2),
    DOUBLE_TAP(3),
    LONG_PRESS_EDGE(4),
    HORIZONTAL_SWIPE(5),
    SINGLE_TAP(6),
    VERTICAL_SWIPE(7)
}

/**
 * 手势规范的唯一来源。互斥由 Compose `detectTapGestures` 承担，
 * 这里锁住优先级、超时与阈值，避免各页各自演化出冲突判定。
 */
object GestureArbiter {
    const val DOUBLE_TAP_TIMEOUT_MS = 300L
    const val LONG_PRESS_TIMEOUT_MS = 500L
    const val SLOP_DP = 8
    const val ZOOM_FACTOR = 2f

    val order: List<GestureLayer> = GestureLayer.entries.sortedBy { it.priority }

    fun resolve(candidates: Collection<GestureLayer>): GestureLayer? =
        candidates.minByOrNull { it.priority }

    /** 双击放大：小窗命中区、显式控件优先，放大态下双击仍负责复原。 */
    fun canZoom(miniHit: Boolean, controlHit: Boolean): Boolean = !miniHit && !controlHit

    /** 暂停只允许发生在显式控件层（控制条主按钮 / 小窗暂停键 / 媒体键）。 */
    fun pauseAllowedOn(layer: GestureLayer): Boolean = layer == GestureLayer.EXPLICIT_CONTROL

    /**
     * 侧边长按加速：左右各占画面宽度的 [EDGE_FRACTION]。
     * 中央区域不触发，避免和单击唤出控制条抢手势。
     */
    const val EDGE_FRACTION = 1f / 3f

    fun isLongPressEdge(x: Float, width: Float): Boolean {
        if (width <= 0f) return false
        val ratio = x / width
        return ratio <= EDGE_FRACTION || ratio >= 1f - EDGE_FRACTION
    }
}
