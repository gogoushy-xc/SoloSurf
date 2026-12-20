package com.xichen.yoru.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.xichen.yoru.model.SkinId

/**
 * 皮肤：一套皮肤就是一份 SkinPalette。
 *
 * 界面代码统一读 `Noir.*`，而 `Noir.*` 从 [LocalSkin] 取值。
 * 基于 VoltAgent/awesome-design-md (apple/DESIGN.md) 的浅色默认 + 暗房媒体舞台双层架构：
 * - NOIR（默认 · 瓷白钴蓝）：#F5F5F7 瓷白底、#FFFFFF 纯白卡、#1D1D1F 深墨字、#0066CC 单一钴蓝
 * - AZURITE（浅灰松青）：#F4F6F5 浅灰底、#FFFFFF 卡片、#1B2421 深墨绿字、#0F766E 松青强调
 * - XUAN（钛灰朱砂）：#F3F3F4 冷灰底、#FFFFFF 卡片、#1C1C1E 炭黑字、#C93B3B 器材朱红
 * - CYBERPUNK（夜间 · 暗房石墨）：#0E0E10 暗房底、#17171A 面板、#F5F5F7 冰白字、#2997FF 冰蓝
 *
 * 所有浅色外壳进入 Player / Feed / Manga 时通过 [forStage] 强制反相至 #09090B 恒暗暗房舞台。
 */
data class SkinPalette(
    val id: SkinId,
    /** 状态栏图标极性：true = 浅色图标（暗底）；false = 深色图标（浅底）。 */
    val dark: Boolean,
    val black: Color,
    val deeper: Color,
    val surface: Color,
    val surfaceRaised: Color,
    /** 主文字色。 */
    val ink: Color,
    /** 次要说明文字（对主底与卡片底均满足 WCAG AA >= 4.5:1）。 */
    val muted: Color,
    /** 强调色：播放头、进度、选中、主按钮。 */
    val accent: Color,
    /** 只做环境光或次级图标，不参与高权重前景。 */
    val ambient: Color,
    val danger: Color,
    /** 印章色：删除确认等。 */
    val seal: Color,
    /** 视频/图片舞台底色，恒暗。 */
    val stage: Color,
    val accentStage: Color,
    val sealStage: Color,
    val grainAlpha: Float,
    val hairlineAlpha: Float,
    val hairlineStrongAlpha: Float
)

/** 1. 默认 · 瓷白钴蓝（Apple DESIGN.md 实测色值）。 */
private val PorcelainPalette = SkinPalette(
    id = SkinId.NOIR, dark = false,
    black = Color(0xFFF5F5F7), deeper = Color(0xFFEBEBF0),
    surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFFAFAFC),
    ink = Color(0xFF1D1D1F), muted = Color(0xFF636368),
    accent = Color(0xFF0066CC),
    ambient = Color(0xFF636368), danger = Color(0xFFC5221F), seal = Color(0xFFC5221F),
    stage = Color(0xFF09090B),
    accentStage = Color(0xFF2997FF), sealStage = Color(0xFFFF6961),
    grainAlpha = 0f, hairlineAlpha = 0.12f, hairlineStrongAlpha = 0.20f
)

/** 2. 柔和 · 浅灰松青（长时间翻漫低疲劳浅色）。 */
private val PinePalette = SkinPalette(
    id = SkinId.AZURITE, dark = false,
    black = Color(0xFFF4F6F5), deeper = Color(0xFFE9EEEC),
    surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFFAFDFC),
    ink = Color(0xFF1B2421), muted = Color(0xFF56635E),
    accent = Color(0xFF0F766E),
    ambient = Color(0xFF56635E), danger = Color(0xFFC0322B), seal = Color(0xFFC0322B),
    stage = Color(0xFF09090B),
    accentStage = Color(0xFF2DD4BF), sealStage = Color(0xFFFF6961),
    grainAlpha = 0f, hairlineAlpha = 0.12f, hairlineStrongAlpha = 0.20f
)

/** 3. 建筑 · 钛灰朱砂（冷灰外壳配克制器材红）。 */
private val TitaniumPalette = SkinPalette(
    id = SkinId.XUAN, dark = false,
    black = Color(0xFFF3F3F4), deeper = Color(0xFFE8E8EB),
    surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFFAFAFB),
    ink = Color(0xFF1C1C1E), muted = Color(0xFF5C5C60),
    accent = Color(0xFFB8322E),
    ambient = Color(0xFF5C5C60), danger = Color(0xFFB8322E), seal = Color(0xFFB8322E),
    stage = Color(0xFF09090B),
    accentStage = Color(0xFFFF6961), sealStage = Color(0xFFFF6961),
    grainAlpha = 0f, hairlineAlpha = 0.12f, hairlineStrongAlpha = 0.20f
)

/** 4. 夜间 · 暗房石墨（关灯看片与夜间浏览专用深色外壳）。 */
private val DarkroomPalette = SkinPalette(
    id = SkinId.CYBERPUNK, dark = true,
    black = Color(0xFF0E0E10), deeper = Color(0xFF0A0A0C),
    surface = Color(0xFF17171A), surfaceRaised = Color(0xFF202024),
    ink = Color(0xFFF5F5F7), muted = Color(0xFF9A9AA2),
    accent = Color(0xFF2997FF),
    ambient = Color(0xFF9A9AA2), danger = Color(0xFFFF6961), seal = Color(0xFFFF6961),
    stage = Color(0xFF09090B),
    accentStage = Color(0xFF2997FF), sealStage = Color(0xFFFF6961),
    grainAlpha = 0f, hairlineAlpha = 0.12f, hairlineStrongAlpha = 0.22f
)

fun SkinId.palette(): SkinPalette = when (this) {
    SkinId.NOIR -> PorcelainPalette
    SkinId.AZURITE -> PinePalette
    SkinId.XUAN -> TitaniumPalette
    SkinId.CYBERPUNK -> DarkroomPalette
}

/**
 * 舞台版皮肤：视频播放器、连续播放、漫画阅读器永远恒暗（#09090B），
 * 浅色外壳进入消费层时强制反相文字与强调色，杜绝白底看片或黑底黑字。
 */
fun SkinPalette.forStage(): SkinPalette {
    if (dark) return copy(black = stage, deeper = Color(0xFF050507))
    return SkinPalette(
        id = id,
        dark = true,
        black = stage,
        deeper = Color(0xFF050507),
        surface = Color(0xFF161619),
        surfaceRaised = Color(0xFF202024),
        ink = Color(0xFFFFFFFF),
        muted = Color(0xFFA1A1A6),
        accent = accentStage,
        ambient = Color(0xFFA1A1A6),
        danger = sealStage,
        seal = sealStage,
        stage = stage,
        accentStage = accentStage,
        sealStage = sealStage,
        grainAlpha = 0f,
        hairlineAlpha = 0.12f,
        hairlineStrongAlpha = 0.22f
    )
}

val LocalSkin = staticCompositionLocalOf { PorcelainPalette }
