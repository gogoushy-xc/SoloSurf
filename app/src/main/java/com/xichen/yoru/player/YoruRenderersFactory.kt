package com.xichen.yoru.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.ExperimentalFfmpegVideoRenderer
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import com.xichen.yoru.Yoru

/**
 * 解码内核：系统 MediaCodec 优先，FFmpeg 兜底。
 *
 * 手机硬解覆盖不到 MPEG-2 视频和 AC-3/E-AC-3/DTS/MP2 音轨，而广播录制的 TS 恰好全是这些。
 * FFmpeg 渲染器排在系统渲染器之后，只有系统解不动的轨道才会走软解，硬解路径完全不受影响。
 */
/** 当前设备实际可用的解码能力，设置页与错误提示都会用到。 */
@UnstableApi
object DecoderKernel {

    val ffmpegReady: Boolean = runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)

    fun describe(): String = if (ffmpegReady) {
        "系统硬解 + FFmpeg 兜底"
    } else {
        "仅系统解码器"
    }

    /** FFmpeg 额外解锁的常见轨道，用于「为什么这条播不了」的自证。 */
    fun extraFormats(): String = if (!ffmpegReady) {
        "未加载"
    } else {
        listOf(
            "video/mpeg2" to "MPEG-2",
            "audio/ac3" to "AC-3",
            "audio/eac3" to "E-AC-3",
            "audio/dts" to "DTS"
        ).filter { (mime, _) -> runCatching { FfmpegLibrary.supportsFormat(mime) }.getOrDefault(false) }
            .joinToString("/") { it.second }
            .ifBlank { "无" }
    }
}

@UnstableApi
class YoruRenderersFactory(
    context: Context,
    private val hdrPolicy: HdrRuntimePolicy = HdrRuntimePolicy()
) : DefaultRenderersFactory(context) {

    private val ffmpegAvailable = runCatching { FfmpegLibrary.isAvailable() }
        .onFailure { Log.w(TAG, "ffmpeg library unavailable", it) }
        .getOrDefault(false)

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        handler: Handler,
        eventHandler: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>
    ) {
        out.add(
            YoruVideoRenderer(
                context = context,
                codecAdapterFactory = codecAdapterFactory,
                mediaCodecSelector = mediaCodecSelector,
                allowedJoiningTimeMs = allowedVideoJoiningTimeMs,
                enableDecoderFallback = enableDecoderFallback,
                eventHandler = handler,
                eventListener = eventHandler,
                maxDroppedFramesToNotify = MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
                policy = hdrPolicy
            )
        )
        if (!ffmpegAvailable) return
        runCatching {
            out.add(
                ExperimentalFfmpegVideoRenderer(
                    allowedVideoJoiningTimeMs,
                    handler,
                    eventHandler,
                    MAX_OUTPUT_BUFFER_COUNT
                )
            )
        }.onFailure { Log.w(TAG, "ffmpeg video renderer unavailable", it) }
    }

    /**
     * 字幕延迟必须挂在 TextRenderer 上：PlayerEngine 关闭了 extraction 期字幕转码，
     * 外挂/内嵌字幕都以原始样本进这里解码；只挂 ExtractorsFactory 会静默失效。
     * 1.11 的 TextRenderer 构造器默认 legacyDecodingEnabled=false（只认 x-media3-cues），
     * 收到原始 srt 样本会直接抛 IllegalStateException，必须显式打开。
     * 与父类一致只放一个 TextRenderer，闭路字幕格式由延迟工厂内部回落到默认解码器。
     */
    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>
    ) {
        out.add(
            TextRenderer(
                output,
                outputLooper,
                delayedSubtitleDecoderFactory { Yoru.settings.current.subtitleOffsetMs * 1_000L }
            ).apply { experimentalSetLegacyDecodingEnabled(true) }
        )
    }

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enablePeerHandling: Boolean,
        audioSink: AudioSink,
        handler: Handler,
        eventHandler: AudioRendererEventListener,
        out: ArrayList<Renderer>
    ) {
        super.buildAudioRenderers(
            context, extensionRendererMode, mediaCodecSelector,
            enablePeerHandling, audioSink, handler, eventHandler, out
        )
        if (!ffmpegAvailable) return
        runCatching {
            out.add(FfmpegAudioRenderer(handler, eventHandler, audioSink))
        }.onFailure { Log.w(TAG, "ffmpeg audio renderer unavailable", it) }
    }

    private companion object {
        const val TAG = "YORU-PLAYER"
        const val MAX_OUTPUT_BUFFER_COUNT = 8
    }
}
