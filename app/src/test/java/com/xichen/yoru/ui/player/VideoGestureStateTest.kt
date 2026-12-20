package com.xichen.yoru.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 共享手势状态的数学契约：Feed 与全屏播放器都跑这套，
 * 双指缩放没法用 adb 复现，所以用单测锁住边界。
 */
class VideoGestureStateTest {

    private fun stateWithSize(w: Int, h: Int) = VideoGestureState().apply {
        setSize(IntSize(w, h))
    }

    @Test
    fun `双击放大再双击复原且不触发暂停`() {
        val s = stateWithSize(1000, 1000)
        assertTrue(s.toggleZoom())
        assertEquals(2f, s.scale, 0.0001f)
        assertTrue(s.isZoomed)
        assertFalse(s.toggleZoom())
        assertEquals(1f, s.scale, 0.0001f)
        assertEquals(Offset.Zero, s.offset)
    }

    @Test
    fun `双击放大受上下界约束且尺寸未知时不生效`() {
        val unknown = VideoGestureState()
        assertFalse(unknown.toggleZoom())
        assertEquals(1f, unknown.scale, 0.0001f)
        val s = stateWithSize(1000, 1000)
        assertTrue(s.toggleZoom(10f))
        assertEquals(VideoGestureState.MAX_SCALE, s.scale, 0.0001f)
        assertFalse(s.toggleZoom())
        assertEquals(1f, s.scale, 0.0001f)
    }

    @Test
    fun `捏合放大后平移被限制在画面范围内`() {
        val s = stateWithSize(1000, 1000)
        s.applyPinch(2f, Offset.Zero)
        assertEquals(2f, s.scale, 0.0001f)
        // scale=2 时最多只能偏移 500px
        s.panBy(Offset(9_000f, -9_000f))
        assertEquals(500f, s.offset.x, 0.0001f)
        assertEquals(-500f, s.offset.y, 0.0001f)
    }

    @Test
    fun `缩放上限 5x 下限 1x 且回到 1x 时偏移清零`() {
        val s = stateWithSize(1000, 800)
        s.applyPinch(10f, Offset(100f, 100f))
        assertEquals(VideoGestureState.MAX_SCALE, s.scale, 0.0001f)
        s.applyPinch(0.05f, Offset.Zero)
        assertEquals(1f, s.scale, 0.0001f)
        assertEquals(Offset.Zero, s.offset)
    }

    @Test
    fun `未放大时平移不生效`() {
        val s = stateWithSize(600, 600)
        s.panBy(Offset(120f, 40f))
        assertEquals(Offset.Zero, s.offset)
        assertFalse(s.isZoomed)
    }

    @Test
    fun `尺寸未知时不接受缩放手势`() {
        val s = VideoGestureState()
        s.applyPinch(3f, Offset(50f, 50f))
        assertEquals(1f, s.scale, 0.0001f)
    }

    @Test
    fun `横向拖动按半屏换算落点并夹在片长内`() {
        val s = stateWithSize(1000, 1000)
        s.beginSeek(10_000L)
        // 片长 20s < 180s 跨度上限：整屏=20s，半屏=10s
        s.updateSeek(500f, 10_000L, 20_000L)
        assertEquals(20_000L, s.seekTargetMs!!)
        assertEquals(10_000L, s.seekDeltaMs)
        // 继续拖也不会越过片长
        s.updateSeek(900f, 10_000L, 20_000L)
        assertEquals(20_000L, s.seekTargetMs!!)
        // 反向拖动可以回到起点之前
        s.updateSeek(-2_000f, 10_000L, 20_000L)
        assertEquals(0L, s.seekTargetMs!!)
    }

    @Test
    fun `长片以 180 秒为满屏跨度`() {
        val s = stateWithSize(1000, 1000)
        s.updateSeek(1_000f, 60_000L, 600_000L)
        assertEquals(240_000L, s.seekTargetMs!!)
    }

    @Test
    fun `片长未知时不产生落点`() {
        val s = stateWithSize(1000, 1000)
        s.updateSeek(400f, 5_000L, 0L)
        assertNull(s.seekTargetMs)
    }

    @Test
    fun `松手后清除预览落点`() {
        val s = stateWithSize(1000, 1000)
        s.beginSeek(3_000L)
        s.updateSeek(100f, 3_000L, 30_000L)
        s.endSeek()
        assertNull(s.seekTargetMs)
    }
}
