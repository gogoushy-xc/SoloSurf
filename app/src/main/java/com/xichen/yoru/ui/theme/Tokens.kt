package com.xichen.yoru.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 颜色入口。
 *
 * 名字仍叫 Noir，字段名也全部保留，每个值都从 [LocalSkin] 动态取值，
 * 切换配色时全应用底色、卡片、描边与强调色同步响应。
 */
object Noir {

    private val p: SkinPalette
        @Composable @ReadOnlyComposable get() = LocalSkin.current

    val Black: Color @Composable @ReadOnlyComposable get() = p.black
    val Deeper: Color @Composable @ReadOnlyComposable get() = p.deeper
    val Surface: Color @Composable @ReadOnlyComposable get() = p.surface
    val SurfaceRaised: Color @Composable @ReadOnlyComposable get() = p.surfaceRaised

    val Bone: Color @Composable @ReadOnlyComposable get() = p.ink
    val Bone72: Color @Composable @ReadOnlyComposable get() = p.ink.copy(alpha = 0.86f)
    val Bone56: Color @Composable @ReadOnlyComposable get() = p.muted
    /** 承载信息的最低一档文字色：暗底对比度满足 WCAG AA。 */
    val Bone40: Color @Composable @ReadOnlyComposable get() = p.muted
    /** 只给描边、分隔线与禁用图标用：正文禁用。 */
    val Bone26: Color @Composable @ReadOnlyComposable get() = p.muted.copy(alpha = 0.56f)
    val Bone14: Color @Composable @ReadOnlyComposable get() = p.ink.copy(alpha = 0.14f)
    val Bone08: Color @Composable @ReadOnlyComposable get() = p.ink.copy(alpha = 0.08f)

    val Champagne: Color @Composable @ReadOnlyComposable get() = p.accent
    val OnChampagne: Color @Composable @ReadOnlyComposable get() = p.onAccent
    val ChampagneSoft: Color @Composable @ReadOnlyComposable get() = p.accent.copy(alpha = 0.16f)
    val Amber: Color @Composable @ReadOnlyComposable get() = p.ambient
    val Danger: Color @Composable @ReadOnlyComposable get() = p.danger
    val Seal: Color @Composable @ReadOnlyComposable get() = p.seal
    val StatusOk: Color @Composable @ReadOnlyComposable get() = p.statusOk
    val StatusWarn: Color @Composable @ReadOnlyComposable get() = p.statusWarn
    /** 视频/图片舞台底色。 */
    val Stage: Color @Composable @ReadOnlyComposable get() = p.stage

    val Hairline: Color
        @Composable @ReadOnlyComposable get() = p.hairline ?: p.ink.copy(alpha = p.hairlineAlpha)
    val HairlineStrong: Color
        @Composable @ReadOnlyComposable get() = p.hairline ?: p.ink.copy(alpha = p.hairlineStrongAlpha)

    val GrainAlpha: Float @Composable @ReadOnlyComposable get() = p.grainAlpha
    val IsDark: Boolean @Composable @ReadOnlyComposable get() = p.dark
    val Skin: SkinPalette @Composable @ReadOnlyComposable get() = p
}

/**
 * 字阶与字重是皮肤无关的，只有颜色跟着皮肤走。
 * T1–T7 是全局统一的 7 级无衬线字阶，新页面与重构页面一律用它。
 */
object YoruType {
    private val sans = FontFamily.SansSerif

    val Display: TextStyle @Composable @ReadOnlyComposable get() = T7
    val DisplayWide: TextStyle @Composable @ReadOnlyComposable get() = T7
    val ScreenTitle: TextStyle @Composable @ReadOnlyComposable get() = T7
    val SectionTitle: TextStyle @Composable @ReadOnlyComposable get() = T6
    val RowTitle: TextStyle @Composable @ReadOnlyComposable get() = T4
    val CardTitle: TextStyle @Composable @ReadOnlyComposable get() = T5
    val Body: TextStyle @Composable @ReadOnlyComposable get() = T3
    val BodySmall: TextStyle
        @Composable @ReadOnlyComposable get() = T1.copy(color = Noir.Bone56)
    val Meta: TextStyle
        @Composable @ReadOnlyComposable get() = T1.copy(color = Noir.Bone56)
    val MetaDim: TextStyle
        @Composable @ReadOnlyComposable get() = T1.copy(color = Noir.Bone56)
    val Time: TextStyle
        @Composable @ReadOnlyComposable get() = T1.copy(
            fontFamily = FontFamily.Monospace,
            fontFeatureSettings = "tnum",
            color = Noir.Bone56
        )
    val Button: TextStyle
        @Composable @ReadOnlyComposable get() = T3.copy(fontWeight = FontWeight.Medium)

    /** 全局 7 级字阶：11 / 12 / 13 / 14 / 16 / 20 / 24sp，字距 0，仅 400 / 500 两种字重。 */
    val T1: TextStyle @Composable @ReadOnlyComposable get() = plain(11.sp, 16.sp)
    val T2: TextStyle @Composable @ReadOnlyComposable get() = plain(12.sp, 18.sp)
    val T3: TextStyle @Composable @ReadOnlyComposable get() = plain(13.sp, 20.sp)
    val T4: TextStyle @Composable @ReadOnlyComposable get() = plain(14.sp, 21.sp)
    val T5: TextStyle @Composable @ReadOnlyComposable get() = plain(16.sp, 24.sp)
    val T6: TextStyle @Composable @ReadOnlyComposable get() = plain(20.sp, 28.sp)
    val T7: TextStyle @Composable @ReadOnlyComposable get() = plain(24.sp, 32.sp)
    val T5Medium: TextStyle
        @Composable @ReadOnlyComposable get() = plain(16.sp, 24.sp, FontWeight.Medium)

    @Composable
    @ReadOnlyComposable
    private fun plain(
        size: androidx.compose.ui.unit.TextUnit,
        line: androidx.compose.ui.unit.TextUnit,
        weight: FontWeight = FontWeight.Normal
    ): TextStyle = TextStyle(
        fontFamily = sans, fontWeight = weight, fontSize = size, lineHeight = line,
        letterSpacing = 0.sp, color = Noir.Bone
    )
}

/** 全局节奏：手机 16dp / 平板 24dp；7 级间距、圆角 8/12/16、胶囊、0.5dp 发丝线。 */
object Rhythm {
    val Gutter = 16.dp
    val GutterWide = 24.dp
    val ContentMax = 1000.dp
    val HomeMax = 1120.dp

    val S1 = 4.dp
    val S2 = 8.dp
    val S3 = 12.dp
    val S4 = 16.dp
    val S5 = 24.dp
    val S6 = 32.dp
    val S7 = 48.dp

    val CornerSmall = 8.dp
    val CornerMedium = 14.dp
    val CornerLarge = 16.dp
    val CornerPill = 100.dp
    val Hairline = 1.dp

    const val FastMs = 150
    const val NormalMs = 250
    const val SlowMs = 400
}

/** 按屏宽取统一的页面边距：手机 16dp、平板 24dp。 */
object UiMetrics {
    @Composable
    fun gutter(): Dp = if (LocalConfiguration.current.screenWidthDp >= 600) {
        Rhythm.GutterWide
    } else {
        Rhythm.Gutter
    }
}
