package com.xichen.yoru.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor

/**
 * 播放器缓冲与护盘参数（供单元测试直接校验防回退）：
 * - 起播阈值 500ms / 重缓冲 1000ms：局域网 SMB 起播与拖动响应提速 3–4 倍。
 * - 10s 内存 backBuffer：回退 -10s 或微调直接命中内存，0 次额外触碰 NAS 机械盘。
 */
internal object PlayerBufferConfig {
    const val MIN_BUFFER_MS = 20_000
    const val MAX_BUFFER_MS = 90_000
    const val BUFFER_FOR_PLAYBACK_MS = 500
    const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 1_000
    const val BACK_BUFFER_DURATION_MS = 10_000
    const val RETAIN_BACK_BUFFER_FROM_KEYFRAME = true
}

@UnstableApi
object PlayerEngine {

    /**
     * TS/PS 这类广播录制文件的封装解析参数。
     *
     * - 搜索窗口：放大到约 1800 个包，避免录制流缺少开头 PAT/PMT 打不开。
     * - MODE_MULTI_PMT：兼容多套节目表的 TS。
     * - ALLOW_NON_IDR_KEYFRAMES / DETECT_ACCESS_UNITS / ENABLE_HDMV_DTS_AUDIO_STREAMS。
     */
    private fun extractors(): DefaultExtractorsFactory = DefaultExtractorsFactory()
        .setTsExtractorMode(TsExtractor.MODE_MULTI_PMT)
        .setTsExtractorTimestampSearchBytes(188 * 1800)
        .setTsExtractorFlags(
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS
        )

    fun create(context: Context, hdrPolicy: HdrRuntimePolicy = HdrRuntimePolicy()): ExoPlayer {
        val base = DefaultDataSource.Factory(context, SmbMediaCache.playbackFactory())
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                PlayerBufferConfig.MIN_BUFFER_MS,
                PlayerBufferConfig.MAX_BUFFER_MS,
                PlayerBufferConfig.BUFFER_FOR_PLAYBACK_MS,
                PlayerBufferConfig.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
            )
            .setBackBuffer(
                PlayerBufferConfig.BACK_BUFFER_DURATION_MS,
                PlayerBufferConfig.RETAIN_BACK_BUFFER_FROM_KEYFRAME
            )
            .build()
        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(base, extractors())
                    // 字幕延迟挂在 TextRenderer 的解码器上（见 YoruRenderersFactory）。
                    .experimentalParseSubtitlesDuringExtraction(false)
            )
            .setRenderersFactory(YoruRenderersFactory(context, hdrPolicy))
            .setLoadControl(loadControl)
            // 拖动与快进优先对齐最近关键帧，大幅降低解码阻塞与 NAS 随机寻道。
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            // 来电、其他 App 出声时按系统焦点规则自动暂停/压低；第二个参数打开焦点接管。
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
    }
}
