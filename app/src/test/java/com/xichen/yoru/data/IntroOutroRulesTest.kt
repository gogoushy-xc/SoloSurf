package com.xichen.yoru.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 片头片尾跳过的判定规则。
 *
 * 这几条是最容易在真机上"看起来对、其实每次都在跳"的地方，
 * 所以什么时候跳、跳到哪、跳几次全部锁在用例里。
 */
class IntroOutroRulesTest {

    private val mark = IntroOutroMark(introMs = 90_000L, outroMs = 1_740_000L)

    private fun skip(
        positionMs: Long,
        durationMs: Long = 1_800_000L,
        mark: IntroOutroMark = this.mark,
        enabled: Boolean = true,
        seeking: Boolean = false,
        skippedIntro: Boolean = false,
        skippedOutro: Boolean = false
    ) = IntroOutroRules.nextSkip(
        positionMs = positionMs,
        durationMs = durationMs,
        mark = mark,
        enabled = enabled,
        seeking = seeking,
        skippedIntro = skippedIntro,
        skippedOutro = skippedOutro
    )

    @Test
    fun `没标记不跳过`() {
        assertNull(skip(0L, mark = IntroOutroMark()))
        assertNull(skip(100_000L, mark = IntroOutroMark(introMs = 0L, outroMs = 0L)))
    }

    @Test
    fun `关闭开关或拖动中不抢落点`() {
        assertNull(skip(10_000L, enabled = false))
        assertNull(skip(10_000L, seeking = true))
    }

    @Test
    fun `时长未知时不跳`() {
        assertNull(skip(10_000L, durationMs = 0L))
        assertNull(skip(10_000L, durationMs = -1L))
    }

    @Test
    fun `片头内跳到片头结束`() {
        val d = skip(12_000L)!!
        assertEquals(90_000L, d.targetMs)
        assertEquals(SkipKind.INTRO, d.kind)
    }

    @Test
    fun `片头只跳一次`() {
        assertNull(skip(30_000L, skippedIntro = true))
    }

    @Test
    fun `片尾跳到结尾前留一秒`() {
        val d = skip(1_745_000L)!!
        assertEquals(1_799_000L, d.targetMs)
        assertEquals(SkipKind.OUTRO, d.kind)
    }

    @Test
    fun `片尾余量落到标记之后不能比标记更早`() {
        // 片尾标在 59.5s，片长 60s：减一秒余量会退到标记之前，此时应停在标记处。
        val d = skip(59_600L, durationMs = 60_000L, mark = IntroOutroMark(outroMs = 59_500L))!!
        assertEquals(59_500L, d.targetMs)
        assertEquals(SkipKind.OUTRO, d.kind)
    }

    @Test
    fun `片尾越界不跳`() {
        assertNull(skip(1_000_000L, durationMs = 60_000L, mark = IntroOutroMark(outroMs = 70_000L)))
    }

    @Test
    fun `片尾优先于片头`() {
        // 位置同时满足"过了片尾"和"片头还没标完"的畸形标记，先收尾。
        val d = skip(1_750_000L, mark = IntroOutroMark(introMs = 1_790_000L, outroMs = 1_740_000L))!!
        assertEquals(SkipKind.OUTRO, d.kind)
    }

    @Test
    fun `片尾也只跳一次`() {
        assertNull(skip(1_750_000L, skippedOutro = true))
    }
}
