package com.xichen.yoru.util

/** 文件属性层的 HDR 类型；视频播放时的真实色彩信息由播放器侧映射进来。 */
enum class HdrKind(val label: String) {
    NONE(""),
    HDR("HDR"),
    HDR10("HDR10"),
    HDR10_PLUS("HDR10+"),
    HLG("HLG"),
    DOLBY_VISION("杜比视界"),
    ULTRA_HDR("Ultra HDR"),
    HDR_IMAGE("HDR 图片");

    val isHdr: Boolean get() = this != NONE
}

enum class HdrColorMode(val label: String, val hint: String) {
    AUTO("自动", "优先激发真 HDR；缺标签自动补全，杜比视界不支持时回退 HDR10"),
    FORCE_HDR10("强制 HDR10", "按 HDR10 (PQ) 补全色彩，杜比视界改走 HDR10 基础层"),
    FORCE_HLG("强制 HLG", "按广色域 HLG 曲线解析（适合相机/录屏/广播片源）"),
    TONE_MAP_SDR("映射为 SDR", "通过解码器色调映射为普通画质，防发灰、夜间防刺眼")
}

/** 展示状态：浏览/预览只声明文件属性，展示层才声明呈现状态。 */
enum class HdrState {
    ENABLED,
    DYNAMIC_BASE_HDR,
    DV_FALLBACK_HDR10,
    METADATA_PATCHED,
    TONE_MAPPED_SDR,
    PENDING,
    DEGRADED_SCREEN,
    DEGRADED_DECODER,
    DEGRADED_METADATA;

    val isDegraded: Boolean
        get() = this == DEGRADED_SCREEN || this == DEGRADED_DECODER || this == DEGRADED_METADATA
}

/** 角标语义极性：用于统一指示点与辅助文字色，不引入花哨装饰色。 */
enum class HdrBadgeTone {
    ACTIVE,
    MUTED,
    DEGRADED
}

data class HdrResolution(
    val effectiveKind: HdrKind,
    val state: HdrState,
    val preferSurfaceView: Boolean
)

/**
 * HDR 唯一文案与判定词典。浏览 / 预览 / 展示 / 小窗四处共用，
 * 保证同一文件在各场景的子类型文本逐字一致。纯 Kotlin，可 JVM 单测。
 */
object HdrRules {
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "avif", "jxl")

    /** 文件属性启发式：工程暂不解析图片 gain map，按文件名 / 扩展名标注，不静默降级。 */
    fun fromName(name: String): HdrKind {
        val lower = name.lowercase()
        val ext = lower.substringAfterLast('.', "")
        return when {
            lower.contains("dovi") || lower.contains("dolby") || lower.contains("dv_") -> HdrKind.DOLBY_VISION
            lower.contains("hdr10+") || lower.contains("hdr10plus") -> HdrKind.HDR10_PLUS
            lower.contains("hdr10") -> HdrKind.HDR10
            lower.contains("hlg") -> HdrKind.HLG
            lower.contains("uhdr") || (lower.contains("ultra") && lower.contains("hdr")) -> HdrKind.ULTRA_HDR
            lower.contains("hdr") -> if (ext in IMAGE_EXT) HdrKind.HDR_IMAGE else HdrKind.HDR
            else -> HdrKind.NONE
        }
    }

    fun badge(kind: HdrKind): String = kind.label

    /** 极小网格/紧凑角标使用的短标签，避免 4 列缩略图上「杜比视界」过宽。 */
    fun microBadge(kind: HdrKind): String = when (kind) {
        HdrKind.NONE -> ""
        HdrKind.DOLBY_VISION -> "DV"
        HdrKind.HDR10_PLUS -> "HDR10+"
        HdrKind.HDR10 -> "HDR10"
        HdrKind.HLG -> "HLG"
        HdrKind.ULTRA_HDR -> "UHDR"
        HdrKind.HDR_IMAGE, HdrKind.HDR -> "HDR"
    }

    /**
     * 将 MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER（对应 MediaFormat.COLOR_TRANSFER_*）
     * 映射为 HdrKind：6 = ST2084 (PQ/HDR10)，7 = HLG。
     */
    fun fromColorTransfer(colorTransfer: Int?): HdrKind = when (colorTransfer) {
        6 -> HdrKind.HDR10
        7 -> HdrKind.HLG
        else -> HdrKind.NONE
    }

    /**
     * 浏览目录时的三层零额外 I/O 合并规则：
     * 1. 播放器 Media3 实测真值（fromPlayback = true）权威最高；
     * 2. 抽帧顺带采集到 PQ/HLG 时，若文件名已标出更细分的杜比视界/HDR10+ 则保留细分标签；
     * 3. 尚未播过也未抽帧时回落到文件名启发式。
     */
    fun mergeBrowseKind(
        nameKind: HdrKind,
        probedKind: HdrKind?,
        fromPlayback: Boolean
    ): HdrKind {
        if (fromPlayback && probedKind != null) return probedKind
        if (probedKind != null && probedKind.isHdr) {
            val keepSpecificName = probedKind == HdrKind.HDR10 &&
                (nameKind == HdrKind.DOLBY_VISION || nameKind == HdrKind.HDR10_PLUS)
            return if (keepSpecificName) nameKind else probedKind
        }
        return nameKind
    }

    /** 纯杜比视界 Profile 5（dvhe.05 / dvh1.05）不含 HDR10 兼容基础层。 */
    fun isDolbyVisionProfile5(codecs: String?): Boolean {
        val lower = codecs.orEmpty().lowercase()
        return lower.contains("dvhe.05") || lower.contains("dvh1.05")
    }

    /**
     * 展示状态判定。四项依次问：元数据齐不齐 → 屏幕能不能出 → 解码器能不能解。
     * 任一项不满足就落到对应的 SDR 降级态，不把「文件是 HDR」直接当成「正在 HDR 播放」。
     */
    fun resolveState(
        kind: HdrKind,
        metadataComplete: Boolean,
        screenSupportsHdr: Boolean,
        decoderSupportsHdr: Boolean
    ): HdrState = when {
        kind == HdrKind.NONE -> HdrState.PENDING
        !metadataComplete -> HdrState.DEGRADED_METADATA
        !screenSupportsHdr -> HdrState.DEGRADED_SCREEN
        !decoderSupportsHdr -> HdrState.DEGRADED_DECODER
        else -> HdrState.ENABLED
    }

    /** 完整播放管线状态判定，涵盖手动色彩覆写、半残补全、DV 回退 HDR10 与硬件 SDR 色调映射。 */
    fun resolvePlaybackState(
        rawKind: HdrKind,
        mode: HdrColorMode,
        metadataComplete: Boolean,
        metadataPatched: Boolean,
        screenSupportsHdr: Boolean,
        decoderSupportsHdr: Boolean,
        dvFallbackToHevc: Boolean,
        toneMappedToSdr: Boolean
    ): HdrResolution {
        val effectiveKind = when (mode) {
            HdrColorMode.FORCE_HDR10 -> if (rawKind == HdrKind.DOLBY_VISION) HdrKind.DOLBY_VISION else HdrKind.HDR10
            HdrColorMode.FORCE_HLG -> HdrKind.HLG
            else -> rawKind
        }
        if (effectiveKind == HdrKind.NONE) {
            return HdrResolution(HdrKind.NONE, HdrState.PENDING, preferSurfaceView = false)
        }
        if (mode == HdrColorMode.TONE_MAP_SDR) {
            return HdrResolution(effectiveKind, HdrState.TONE_MAPPED_SDR, preferSurfaceView = false)
        }
        if (!screenSupportsHdr) {
            val state = if (toneMappedToSdr) HdrState.TONE_MAPPED_SDR else HdrState.DEGRADED_SCREEN
            return HdrResolution(effectiveKind, state, preferSurfaceView = false)
        }
        if (!decoderSupportsHdr) {
            return HdrResolution(effectiveKind, HdrState.DEGRADED_DECODER, preferSurfaceView = false)
        }
        return when {
            dvFallbackToHevc -> HdrResolution(effectiveKind, HdrState.DV_FALLBACK_HDR10, preferSurfaceView = true)
            metadataPatched -> HdrResolution(effectiveKind, HdrState.METADATA_PATCHED, preferSurfaceView = true)
            rawKind == HdrKind.HDR10_PLUS -> HdrResolution(effectiveKind, HdrState.DYNAMIC_BASE_HDR, preferSurfaceView = true)
            !metadataComplete && rawKind != HdrKind.DOLBY_VISION ->
                HdrResolution(effectiveKind, HdrState.DEGRADED_METADATA, preferSurfaceView = false)
            else -> HdrResolution(effectiveKind, HdrState.ENABLED, preferSurfaceView = true)
        }
    }

    /** 只声明文件属性、还没进播放器的场景（浏览列表）停在待命态。 */
    fun pendingState(kind: HdrKind): HdrState =
        if (kind.isHdr) HdrState.PENDING else HdrState.ENABLED

    /** 角标语义极性判定：真 HDR / 基础层 / 补全态点亮；色调映射与待命态静默；降级态告警。 */
    fun badgeTone(state: HdrState?): HdrBadgeTone = when {
        state == null -> HdrBadgeTone.ACTIVE
        state.isDegraded -> HdrBadgeTone.DEGRADED
        state == HdrState.PENDING || state == HdrState.TONE_MAPPED_SDR -> HdrBadgeTone.MUTED
        else -> HdrBadgeTone.ACTIVE
    }

    /**
     * 精简角标辅助文案：仅在存在回退、补全、映射或降级时附带短标签；
     * 正常真 HDR 输出时返回 null，由活跃指示点与格式名本身表达，避免画面角落冗长。
     */
    fun compactStateLabel(state: HdrState): String? = when (state) {
        HdrState.ENABLED, HdrState.PENDING -> null
        HdrState.DYNAMIC_BASE_HDR -> "基础层"
        HdrState.DV_FALLBACK_HDR10 -> "HDR10 层"
        HdrState.METADATA_PATCHED -> "已补全"
        HdrState.TONE_MAPPED_SDR -> "SDR"
        HdrState.DEGRADED_SCREEN -> "降级·屏"
        HdrState.DEGRADED_DECODER -> "降级·解"
        HdrState.DEGRADED_METADATA -> "降级·缺"
    }

    /** 完整状态说明，供播放器色彩面板等详细展示场景使用。 */
    fun stateLabel(state: HdrState): String = when (state) {
        HdrState.ENABLED -> "HDR 输出"
        HdrState.DYNAMIC_BASE_HDR -> "基础 HDR"
        HdrState.DV_FALLBACK_HDR10 -> "HDR10 基础层"
        HdrState.METADATA_PATCHED -> "已补全 HDR"
        HdrState.TONE_MAPPED_SDR -> "SDR 色调映射"
        HdrState.PENDING -> "HDR 待命"
        HdrState.DEGRADED_SCREEN -> "SDR 降级 · 屏幕不支持"
        HdrState.DEGRADED_DECODER -> "SDR 降级 · 解码不支持"
        HdrState.DEGRADED_METADATA -> "SDR 降级 · 元数据缺失"
    }
}
