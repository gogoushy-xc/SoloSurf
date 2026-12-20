package com.xichen.yoru.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证跨设备通用 HDR 角标安全边距算法：
 * 覆盖小米 17 Pro Max（大 R 角 + 中置挖孔）、OPPO Find X8（微曲屏 + 中置挖孔）、Redmi K Pad（16:10 无挖孔小 R 角）。
 */
class PlaybackHdrBadgePaddingTest {

    @Test
    fun xiaomi17ProMax_portraitAndLandscapeClearRoundedCornersWithoutDoubleStacking() {
        // 竖屏：状态栏约 38dp，顶部居中挖孔，右侧无挖孔，大 R 角约 42dp
        val portrait = computeHdrBadgeCornerPadding(
            topInsetDp = 38,
            endInsetDp = 0,
            cornerRadiusDp = 42,
            isTablet = false,
            isLandscape = false
        )
        assertEquals(44, portrait.topDp) // 38 + 6，绝不叠加成 62dp 压到黑边接缝
        assertTrue(portrait.endDp in 16..22)

        // 横屏沉浸（挖孔在右侧，状态栏隐藏 topInset=0，右侧挖孔深度约 38dp）
        val landscapeCutoutRight = computeHdrBadgeCornerPadding(
            topInsetDp = 0,
            endInsetDp = 38,
            cornerRadiusDp = 42,
            isTablet = false,
            isLandscape = true
        )
        assertTrue(landscapeCutoutRight.topDp in 18..22)
        assertEquals(46, landscapeCutoutRight.endDp) // 38 + 8，完整避开右侧挖孔

        // 横屏沉浸（挖孔在左侧，右侧仅需避让大 R 角）
        val landscapeCutoutLeft = computeHdrBadgeCornerPadding(
            topInsetDp = 0,
            endInsetDp = 0,
            cornerRadiusDp = 42,
            isTablet = false,
            isLandscape = true
        )
        assertTrue(landscapeCutoutLeft.topDp in 18..22)
        assertTrue(landscapeCutoutLeft.endDp in 24..28)
    }

    @Test
    fun oppoFindX8_portraitAndLandscapeStayTightAndSafe() {
        val portrait = computeHdrBadgeCornerPadding(
            topInsetDp = 36,
            endInsetDp = 0,
            cornerRadiusDp = 34,
            isTablet = false,
            isLandscape = false
        )
        assertEquals(42, portrait.topDp)
        assertTrue(portrait.endDp in 16..20)

        val landscape = computeHdrBadgeCornerPadding(
            topInsetDp = 0,
            endInsetDp = 0,
            cornerRadiusDp = 34,
            isTablet = false,
            isLandscape = true
        )
        assertTrue(landscape.topDp in 14..18)
        assertTrue(landscape.endDp in 20..24)
    }

    @Test
    fun redmiKPad_tabletDoesNotOverIndent() {
        // 16:10 8.8 寸平板，无屏幕内挖孔，小 R 角约 18dp
        val landscape = computeHdrBadgeCornerPadding(
            topInsetDp = 0,
            endInsetDp = 0,
            cornerRadiusDp = 18,
            isTablet = true,
            isLandscape = true
        )
        assertTrue(landscape.topDp in 12..16)
        assertTrue(landscape.endDp in 14..16)
    }
}
