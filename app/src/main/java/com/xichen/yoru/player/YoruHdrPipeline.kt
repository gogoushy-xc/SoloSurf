package com.xichen.yoru.player

import android.content.Context
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import com.xichen.yoru.util.HdrColorMode
import com.xichen.yoru.util.HdrRules
import java.nio.ByteBuffer

/**
 * 播放器线程与 UI/控制器之间的 HDR 运行时策略桥。
 * 回调可能发生在 ExoPlayer 播放线程，所有状态字段均使用 Volatile 并在接收侧写入线程安全 StateFlow。
 */
@UnstableApi
class HdrRuntimePolicy {
    @Volatile var colorMode: HdrColorMode = HdrColorMode.AUTO
    @Volatile var screenSupportsHdr: Boolean = false
    @Volatile var screenSupportsDv: Boolean = false
    @Volatile var requestSdrToneMapForMini: Boolean = false
    @Volatile var configEpoch: Int = 0

    @Volatile var dvFallbackToHevc: Boolean = false
    @Volatile var metadataPatched: Boolean = false
    @Volatile var hardwareToneMapped: Boolean = false
    @Volatile var onRuntimeUpdated: (() -> Unit)? = null

    fun resetRuntime() {
        dvFallbackToHevc = false
        metadataPatched = false
        hardwareToneMapped = false
    }

    fun notifyUpdated() {
        onRuntimeUpdated?.invoke()
    }
}

/**
 * 自定义视频渲染器：
 * 1. 杜比视界在设备不支持当前 Profile 或手动指定「强制 HDR10」时，自动回退 HEVC 10bit 解码基础层；
 * 2. 对缺色域/缺曲线的非标准 HDR 自动或按手动模式补全 ColorInfo / MediaFormat 色彩键；
 * 3. 「映射为 SDR」、非 HDR 屏兜底或小窗启播时，在 API 31+ 注入硬件级 HDR -> SDR 色调映射请求。
 */
@UnstableApi
class YoruVideoRenderer(
    context: Context,
    codecAdapterFactory: MediaCodecAdapter.Factory,
    mediaCodecSelector: MediaCodecSelector,
    allowedJoiningTimeMs: Long,
    enableDecoderFallback: Boolean,
    eventHandler: Handler?,
    eventListener: VideoRendererEventListener?,
    maxDroppedFramesToNotify: Int,
    private val policy: HdrRuntimePolicy
) : MediaCodecVideoRenderer(
    context,
    codecAdapterFactory,
    mediaCodecSelector,
    allowedJoiningTimeMs,
    enableDecoderFallback,
    eventHandler,
    eventListener,
    maxDroppedFramesToNotify
) {
    private val appContext = context.applicationContext

    override fun getDecoderInfos(
        mediaCodecSelector: MediaCodecSelector,
        format: Format,
        requiresSecureDecoder: Boolean
    ): List<MediaCodecInfo> {
        if (format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION) {
            val forceFallback = policy.colorMode == HdrColorMode.FORCE_HDR10 || !policy.screenSupportsDv
            if (!forceFallback) {
                val base = super.getDecoderInfos(mediaCodecSelector, format, requiresSecureDecoder)
                if (base.any { it.mimeType == MimeTypes.VIDEO_DOLBY_VISION && it.isFormatSupported(appContext, format) }) {
                    policy.dvFallbackToHevc = false
                    policy.notifyUpdated()
                    return base
                }
            }
            if (!HdrRules.isDolbyVisionProfile5(format.codecs) || policy.colorMode == HdrColorMode.FORCE_HDR10) {
                val alt = MediaCodecUtil.getAlternativeDecoderInfos(
                    mediaCodecSelector, format, requiresSecureDecoder, false
                ).ifEmpty {
                    mediaCodecSelector.getDecoderInfos(MimeTypes.VIDEO_H265, requiresSecureDecoder, false)
                }
                if (alt.isNotEmpty()) {
                    policy.dvFallbackToHevc = true
                    policy.notifyUpdated()
                    return alt
                }
            }
        } else {
            policy.dvFallbackToHevc = false
        }
        return super.getDecoderInfos(mediaCodecSelector, format, requiresSecureDecoder)
    }

    override fun onInputFormatChanged(formatHolder: FormatHolder): DecoderReuseEvaluation? {
        val raw = formatHolder.format
        if (raw != null) {
            val rawKind = HdrOutput.classifyFormat(raw)
            val mode = policy.colorMode
            val dvFallback = raw.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION &&
                (mode == HdrColorMode.FORCE_HDR10 || policy.dvFallbackToHevc)
            val effective = HdrOutput.buildEffectiveColorInfo(rawKind, raw.colorInfo, mode, dvFallback)
            policy.metadataPatched = HdrOutput.needsMetadataPatch(rawKind, raw.colorInfo, mode)
            if (effective != null && effective != raw.colorInfo) {
                formatHolder.format = raw.buildUpon().setColorInfo(effective).build()
            }
            policy.notifyUpdated()
        }
        return super.onInputFormatChanged(formatHolder)
    }

    override fun getMediaFormat(
        format: Format,
        codecMimeType: String,
        codecMaxValues: CodecMaxValues,
        codecOperatingRate: Float,
        deviceNeedsNoPostProcessWorkaround: Boolean,
        tunnelingAudioSessionId: Int
    ): MediaFormat {
        val mf = super.getMediaFormat(
            format,
            codecMimeType,
            codecMaxValues,
            codecOperatingRate,
            deviceNeedsNoPostProcessWorkaround,
            tunnelingAudioSessionId
        )
        val rawKind = HdrOutput.classifyFormat(format)
        val dvFallback = (format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION &&
            codecMimeType != MimeTypes.VIDEO_DOLBY_VISION) || policy.dvFallbackToHevc
        val effective = HdrOutput.buildEffectiveColorInfo(rawKind, format.colorInfo, policy.colorMode, dvFallback)
        if (effective != null) {
            if (effective.colorSpace != Format.NO_VALUE) {
                mf.setInteger(MediaFormat.KEY_COLOR_STANDARD, effective.colorSpace)
            }
            if (effective.colorTransfer != Format.NO_VALUE) {
                mf.setInteger(MediaFormat.KEY_COLOR_TRANSFER, effective.colorTransfer)
            }
            if (effective.colorRange != Format.NO_VALUE) {
                mf.setInteger(MediaFormat.KEY_COLOR_RANGE, effective.colorRange)
            }
            effective.hdrStaticInfo?.let {
                mf.setByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO, ByteBuffer.wrap(it))
            }
        }
        val isEffectiveHdr = rawKind.isHdr || (effective != null && ColorInfo.isTransferHdr(effective))
        val wantSdrToneMap = isEffectiveHdr && (
            policy.colorMode == HdrColorMode.TONE_MAP_SDR ||
                !policy.screenSupportsHdr ||
                policy.requestSdrToneMapForMini
            )
        if (wantSdrToneMap && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            mf.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            policy.hardwareToneMapped = true
        } else {
            policy.hardwareToneMapped = false
        }
        policy.notifyUpdated()
        return mf
    }
}
