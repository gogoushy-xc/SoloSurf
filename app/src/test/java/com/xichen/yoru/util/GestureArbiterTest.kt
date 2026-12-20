package com.xichen.yoru.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureArbiterTest {

    @Test
    fun `小窗命中区优先于双击与控件`() {
        val hit = setOf(GestureLayer.DOUBLE_TAP, GestureLayer.MINI_WINDOW, GestureLayer.SINGLE_TAP)
        assertEquals(GestureLayer.MINI_WINDOW, GestureArbiter.resolve(hit))
    }

    @Test
    fun `显式控件优先于双击放大`() {
        assertEquals(
            GestureLayer.EXPLICIT_CONTROL,
            GestureArbiter.resolve(setOf(GestureLayer.DOUBLE_TAP, GestureLayer.EXPLICIT_CONTROL))
        )
    }

    @Test
    fun `双击优先于长按横滑单击竖滑`() {
        val layers = setOf(
            GestureLayer.VERTICAL_SWIPE,
            GestureLayer.SINGLE_TAP,
            GestureLayer.HORIZONTAL_SWIPE,
            GestureLayer.DOUBLE_TAP,
            GestureLayer.LONG_PRESS_EDGE
        )
        assertEquals(GestureLayer.DOUBLE_TAP, GestureArbiter.resolve(layers))
    }

    @Test
    fun `空候选不产生动作`() {
        assertNull(GestureArbiter.resolve(emptySet()))
    }

    @Test
    fun `小窗或控件命中时不放大`() {
        assertTrue(GestureArbiter.canZoom(miniHit = false, controlHit = false))
        assertFalse(GestureArbiter.canZoom(miniHit = true, controlHit = false))
        assertFalse(GestureArbiter.canZoom(miniHit = false, controlHit = true))
    }

    @Test
    fun `暂停只允许在控件层`() {
        assertTrue(GestureArbiter.pauseAllowedOn(GestureLayer.EXPLICIT_CONTROL))
        GestureLayer.entries.filter { it != GestureLayer.EXPLICIT_CONTROL }.forEach {
            assertFalse(GestureArbiter.pauseAllowedOn(it))
        }
    }

    @Test
    fun `顺序表按优先级升序且覆盖全部层`() {
        assertEquals(GestureLayer.entries.size, GestureArbiter.order.size)
        assertEquals(GestureArbiter.order.map { it.priority }, GestureArbiter.order.map { it.priority }.sorted())
    }

    @Test
    fun `侧边长按只认左右三分之一`() {
        assertFalse(GestureArbiter.isLongPressEdge(0f, 0f))
        assertFalse(GestureArbiter.isLongPressEdge(10f, -1f))
        assertTrue(GestureArbiter.isLongPressEdge(0f, 900f))
        assertTrue(GestureArbiter.isLongPressEdge(300f, 900f))
        assertFalse(GestureArbiter.isLongPressEdge(301f, 900f))
        assertFalse(GestureArbiter.isLongPressEdge(450f, 900f))
        assertFalse(GestureArbiter.isLongPressEdge(599f, 900f))
        assertTrue(GestureArbiter.isLongPressEdge(600f, 900f))
        assertTrue(GestureArbiter.isLongPressEdge(900f, 900f))
    }
}
