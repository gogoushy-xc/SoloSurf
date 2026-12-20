package com.xichen.yoru.ui.player

import com.xichen.yoru.player.MiniRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 小窗几何与手势状态机纯函数单测（docs/07 §1.3）。
 * 全部归一化坐标，不依赖 Android，锁死自由拉伸/吸附/旋转移植的边界行为。
 */
class MiniWindowMathTest {

    private val bounds = MiniBounds(width = 1080f, height = 1920f, minY = 0.05f, maxY = 0.95f)
    private val videoAspect = 16f / 9f

    @Test
    fun `默认位在右上角且宽为四成`() {
        val r = MiniWindowMath.defaultRect(bounds, videoAspect, marginX = 0.03f, marginY = 0.02f)
        assertEquals(0.4f, r.widthFraction, 1e-4f)
        // x = 1 - marginX - w
        assertEquals(1f - 0.03f - 0.4f, r.x, 1e-4f)
        assertTrue(r.y >= bounds.minY)
    }

    @Test
    fun `窗高按视频原比例换算`() {
        // h = w * 视口宽高比 / 视频宽高比
        val h = MiniWindowMath.heightFraction(0.4f, 1080f / 1920f, videoAspect)
        assertEquals(0.4f * (1080f / 1920f) / videoAspect, h, 1e-4f)
    }

    @Test
    fun `钳制把过宽窗收回到上限`() {
        val r = MiniRect(0f, 0.5f, 0.95f)
        val c = MiniWindowMath.clampRect(r, bounds, minWidth = 0.15f, maxWidth = 0.7f, videoAspect)
        assertEquals(0.7f, c.widthFraction, 1e-4f)
        assertTrue(c.x >= 0f)
        assertTrue(c.x + c.widthFraction <= 1f + 1e-4f)
    }

    @Test
    fun `钳制把过窄窗抬到下限`() {
        val r = MiniRect(0.5f, 0.5f, 0.05f)
        val c = MiniWindowMath.clampRect(r, bounds, 0.15f, 0.7f, videoAspect)
        assertEquals(0.15f, c.widthFraction, 1e-4f)
    }

    @Test
    fun `视口过窄导致下限大于上限时以上限为准`() {
        val r = MiniRect(0f, 0.5f, 0.5f)
        val c = MiniWindowMath.clampRect(r, bounds, minWidth = 0.8f, maxWidth = 0.7f, videoAspect)
        assertEquals(0.7f, c.widthFraction, 1e-4f)
    }

    @Test
    fun `钳制把垂直位置约束在安全区内`() {
        val r = MiniRect(0.5f, 0.99f, 0.4f)
        val c = MiniWindowMath.clampRect(r, bounds, 0.15f, 0.7f, videoAspect)
        assertTrue(c.y >= bounds.minY)
        assertTrue(c.y <= bounds.maxY)
    }

    @Test
    fun `旋转移植保持宽度占比不变`() {
        val r = MiniRect(0.5f, 0.1f, 0.4f)
        val m = MiniWindowMath.migrateRect(r, bounds, videoAspect, aspectOld = 1080f / 1920f, aspectNew = 1920f / 1080f)
        assertEquals(0.4f, m.widthFraction, 1e-4f)
        assertTrue(m.x >= 0f && m.x + m.widthFraction <= 1f + 1e-4f)
    }

    @Test
    fun `松手吸附贴左缘到边距`() {
        val r = MiniRect(0.02f, 0.3f, 0.4f)
        val s = MiniWindowMath.snapEdge(r, bounds, edgeThreshold = 0.1f, margin = 0.03f)
        assertEquals(0.03f, s.x, 1e-4f)
    }

    @Test
    fun `松手吸附贴右缘到边距`() {
        val r = MiniRect(0.58f, 0.3f, 0.4f) // x+w = 0.98 >= 1 - 0.1
        val s = MiniWindowMath.snapEdge(r, bounds, edgeThreshold = 0.1f, margin = 0.03f)
        assertEquals(1f - 0.03f - 0.4f, s.x, 1e-4f)
    }

    @Test
    fun `远离边缘时吸附不动`() {
        val r = MiniRect(0.3f, 0.3f, 0.4f)
        val s = MiniWindowMath.snapEdge(r, bounds, edgeThreshold = 0.05f, margin = 0.03f)
        assertEquals(0.3f, s.x, 1e-4f)
    }

    @Test
    fun `右下角拉伸放大且对角锚点不动`() {
        val r = MiniRect(0.2f, 0.2f, 0.4f)
        val h = MiniWindowMath.heightFraction(0.4f, bounds.aspect, videoAspect)
        val bigger = MiniWindowMath.resizeFromCorner(r, MiniCorner.BOTTOM_RIGHT, dx = 0.1f, dy = 0f, videoAspect, bounds, 0.15f, 0.7f)
        assertTrue(bigger.widthFraction > 0.4f)
        // 右下角拖動，左上角（对角锚点）保持不动
        assertEquals(0.2f, bigger.x, 1e-3f)
        assertEquals(0.2f, bigger.y, 1e-3f)
    }

    @Test
    fun `左上角拉伸缩小且右下角锚点不动`() {
        val r = MiniRect(0.3f, 0.3f, 0.4f)
        val h = MiniWindowMath.heightFraction(0.4f, bounds.aspect, videoAspect)
        val anchorRight = r.x + r.widthFraction
        val anchorBottom = r.y + h
        val smaller = MiniWindowMath.resizeFromCorner(r, MiniCorner.TOP_LEFT, dx = 0.1f, dy = 0f, videoAspect, bounds, 0.15f, 0.7f)
        assertTrue(smaller.widthFraction < 0.4f)
        assertEquals(anchorRight, smaller.x + smaller.widthFraction, 1e-3f)
        assertEquals(anchorBottom, smaller.y + MiniWindowMath.heightFraction(smaller.widthFraction, bounds.aspect, videoAspect), 1e-3f)
    }

    @Test
    fun `拉伸不越过宽度上限`() {
        val r = MiniRect(0.1f, 0.2f, 0.4f)
        val bigger = MiniWindowMath.resizeFromCorner(r, MiniCorner.BOTTOM_RIGHT, dx = 0.9f, dy = 0f, videoAspect, bounds, 0.15f, 0.7f)
        assertTrue(bigger.widthFraction <= 0.7f + 1e-4f)
    }

    // ---- 手势状态机 ----

    @Test
    fun `单击在空闲态浮现控制态`() {
        val m = reduceMini(MiniMachine.Initial, MiniEvent.Tap)
        assertEquals(MiniPhase.ControlsVisible, m.phase)
    }

    @Test
    fun `控制态再单击收回到空闲`() {
        val m = reduceMini(MiniMachine(phase = MiniPhase.ControlsVisible), MiniEvent.Tap)
        assertEquals(MiniPhase.Idle, m.phase)
    }

    @Test
    fun `双击进入过渡态`() {
        val m = reduceMini(MiniMachine.Initial, MiniEvent.DoubleTap)
        assertEquals(MiniPhase.Transitioning, m.phase)
    }

    @Test
    fun `超过阈值的移动从窗体起手进入拖动`() {
        val down = reduceMini(MiniMachine.Initial, MiniEvent.Down(corner = null))
        val m = reduceMini(down, MiniEvent.Move(beyondSlop = true))
        assertEquals(MiniPhase.Dragging, m.phase)
    }

    @Test
    fun `按在角手柄上移动进入拉伸`() {
        val down = reduceMini(MiniMachine.Initial, MiniEvent.Down(corner = MiniCorner.TOP_LEFT))
        val m = reduceMini(down, MiniEvent.Move(beyondSlop = true))
        assertEquals(MiniPhase.Resizing, m.phase)
        assertEquals(MiniCorner.TOP_LEFT, m.activeCorner)
    }

    @Test
    fun `未超阈值的移动不进入拖动`() {
        val down = reduceMini(MiniMachine.Initial, MiniEvent.Down())
        val m = reduceMini(down, MiniEvent.Move(beyondSlop = false))
        assertEquals(MiniPhase.Idle, m.phase)
    }

    @Test
    fun `无按压的移动被忽略`() {
        val m = reduceMini(MiniMachine.Initial, MiniEvent.Move(beyondSlop = true))
        assertEquals(MiniPhase.Idle, m.phase)
    }

    @Test
    fun `控制超时收回到空闲`() {
        val m = reduceMini(MiniMachine(phase = MiniPhase.ControlsVisible), MiniEvent.ControlsTimeout)
        assertEquals(MiniPhase.Idle, m.phase)
    }

    @Test
    fun `旋转打断进行中的拖动`() {
        val dragging = MiniMachine(phase = MiniPhase.Dragging, pressed = true)
        val m = reduceMini(dragging, MiniEvent.Rotate)
        assertEquals(MiniPhase.Idle, m.phase)
    }

    @Test
    fun `过渡结束回到空闲`() {
        val m = reduceMini(MiniMachine(phase = MiniPhase.Transitioning), MiniEvent.TransitionEnd)
        assertEquals(MiniPhase.Idle, m.phase)
    }

    @Test
    fun `关闭按钮在窗体右上角内侧`() {
        val off = MiniWindowMath.chromeOffset(
            MiniChromeSlot.CLOSE,
            rectLeft = 200f, rectTop = 400f, rectRight = 500f, rectBottom = 568f,
            viewportW = 1080f, viewportH = 1920f, buttonPx = 32f, padPx = 4f
        )
        assertEquals(464f, off.x, 1e-4f)
        assertEquals(404f, off.y, 1e-4f)
    }

    @Test
    fun `上一下一个贴在窗体左右外侧`() {
        val prev = MiniWindowMath.chromeOffset(
            MiniChromeSlot.PREV,
            rectLeft = 200f, rectTop = 400f, rectRight = 500f, rectBottom = 568f,
            viewportW = 1080f, viewportH = 1920f, buttonPx = 32f, padPx = 4f
        )
        val next = MiniWindowMath.chromeOffset(
            MiniChromeSlot.NEXT,
            rectLeft = 200f, rectTop = 400f, rectRight = 500f, rectBottom = 568f,
            viewportW = 1080f, viewportH = 1920f, buttonPx = 32f, padPx = 4f
        )
        assertEquals(164f, prev.x, 1e-4f)
        assertEquals(504f, next.x, 1e-4f)
        assertEquals(468f, prev.y, 1e-4f)
        assertEquals(468f, next.y, 1e-4f)
    }

    @Test
    fun `贴左缘时上一个收回视口内`() {
        val prev = MiniWindowMath.chromeOffset(
            MiniChromeSlot.PREV,
            rectLeft = 0f, rectTop = 400f, rectRight = 300f, rectBottom = 568f,
            viewportW = 1080f, viewportH = 1920f, buttonPx = 32f, padPx = 4f
        )
        assertEquals(0f, prev.x, 1e-4f)
    }

    @Test
    fun `贴右缘时下一个收回视口内`() {
        val next = MiniWindowMath.chromeOffset(
            MiniChromeSlot.NEXT,
            rectLeft = 780f, rectTop = 400f, rectRight = 1080f, rectBottom = 568f,
            viewportW = 1080f, viewportH = 1920f, buttonPx = 32f, padPx = 4f
        )
        assertEquals(1048f, next.x, 1e-4f)
    }

    @Test
    fun `暂停和恢复全屏贴在窗体下方居中`() {
        val pause = MiniWindowMath.chromeOffset(
            MiniChromeSlot.PAUSE,
            rectLeft = 200f, rectTop = 400f, rectRight = 500f, rectBottom = 568f,
            viewportW = 1080f, viewportH = 1920f, buttonPx = 32f, padPx = 4f
        )
        val full = MiniWindowMath.chromeOffset(
            MiniChromeSlot.FULLSCREEN,
            rectLeft = 200f, rectTop = 400f, rectRight = 500f, rectBottom = 568f,
            viewportW = 1080f, viewportH = 1920f, buttonPx = 32f, padPx = 4f
        )
        // gap = pad * 3 = 12；pairLeft = (200 + 500 - 64 - 12) / 2 = 312
        assertEquals(312f, pause.x, 1e-4f)
        assertEquals(356f, full.x, 1e-4f)
        assertEquals(572f, pause.y, 1e-4f)
        assertEquals(572f, full.y, 1e-4f)
    }

    @Test
    fun `贴底缘时暂停键收回视口内`() {
        val pause = MiniWindowMath.chromeOffset(
            MiniChromeSlot.PAUSE,
            rectLeft = 200f, rectTop = 1800f, rectRight = 500f, rectBottom = 1920f,
            viewportW = 1080f, viewportH = 1920f, buttonPx = 32f, padPx = 4f
        )
        assertEquals(1888f, pause.y, 1e-4f)
    }
}
