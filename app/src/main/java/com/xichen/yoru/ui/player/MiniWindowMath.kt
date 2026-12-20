package com.xichen.yoru.ui.player

import com.xichen.yoru.player.MiniRect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 小窗几何与手势状态机的纯函数层。
 *
 * 全部归一化坐标（x/y/widthFraction 相对视口），不依赖任何 Android/Compose 类型，
 * 边界行为由 JVM 单测锁死。视口尺寸只用来取宽高比与把 dp 阈值换算成归一化比例，
 * 调用方负责换算（见 PlaybackController.setViewport 与 MiniWindow）。
 */

/** 视口像素尺寸；只有宽高比参与运算，单位无关。 */
data class MiniSize(val width: Float, val height: Float) {
    val aspect: Float get() = if (height > 0f) width / height else 1f
}

/**
 * 小窗活动的垂直范围（归一化）：[minY, maxY] 之间是状态栏与导航栏之间的可用区。
 * width/height 为视口像素尺寸。
 */
data class MiniBounds(
    val width: Float,
    val height: Float,
    val minY: Float = 0f,
    val maxY: Float = 1f
) {
    val aspect: Float get() = if (height > 0f) width / height else 1f
}

enum class MiniCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/** 小窗裁剪层外的控制按钮槽位。 */
enum class MiniChromeSlot { CLOSE, PREV, NEXT, PAUSE, FULLSCREEN }

/** 裁剪层外控制按钮的左上角像素坐标。 */
data class MiniPxOffset(val x: Float, val y: Float)

object MiniWindowMath {

    const val DEFAULT_WIDTH_FRACTION = 0.4f
    private const val FALLBACK_VIDEO_ASPECT = 16f / 9f

    /** 视频原比例下的窗高占比：h = w * 视口宽高比 / 视频宽高比。 */
    fun heightFraction(widthFraction: Float, viewportAspect: Float, videoAspect: Float): Float {
        val va = if (videoAspect > 0f) videoAspect else FALLBACK_VIDEO_ASPECT
        val vp = if (viewportAspect > 0f) viewportAspect else 1f
        return (widthFraction * vp / va).coerceAtLeast(0f)
    }

    /** 默认位：右上角，距边 margin（归一化），宽 [widthFraction]。 */
    fun defaultRect(
        bounds: MiniBounds,
        videoAspect: Float,
        marginX: Float,
        marginY: Float,
        widthFraction: Float = DEFAULT_WIDTH_FRACTION
    ): MiniRect {
        val w = widthFraction.coerceIn(0f, 1f)
        val h = heightFraction(w, bounds.aspect, videoAspect)
        val x = (1f - marginX - w).coerceAtLeast(0f)
        val y = (bounds.minY + marginY).coerceIn(bounds.minY, max(bounds.minY, bounds.maxY - h))
        return MiniRect(x, y, w)
    }

    /**
     * 钳制：宽在 [minWidth, maxWidth] 内；整体落在可用区里。
     * 视口过窄导致 minWidth > maxWidth 时以 maxWidth 为准（保证窗体不出屏）。
     */
    fun clampRect(
        rect: MiniRect,
        bounds: MiniBounds,
        minWidth: Float,
        maxWidth: Float,
        videoAspect: Float
    ): MiniRect {
        val hi = maxWidth.coerceIn(0f, 1f)
        val lo = min(minWidth.coerceAtLeast(0f), hi)
        val w = rect.widthFraction.coerceIn(lo, hi)
        val h = heightFraction(w, bounds.aspect, videoAspect)
        val x = rect.x.coerceIn(0f, max(0f, 1f - w))
        val yTop = bounds.minY.coerceIn(0f, 1f)
        val yBottom = bounds.maxY.coerceIn(yTop, 1f)
        val y = rect.y.coerceIn(yTop, max(yTop, yBottom - h))
        return MiniRect(x, y, w)
    }

    /**
     * 旋转移植：宽度占比保持不变，水平/垂直中心按相对比例重映射，
     * 高度随新视口宽高比重算后钳回可用区。aspectOld/aspectNew 为旧/新视口宽高比。
     */
    fun migrateRect(
        rect: MiniRect,
        bounds: MiniBounds,
        videoAspect: Float,
        aspectOld: Float,
        aspectNew: Float
    ): MiniRect {
        val oldAspect = if (aspectOld > 0f) aspectOld else bounds.aspect
        val newAspect = if (aspectNew > 0f) aspectNew else bounds.aspect
        val w = rect.widthFraction.coerceIn(0f, 1f)
        val hOld = heightFraction(w, oldAspect, videoAspect)
        val hNew = heightFraction(w, newAspect, videoAspect)
        val centerX = rect.x + w / 2f
        val centerY = rect.y + hOld / 2f
        val x = (centerX - w / 2f).coerceIn(0f, max(0f, 1f - w))
        val yTop = bounds.minY.coerceIn(0f, 1f)
        val yBottom = bounds.maxY.coerceIn(yTop, 1f)
        val y = (centerY - hNew / 2f).coerceIn(yTop, max(yTop, yBottom - hNew))
        return MiniRect(x, y, w)
    }

    /** 松手吸附：距左/右缘 [edgeThreshold] 内贴到 [margin]；其余位置不动。 */
    fun snapEdge(
        rect: MiniRect,
        bounds: MiniBounds,
        edgeThreshold: Float,
        margin: Float
    ): MiniRect {
        val w = rect.widthFraction.coerceIn(0f, 1f)
        val threshold = edgeThreshold.coerceAtLeast(0f)
        val m = margin.coerceIn(0f, max(0f, 1f - w))
        val x = when {
            rect.x <= threshold -> m
            rect.x + w >= 1f - threshold -> max(0f, 1f - m - w)
            else -> rect.x
        }.coerceIn(0f, max(0f, 1f - w))
        return rect.copy(x = x)
    }

    /**
     * 四角等比拉伸：对角为锚点，dx/dy 为归一化位移增量。
     * 水平与垂直两个候选取位移更大的一个（角手柄斜向拖动时两轴都有效），
     * 宽钳制在 [minWidth, maxWidth]，高随视频原比例，最后整体钳回 bounds。
     */
    fun resizeFromCorner(
        rect: MiniRect,
        corner: MiniCorner,
        dx: Float,
        dy: Float,
        videoAspect: Float,
        bounds: MiniBounds,
        minWidth: Float,
        maxWidth: Float
    ): MiniRect {
        val va = if (videoAspect > 0f) videoAspect else FALLBACK_VIDEO_ASPECT
        val vp = if (bounds.aspect > 0f) bounds.aspect else 1f
        val w = rect.widthFraction.coerceIn(0f, 1f)
        val h = heightFraction(w, vp, va)
        val signX = if (corner == MiniCorner.TOP_RIGHT || corner == MiniCorner.BOTTOM_RIGHT) 1f else -1f
        val signY = if (corner == MiniCorner.BOTTOM_LEFT || corner == MiniCorner.BOTTOM_RIGHT) 1f else -1f
        val fromX = w + dx * signX
        val fromY = w + dy * signY * va / vp
        val candidate = if (abs(fromX - w) >= abs(fromY - w)) fromX else fromY
        val hi = maxWidth.coerceIn(0f, 1f)
        val lo = min(minWidth.coerceAtLeast(0f), hi)
        val nextW = candidate.coerceIn(lo, hi)
        val nextH = heightFraction(nextW, vp, va)
        // 对角锚点：被拖角的对角在拉伸期间保持不动。
        val anchorX = if (signX > 0) rect.x else rect.x + w
        val anchorY = if (signY > 0) rect.y else rect.y + h
        val nextX = if (signX > 0) anchorX else anchorX - nextW
        val nextY = if (signY > 0) anchorY else anchorY - nextH
        return clampRect(MiniRect(nextX, nextY, nextW), bounds, minWidth, maxWidth, videoAspect)
    }

    /**
     * 控制态按钮放在窗体裁剪层外：关闭在右上角内侧，上一/下一个贴在左右外侧。
     * 贴边时把按钮收回视口内，避免点不到。
     */
    fun chromeOffset(
        slot: MiniChromeSlot,
        rectLeft: Float,
        rectTop: Float,
        rectRight: Float,
        rectBottom: Float,
        viewportW: Float,
        viewportH: Float,
        buttonPx: Float,
        padPx: Float
    ): MiniPxOffset {
        val gapPx = padPx * 3f
        val pairWidth = buttonPx * 2f + gapPx
        val pairLeft = (rectLeft + rectRight - pairWidth) / 2f
        val x = when (slot) {
            MiniChromeSlot.CLOSE -> rectRight - buttonPx - padPx
            MiniChromeSlot.PREV -> rectLeft - buttonPx - padPx
            MiniChromeSlot.NEXT -> rectRight + padPx
            MiniChromeSlot.PAUSE -> pairLeft
            MiniChromeSlot.FULLSCREEN -> pairLeft + buttonPx + gapPx
        }
        val y = when (slot) {
            MiniChromeSlot.CLOSE -> rectTop + padPx
            MiniChromeSlot.PREV, MiniChromeSlot.NEXT -> (rectTop + rectBottom - buttonPx) / 2f
            MiniChromeSlot.PAUSE, MiniChromeSlot.FULLSCREEN -> rectBottom + padPx
        }
        val maxX = (viewportW - buttonPx).coerceAtLeast(0f)
        val maxY = (viewportH - buttonPx).coerceAtLeast(0f)
        return MiniPxOffset(x.coerceIn(0f, maxX), y.coerceIn(0f, maxY))
    }
}

/* ------------------------------------------------------------------------ */

/**
 * 小窗手势状态机（纯 reducer）。
 *
 * 五个状态：Idle / Dragging / Resizing / ControlsVisible / Transitioning。
 * Down 只记录按压目标（窗体或角手柄），超过 8dp 阈值的 Move 才真正进入
 * Dragging/Resizing；非法输入（无按压的 Move、拖动中的 Tap/DoubleTap 等）原样返回。
 */
enum class MiniPhase { Idle, Dragging, Resizing, ControlsVisible, Transitioning }

sealed interface MiniEvent {
    /** corner 非空表示按在角手柄上，空表示窗体。 */
    data class Down(val corner: MiniCorner? = null) : MiniEvent
    data class Move(val beyondSlop: Boolean) : MiniEvent
    data object Up : MiniEvent
    data object Tap : MiniEvent
    data object DoubleTap : MiniEvent
    data object ControlsTimeout : MiniEvent
    data object Rotate : MiniEvent
    data object TransitionEnd : MiniEvent
}

data class MiniMachine(
    val phase: MiniPhase = MiniPhase.Idle,
    val pressed: Boolean = false,
    val pressCorner: MiniCorner? = null,
    val activeCorner: MiniCorner? = null,
    /** 拖动/拉伸结束后回到的状态（从控制态起手则回控制态）。 */
    val resumePhase: MiniPhase = MiniPhase.Idle
) {
    companion object {
        val Initial = MiniMachine()
    }
}

fun reduceMini(machine: MiniMachine, event: MiniEvent): MiniMachine = when (event) {
    is MiniEvent.Down -> when (machine.phase) {
        MiniPhase.Idle, MiniPhase.ControlsVisible ->
            machine.copy(pressed = true, pressCorner = event.corner)
        else -> machine
    }

    is MiniEvent.Move -> {
        if (!event.beyondSlop || !machine.pressed) {
            machine
        } else when (machine.phase) {
            MiniPhase.Idle, MiniPhase.ControlsVisible -> machine.copy(
                phase = if (machine.pressCorner != null) MiniPhase.Resizing else MiniPhase.Dragging,
                activeCorner = machine.pressCorner,
                resumePhase = machine.phase
            )
            else -> machine
        }
    }

    MiniEvent.Up -> when {
        machine.phase == MiniPhase.Dragging || machine.phase == MiniPhase.Resizing ->
            machine.copy(
                phase = machine.resumePhase,
                pressed = false,
                pressCorner = null,
                activeCorner = null
            )
        machine.pressed -> machine.copy(pressed = false, pressCorner = null)
        else -> machine
    }

    MiniEvent.Tap -> when (machine.phase) {
        MiniPhase.Idle -> machine.copy(phase = MiniPhase.ControlsVisible)
        MiniPhase.ControlsVisible -> machine.copy(phase = MiniPhase.Idle)
        else -> machine
    }

    MiniEvent.DoubleTap -> when (machine.phase) {
        MiniPhase.Idle, MiniPhase.ControlsVisible -> MiniMachine(phase = MiniPhase.Transitioning)
        else -> machine
    }

    MiniEvent.ControlsTimeout -> when (machine.phase) {
        MiniPhase.ControlsVisible -> MiniMachine()
        else -> machine
    }

    MiniEvent.Rotate -> when (machine.phase) {
        // 旋转打断进行中的拖动/拉伸，避免旧坐标继续跟手。
        MiniPhase.Dragging, MiniPhase.Resizing -> MiniMachine(phase = MiniPhase.Idle)
        else -> machine
    }

    MiniEvent.TransitionEnd -> when (machine.phase) {
        MiniPhase.Transitioning -> MiniMachine()
        else -> machine
    }
}