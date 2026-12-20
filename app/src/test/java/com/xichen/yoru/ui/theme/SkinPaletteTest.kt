package com.xichen.yoru.ui.theme

import androidx.compose.ui.graphics.Color
import com.xichen.yoru.model.SkinId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class SkinPaletteTest {

    private fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double =
            if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    @Test
    fun midnightCinemaDefaultDarkShellAndLightAlternativesPolarity() {
        val midnight = SkinId.CYBERPUNK.palette()
        assertTrue(midnight.dark)
        assertEquals(MidnightCanvas, midnight.black)
        assertEquals(GraphiteSurface, midnight.surface)
        assertEquals(CinemaBlue, midnight.accent)
        assertEquals(OnCinemaBlue, midnight.onAccent)

        assertFalse(SkinId.NOIR.palette().dark)
        assertFalse(SkinId.AZURITE.palette().dark)
        assertFalse(SkinId.XUAN.palette().dark)
        assertEquals(Color(0xFFF5F5F7), SkinId.NOIR.palette().black)
    }

    @Test
    fun allSkinsForStageForceDarkroomCanvasWithAaContrast() {
        for (skin in SkinId.entries) {
            val stage = skin.palette().forStage()
            assertTrue("${skin.name} stage must be dark", stage.dark)
            assertEquals("${skin.name} stage canvas must be #09090B", Color(0xFF09090B), stage.black)
            assertTrue(
                "${skin.name} stage ink contrast must be >= 4.5",
                contrastRatio(stage.ink, stage.black) >= 4.5
            )
            assertTrue(
                "${skin.name} stage accent contrast must be >= 4.5",
                contrastRatio(stage.accent, stage.black) >= 4.5
            )
            assertTrue(
                "${skin.name} stage onAccent on accent must be >= 4.5",
                contrastRatio(stage.onAccent, stage.accent) >= 4.5
            )
        }
    }

    @Test
    fun allShellPalettesMeetWcagAaContrast() {
        for (skin in SkinId.entries) {
            val pal = skin.palette()
            assertTrue(
                "${skin.name} ink on canvas must be >= 4.5",
                contrastRatio(pal.ink, pal.black) >= 4.5
            )
            assertTrue(
                "${skin.name} ink on surface must be >= 4.5",
                contrastRatio(pal.ink, pal.surface) >= 4.5
            )
            assertTrue(
                "${skin.name} muted on surface must be >= 4.5",
                contrastRatio(pal.muted, pal.surface) >= 4.5
            )
            assertTrue(
                "${skin.name} accent on surface must be >= 4.5",
                contrastRatio(pal.accent, pal.surface) >= 4.5
            )
            assertTrue(
                "${skin.name} onAccent on accent must be >= 4.5",
                contrastRatio(pal.onAccent, pal.accent) >= 4.5
            )
        }
    }
}
