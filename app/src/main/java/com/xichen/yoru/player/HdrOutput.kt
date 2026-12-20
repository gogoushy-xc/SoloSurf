package com.xichen.yoru.player

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.view.Display
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import com.xichen.yoru.util.HdrColorMode
import com.xichen.yoru.util.HdrKind
import com.xichen.yoru.util.HdrRules

data class DecoderProbeResult(
    val supported: Boolean,
    val dvFallbackToHevc: Boolean
)

/**
 * HDR 输出能力、色彩补全与解码探测的唯一入口。
 *
 * 只回答「这台设备这条流能不能出 HDR / 该如何补全色彩信息或回退基础层」，
 * 不碰文件名的启发式标注；纯规则判定在 util/HdrRules。
 */
@UnstableApi
object HdrOutput {

    fun classifyFormat(format: Format): HdrKind {
        val mime = format.sampleMimeType
        val codecs = format.codecs.orEmpty().lowercase()
        if (mime == MimeTypes.VIDEO_DOLBY_VISION ||
            codecs.startsWith("dvhe") || codecs.startsWith("dvh1") || codecs.startsWith("dav1")
        ) {
            return HdrKind.DOLBY_VISION
        }
        val info = format.colorInfo ?: return HdrKind.NONE
        return when {
            info.colorTransfer == C.COLOR_TRANSFER_ST2084 && codecs.contains("hdr10+") -> HdrKind.HDR10_PLUS
            info.colorTransfer == C.COLOR_TRANSFER_ST2084 -> HdrKind.HDR10
            info.colorTransfer == C.COLOR_TRANSFER_HLG -> HdrKind.HLG
            info.colorSpace == C.COLOR_SPACE_BT2020 -> HdrKind.HDR
            else -> HdrKind.NONE
        }
    }

    /** 屏幕是否声明支持任意 HDR 传输类型。 */
    @Suppress("DEPRECATION")
    fun screenSupportsHdr(context: Context): Boolean {
        val display = (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
        val types = display?.hdrCapabilities?.supportedHdrTypes ?: return false
        return types.isNotEmpty()
    }

    /** 屏幕是否声明支持杜比视界显示。 */
    @Suppress("DEPRECATION")
    fun screenSupportsDolbyVision(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val display = (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
        val types = display?.hdrCapabilities?.supportedHdrTypes ?: return false
        return Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in types
    }

    /** Android 12 (API 31+) 支持硬件解码器级 HDR -> SDR 色调映射。 */
    fun supportsHardwareSdrToneMapping(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /**
     * 元数据是否完整到足以判断 HDR 呈现。
     * 杜比视界由 DV 解码器解析 RPU，不再误判为元数据缺失。
     */
    fun metadataComplete(kind: HdrKind, colorInfo: ColorInfo?): Boolean {
        if (kind == HdrKind.DOLBY_VISION) return true
        if (colorInfo == null) return false
        if (colorInfo.colorSpace != C.COLOR_SPACE_BT2020) return false
        val transfer = colorInfo.colorTransfer
        return transfer == C.COLOR_TRANSFER_ST2084 || transfer == C.COLOR_TRANSFER_HLG
    }

    fun needsMetadataPatch(rawKind: HdrKind, colorInfo: ColorInfo?, mode: HdrColorMode): Boolean = when (mode) {
        HdrColorMode.FORCE_HLG -> true
        HdrColorMode.FORCE_HDR10 -> rawKind != HdrKind.DOLBY_VISION
        HdrColorMode.AUTO -> rawKind.isHdr && rawKind != HdrKind.DOLBY_VISION && !metadataComplete(rawKind, colorInfo)
        HdrColorMode.TONE_MAP_SDR -> false
    }

    /**
     * 按当前模式构建最终交给解码器的 ColorInfo。
     * 对半残 HDR 或手动指定 HDR10/HLG 的片源补齐 BT.2020 + ST2084/HLG + 10bit，
     * 同时保证 TONE_MAP_SDR 时输入侧色彩信息完整以便硬件 ToneMapper 正确工作。
     */
    fun buildEffectiveColorInfo(
        rawKind: HdrKind,
        rawColorInfo: ColorInfo?,
        mode: HdrColorMode,
        dvFallbackToHevc: Boolean
    ): ColorInfo? {
        val validRange = rawColorInfo?.colorRange?.takeIf { it != Format.NO_VALUE } ?: C.COLOR_RANGE_LIMITED
        val validLuma = rawColorInfo?.lumaBitdepth?.takeIf { it != Format.NO_VALUE } ?: 10
        val validChroma = rawColorInfo?.chromaBitdepth?.takeIf { it != Format.NO_VALUE } ?: 10

        return when {
            mode == HdrColorMode.FORCE_HLG -> ColorInfo.Builder()
                .setColorSpace(C.COLOR_SPACE_BT2020)
                .setColorRange(validRange)
                .setColorTransfer(C.COLOR_TRANSFER_HLG)
                .setHdrStaticInfo(rawColorInfo?.hdrStaticInfo)
                .setLumaBitdepth(validLuma)
                .setChromaBitdepth(validChroma)
                .build()

            mode == HdrColorMode.FORCE_HDR10 || dvFallbackToHevc -> ColorInfo.Builder()
                .setColorSpace(C.COLOR_SPACE_BT2020)
                .setColorRange(validRange)
                .setColorTransfer(C.COLOR_TRANSFER_ST2084)
                .setHdrStaticInfo(rawColorInfo?.hdrStaticInfo)
                .setLumaBitdepth(validLuma)
                .setChromaBitdepth(validChroma)
                .build()

            rawKind.isHdr && rawKind != HdrKind.DOLBY_VISION && !metadataComplete(rawKind, rawColorInfo) -> {
                val transfer = rawColorInfo?.colorTransfer?.takeIf {
                    it == C.COLOR_TRANSFER_ST2084 || it == C.COLOR_TRANSFER_HLG
                } ?: C.COLOR_TRANSFER_ST2084
                ColorInfo.Builder()
                    .setColorSpace(C.COLOR_SPACE_BT2020)
                    .setColorRange(validRange)
                    .setColorTransfer(transfer)
                    .setHdrStaticInfo(rawColorInfo?.hdrStaticInfo)
                    .setLumaBitdepth(validLuma)
                    .setChromaBitdepth(validChroma)
                    .build()
            }

            else -> rawColorInfo
        }
    }

    fun probeDecoderCapability(
        context: Context,
        format: Format,
        rawKind: HdrKind,
        effectiveColorInfo: ColorInfo?,
        mode: HdrColorMode,
        screenSupportsDv: Boolean
    ): DecoderProbeResult {
        if (rawKind == HdrKind.DOLBY_VISION) {
            val forceFallback = mode == HdrColorMode.FORCE_HDR10 || !screenSupportsDv
            if (!forceFallback && hasNativeDolbyVisionDecoder(context, format)) {
                return DecoderProbeResult(supported = true, dvFallbackToHevc = false)
            }
            if ((!HdrRules.isDolbyVisionProfile5(format.codecs) || mode == HdrColorMode.FORCE_HDR10) &&
                hasHevc10BitDecoder()
            ) {
                return DecoderProbeResult(supported = true, dvFallbackToHevc = true)
            }
            return DecoderProbeResult(supported = false, dvFallbackToHevc = false)
        }
        return DecoderProbeResult(
            supported = decoderSupportsHdr(format, effectiveColorInfo),
            dvFallbackToHevc = false
        )
    }

    fun hasNativeDolbyVisionDecoder(context: Context, format: Format): Boolean = runCatching {
        MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_DOLBY_VISION, false, false)
            .any { it.isFormatSupported(context, format) }
    }.getOrDefault(false)

    fun hasHevc10BitDecoder(): Boolean = runCatching {
        val requested = MediaFormat().apply {
            setString(MediaFormat.KEY_MIME, MediaFormat.MIMETYPE_VIDEO_HEVC)
            setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10)
        }
        MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(requested) != null
    }.getOrDefault(false)

    /** 是否存在能解这条 10bit HDR 流的解码器。 */
    fun decoderSupportsHdr(format: Format, colorInfo: ColorInfo?): Boolean {
        val mime = format.sampleMimeType ?: return false
        val transfer = colorInfo?.colorTransfer ?: return false
        if (transfer != C.COLOR_TRANSFER_ST2084 && transfer != C.COLOR_TRANSFER_HLG) return false
        val requested = MediaFormat().apply {
            setString(MediaFormat.KEY_MIME, mime)
            when {
                mime.contains("hevc", ignoreCase = true) ->
                    setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10)
                mime.contains("av1", ignoreCase = true) ->
                    setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10)
                mime.contains("vp9", ignoreCase = true) ->
                    setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.VP9Profile2)
            }
        }
        return runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(requested) != null
        }.getOrDefault(false)
    }
}
