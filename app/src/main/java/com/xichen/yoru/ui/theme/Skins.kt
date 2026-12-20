package com.xichen.yoru.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.xichen.yoru.model.SkinId

/* Apple / Raycast 午夜影院暗房色板 Token */
val MidnightCanvas   = Color(0xFF0B0B0D) // 午夜纯黑画布
val MidnightDeeper   = Color(0xFF070709) // 深层影院底
val GraphiteSurface  = Color(0xFF16161A) // 磨砂石墨卡片 / 控制面板
val GraphiteRaised   = Color(0xFF202026) // 浮起 / 选中行 / 次级按钮
val GraphiteHairline = Color(0xFF2C2C34) // 1.dp 细边框
val MidnightInk      = Color(0xFFF5F5F7) // 主文字与图标
val MidnightMuted    = Color(0xFF9E9EA8) // 次要说明与元数据
val CinemaBlue       = Color(0xFF2997FF) // 影院冰蓝主强调色
val OnCinemaBlue     = Color(0xFF09090B) // 冰蓝按钮上的深色文字（WCAG AA >= 4.5:1）
val CinemaOk         = Color(0xFF34D399) // NAS 在线 / 只读就绪
val CinemaWarn       = Color(0xFFF59E0B) // 缓冲中 / 网络抖动
val CinemaDanger     = Color(0xFFFF5A5F) // 连接失败 / 删除警示

/**
 * 皮肤：一套皮肤就是一份 SkinPalette。
 *
 * 界面代码统一读 `Noir.*`，而 `Noir.*` 从 [LocalSkin] 取值。
 * 默认采用 Apple / Raycast 午夜影院暗房（CYBERPUNK），并保留 3 套浅色外壳自由切换；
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
    /** 强调色按钮上的文字/图标色（满足 WCAG AA >= 4.5:1）。 */
    val onAccent: Color,
    /** 只做环境光或次级图标，不参与高权重前景。 */
    val ambient: Color,
    val danger: Color,
    /** 印章色：删除确认等。 */
    val seal: Color,
    val statusOk: Color,
    val statusWarn: Color,
    /** 显式细边颜色（优先于 ink*alpha）。 */
    val hairline: Color? = null,
    /** 视频/图片舞台底色，恒暗。 */
    val stage: Color,
    val accentStage: Color,
    val sealStage: Color,
    val grainAlpha: Float,
    val hairlineAlpha: Float,
    val hairlineStrongAlpha: Float
)

/** 0. 默认 · 午夜影院（Apple / Raycast 暗房观影体系）。 */
private val MidnightCinemaPalette = SkinPalette(
    id = SkinId.CYBERPUNK, dark = true,
    black = MidnightCanvas, deeper = MidnightDeeper,
    surface = GraphiteSurface, surfaceRaised = GraphiteRaised,
    ink = MidnightInk, muted = MidnightMuted,
    accent = CinemaBlue, onAccent = OnCinemaBlue,
    ambient = MidnightMuted, danger = CinemaDanger, seal = CinemaDanger,
    statusOk = CinemaOk, statusWarn = CinemaWarn,
    hairline = GraphiteHairline,
    stage = Color(0xFF09090B),
    accentStage = CinemaBlue, sealStage = CinemaDanger,
    grainAlpha = 0f, hairlineAlpha = 0.14f, hairlineStrongAlpha = 0.24f
)

/** 1. 浅色 · 瓷白钴蓝（Apple DESIGN.md 实测色值）。 */
private val PorcelainPalette = SkinPalette(
    id = SkinId.NOIR, dark = false,
    black = Color(0xFFF5F5F7), deeper = Color(0xFFEBEBF0),
    surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFFAFAFC),
    ink = Color(0xFF1D1D1F), muted = Color(0xFF636368),
    accent = Color(0xFF0066CC), onAccent = Color(0xFFFFFFFF),
    ambient = Color(0xFF636368), danger = Color(0xFFC5221F), seal = Color(0xFFC5221F),
    statusOk = Color(0xFF1F7A4C), statusWarn = Color(0xFF9A5B13),
    stage = Color(0xFF09090B),
    accentStage = CinemaBlue, sealStage = CinemaDanger,
    grainAlpha = 0f, hairlineAlpha = 0.12f, hairlineStrongAlpha = 0.20f
)

/** 2. 柔和 · 浅灰松青（长时间翻漫低疲劳浅色）。 */
private val PinePalette = SkinPalette(
    id = SkinId.AZURITE, dark = false,
    black = Color(0xFFF4F6F5), deeper = Color(0xFFE9EEEC),
    surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFFAFDFC),
    ink = Color(0xFF1B2421), muted = Color(0xFF56635E),
    accent = Color(0xFF0F766E), onAccent = Color(0xFFFFFFFF),
    ambient = Color(0xFF56635E), danger = Color(0xFFC0322B), seal = Color(0xFFC0322B),
    statusOk = Color(0xFF15803D), statusWarn = Color(0xFF9A5B13),
    stage = Color(0xFF09090B),
    accentStage = Color(0xFF2DD4BF), sealStage = CinemaDanger,
    grainAlpha = 0f, hairlineAlpha = 0.12f, hairlineStrongAlpha = 0.20f
)

/** 3. 建筑 · 钛灰朱砂（冷灰外壳配克制器材红）。 */
private val TitaniumPalette = SkinPalette(
    id = SkinId.XUAN, dark = false,
    black = Color(0xFFF3F3F4), deeper = Color(0xFFE8E8EB),
    surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFFAFAFB),
    ink = Color(0xFF1C1C1E), muted = Color(0xFF5C5C60),
    accent = Color(0xFFB8322E), onAccent = Color(0xFFFFFFFF),
    ambient = Color(0xFF5C5C60), danger = Color(0xFFB8322E), seal = Color(0xFFB8322E),
    statusOk = Color(0xFF1F7A4C), statusWarn = Color(0xFF9A5B13),
    stage = Color(0xFF09090B),
    accentStage = Color(0xFFFF6961), sealStage = Color(0xFFFF6961),
    grainAlpha = 0f, hairlineAlpha = 0.12f, hairlineStrongAlpha = 0.20f
)

fun SkinId.palette(): SkinPalette = when (this) {
    SkinId.CYBERPUNK -> MidnightCinemaPalette
    SkinId.NOIR -> PorcelainPalette
    SkinId.AZURITE -> PinePalette
    SkinId.XUAN -> TitaniumPalette
}

/**
 * 舞台版皮肤：视频播放器、连续播放、漫画阅读器永远恒暗（#09090B），
 * 浅色外壳进入消费层时强制反相文字与强调色，杜绝白底看片或黑底黑字。
 */
fun SkinPalette.forStage(): SkinPalette {
    if (dark) {
        return copy(
            black = stage,
            deeper = Color(0xFF050507),
            accent = accentStage,
            onAccent = OnCinemaBlue
        )
    }
    return SkinPalette(
        id = id,
        dark = true,
        black = stage,
        deeper = Color(0xFF050507),
        surface = GraphiteSurface,
        surfaceRaised = GraphiteRaised,
        ink = Color(0xFFFFFFFF),
        muted = Color(0xFFA1A1A6),
        accent = accentStage,
        onAccent = OnCinemaBlue,
        ambient = Color(0xFFA1A1A6),
        danger = sealStage,
        seal = sealStage,
        statusOk = CinemaOk,
        statusWarn = CinemaWarn,
        hairline = GraphiteHairline,
        stage = stage,
        accentStage = accentStage,
        sealStage = sealStage,
        grainAlpha = 0f,
        hairlineAlpha = 0.12f,
        hairlineStrongAlpha = 0.22f
    )
}

val LocalSkin = staticCompositionLocalOf { MidnightCinemaPalette }
