package com.xichen.yoru.player

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Consumer
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字幕延迟的实现只改一件事：把一批字幕的出现时间整体挪一下。
 * 挪多少、不挪的时候是否原样返回，都在这里锁住。
 */
class SubtitleDelayTest {

    private val fmt = Format.Builder().build()

    private class FakeParser : SubtitleParser {
        var parsed = 0
        var resets = 0

        override fun parse(
            data: ByteArray,
            offset: Int,
            length: Int,
            options: SubtitleParser.OutputOptions,
            output: Consumer<CuesWithTiming>
        ) {
            parsed++
            output.accept(CuesWithTiming(emptyList(), 1_000_000L, 2_000_000L))
        }

        override fun getCueReplacementBehavior(): Int = 1

        override fun reset() {
            resets++
        }
    }

    private class FakeFactory(private val parser: FakeParser) : SubtitleParser.Factory {
        var supported = 0
        override fun supportsFormat(format: Format): Boolean {
            supported++
            return true
        }

        override fun getCueReplacementBehavior(format: Format): Int = 7

        override fun create(format: Format): SubtitleParser = parser
    }

    private fun wrap(deltaUs: Long, factory: SubtitleParser.Factory = FakeFactory(FakeParser())) =
        SubtitleDelayParserFactory(factory) { deltaUs }

    @Test
    fun `零延迟原样返回同一批`() {
        val batch = CuesWithTiming(emptyList(), 5_000_000L, 1_000_000L)
        assertSame(batch, shiftCues(batch, 0L))
    }

    @Test
    fun `只挪开始时间不动时长`() {
        val shifted = shiftCues(CuesWithTiming(emptyList(), 5_000_000L, 1_000_000L), 500_000L)
        assertEquals(5_500_000L, shifted.startTimeUs)
        assertEquals(1_000_000L, shifted.durationUs)
    }

    @Test
    fun `负数让字幕提前`() {
        val shifted = shiftCues(CuesWithTiming(emptyList(), 5_000_000L, 1_000_000L), -1_200_000L)
        assertEquals(3_800_000L, shifted.startTimeUs)
    }

    @Test
    fun `包装层把每批字幕都挪一次`() {
        val base = FakeParser()
        val parser = wrap(250_000L, FakeFactory(base)).create(fmt)
        val out = mutableListOf<CuesWithTiming>()
        parser.parse(byteArrayOf(1, 2, 3), 0, 3, SubtitleParser.OutputOptions.allCues()) { out.add(it) }
        assertEquals(1, base.parsed)
        assertEquals(1_250_000L, out.single().startTimeUs)
        assertEquals(2_000_000L, out.single().durationUs)
    }

    @Test
    fun `延迟为零时不额外包一层`() {
        val base = FakeParser()
        val parser = wrap(0L, FakeFactory(base)).create(fmt)
        val out = mutableListOf<CuesWithTiming>()
        parser.parse(byteArrayOf(1, 2, 3), 0, 3, SubtitleParser.OutputOptions.allCues()) { out.add(it) }
        assertEquals(1_000_000L, out.single().startTimeUs)
    }

    @Test
    fun `能力判断透传给原始解析器`() {
        val factory = FakeFactory(FakeParser())
        val wrapped = wrap(500_000L, factory)
        assertEquals(true, wrapped.supportsFormat(fmt))
        assertEquals(1, factory.supported)
        assertEquals(7, wrapped.getCueReplacementBehavior(fmt))
    }

    @Test
    fun `重置透传，避免留下上一批字幕`() {
        val base = FakeParser()
        wrap(500_000L, FakeFactory(base)).create(fmt).reset()
        assertEquals(1, base.resets)
    }

    @Test
    fun `TextRenderer 路径的解码器整体平移事件时间`() {
        val parser = wrap(500_000L).create(fmt)
        val decoder = DelayedSubtitleDecoder(parser)
        val subtitle = decoder.decode(byteArrayOf(1, 2, 3), 3, true)
        assertEquals(1_500_000L, subtitle.getEventTime(0))
    }

    @Test
    fun `解码器在流重新开始时重置解析器`() {
        val base = FakeParser()
        val decoder = DelayedSubtitleDecoder(wrap(0L, FakeFactory(base)).create(fmt))
        decoder.decode(byteArrayOf(1), 1, true)
        decoder.decode(byteArrayOf(1), 1, false)
        assertEquals(1, base.resets)
        assertEquals(2, base.parsed)
    }

    @Test
    fun `偏移在每次解码时现取`() {
        var delta = 0L
        val decoder = DelayedSubtitleDecoder(
            SubtitleDelayParserFactory(FakeFactory(FakeParser())) { delta }.create(fmt)
        )
        assertEquals(1_000_000L, decoder.decode(byteArrayOf(1), 1, false).getEventTime(0))
        delta = 2_000_000L
        assertEquals(3_000_000L, decoder.decode(byteArrayOf(1), 1, false).getEventTime(0))
    }

    @Test
    fun `解析器认识的格式走延迟解码，闭路字幕回落默认`() {
        val factory = delayedSubtitleDecoderFactory { 500_000L }
        val srt = Format.Builder().setSampleMimeType(MimeTypes.APPLICATION_SUBRIP).build()
        val cea = Format.Builder().setSampleMimeType(MimeTypes.APPLICATION_CEA608).build()
        assertTrue(factory.supportsFormat(srt))
        assertTrue(factory.supportsFormat(cea))
        assertTrue(factory.createDecoder(srt) is DelayedSubtitleDecoder)
        // 闭路字幕不在解析器能力内，createDecoder 会回落 DEFAULT；
        // Cea608Decoder 构造期会写 Android 日志，JVM 上不能实例化，这里锁分支条件。
        assertTrue(!SubtitleDelayParserFactory { 0L }.supportsFormat(cea))
    }
}
