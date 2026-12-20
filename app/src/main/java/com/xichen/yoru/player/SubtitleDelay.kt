package com.xichen.yoru.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.Consumer
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.text.SubtitleDecoderFactory
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SimpleSubtitleDecoder
import androidx.media3.extractor.text.Subtitle
import androidx.media3.extractor.text.SubtitleDecoder
import androidx.media3.extractor.text.SubtitleParser

/**
 * 字幕延迟：把解析出来的一批字幕整体平移。
 *
 * 时间轴挂在 [CuesWithTiming]（startTimeUs + durationUs）上，单条 Cue 里没有起止时间，
 * 所以平移这一批就等于播放器里的"字幕延迟"，音视频时钟完全不动。
 * 偏移每次解码时现取：内嵌字幕按样本逐条解码，+/- 后下一条就生效；
 * 外挂字幕整份文件一次解码，要拖动进度条或重进播放触发重新解码才生效。
 */
fun shiftCues(batch: CuesWithTiming, deltaUs: Long): CuesWithTiming =
    if (deltaUs == 0L || batch.startTimeUs == C.TIME_UNSET) {
        batch
    } else {
        CuesWithTiming(batch.cues, (batch.startTimeUs + deltaUs).coerceAtLeast(0L), batch.durationUs)
    }

@UnstableApi
class SubtitleDelayParserFactory(
    private val delegate: SubtitleParser.Factory = DefaultSubtitleParserFactory(),
    private val deltaUs: () -> Long
) : SubtitleParser.Factory {

    override fun supportsFormat(format: Format): Boolean = delegate.supportsFormat(format)

    override fun getCueReplacementBehavior(format: Format): Int =
        delegate.getCueReplacementBehavior(format)

    override fun create(format: Format): SubtitleParser {
        val base = delegate.create(format)
        return object : SubtitleParser by base {
            override fun parse(
                data: ByteArray,
                offset: Int,
                length: Int,
                options: SubtitleParser.OutputOptions,
                output: Consumer<CuesWithTiming>
            ) {
                val delta = deltaUs()
                if (delta == 0L) {
                    base.parse(data, offset, length, options, output)
                } else {
                    base.parse(data, offset, length, options, Consumer { batch ->
                        output.accept(shiftCues(batch, delta))
                    })
                }
            }

            override fun reset() {
                base.reset()
            }
        }
    }
}

/**
 * TextRenderer 用的解码器：把原始字幕样本交给带延迟的解析器。
 *
 * 外挂字幕（SingleSampleMediaSource）和内嵌字幕都是原始样本进 TextRenderer，由它自带的
 * SubtitleDecoderFactory 解码；PlayerEngine 已关闭 extraction 期转码，保证样本必经这里。
 * 只挂 ExtractorsFactory 影响不到这两条路。
 * [reset] 为真表示流重新开始（拖动/换轨），先清解析器状态再解，避免留下上一批字幕。
 */
@UnstableApi
internal class DelayedSubtitleDecoder(private val parser: SubtitleParser) :
    SimpleSubtitleDecoder("YoruSubtitleDelay") {

    public override fun decode(data: ByteArray, length: Int, reset: Boolean): Subtitle {
        if (reset) parser.reset()
        return parser.parseToLegacySubtitle(data, 0, length)
    }
}

/**
 * 字幕延迟的解码器工厂：解析器认识的格式走延迟解码，其余（CEA-608/708 等闭路字幕）原样交给默认工厂。
 * 偏移在每次解码时现取，面板上 +/- 之后重新解码（拖动/重进播放）即生效。
 */
@UnstableApi
internal fun delayedSubtitleDecoderFactory(deltaUs: () -> Long): SubtitleDecoderFactory =
    object : SubtitleDecoderFactory {
        private val parserFactory = SubtitleDelayParserFactory(deltaUs = deltaUs)

        override fun supportsFormat(format: Format): Boolean =
            SubtitleDecoderFactory.DEFAULT.supportsFormat(format)

        override fun createDecoder(format: Format): SubtitleDecoder =
            if (parserFactory.supportsFormat(format)) {
                DelayedSubtitleDecoder(parserFactory.create(format))
            } else {
                SubtitleDecoderFactory.DEFAULT.createDecoder(format)
            }
    }
