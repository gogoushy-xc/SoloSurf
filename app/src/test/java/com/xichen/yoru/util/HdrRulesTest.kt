package com.xichen.yoru.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HdrRulesTest {

    @Test
    fun `普通文件不标 HDR`() {
        assertEquals(HdrKind.NONE, HdrRules.fromName("假期视频.mp4"))
        assertFalse(HdrRules.fromName("IMG_2026.jpg").isHdr)
    }

    @Test
    fun `视频子类型可区分`() {
        assertEquals(HdrKind.HDR10, HdrRules.fromName("影片.HDR10.mkv"))
        assertEquals(HdrKind.HDR10_PLUS, HdrRules.fromName("影片.HDR10+.mp4"))
        assertEquals(HdrKind.HLG, HdrRules.fromName("直播.HLG.ts"))
        assertEquals(HdrKind.DOLBY_VISION, HdrRules.fromName("电影.DoVi.mp4"))
    }

    @Test
    fun `图片 HDR 与视频 HDR 分开标注`() {
        assertEquals(HdrKind.HDR_IMAGE, HdrRules.fromName("照片_HDR.jpg"))
        assertEquals(HdrKind.ULTRA_HDR, HdrRules.fromName("IMG_UHDR.jpeg"))
        assertEquals(HdrKind.HDR, HdrRules.fromName("视频_HDR.mkv"))
    }

    @Test
    fun `大小写不敏感`() {
        assertEquals(HdrKind.HDR10, HdrRules.fromName("Movie.hdr10.MP4"))
    }

    @Test
    fun `同一类型在四处文案逐字一致`() {
        val kind = HdrKind.HDR10
        assertEquals("HDR10", HdrRules.badge(kind))
        assertEquals(kind.label, HdrRules.badge(kind))
    }

    @Test
    fun `降级状态都带原因`() {
        listOf(
            HdrState.DEGRADED_SCREEN,
            HdrState.DEGRADED_DECODER,
            HdrState.DEGRADED_METADATA
        ).forEach {
            assertTrue(it.isDegraded)
            assertTrue(HdrRules.stateLabel(it).startsWith("SDR 降级 · "))
        }
        listOf(
            HdrState.ENABLED,
            HdrState.DYNAMIC_BASE_HDR,
            HdrState.DV_FALLBACK_HDR10,
            HdrState.METADATA_PATCHED,
            HdrState.TONE_MAPPED_SDR,
            HdrState.PENDING
        ).forEach {
            assertFalse(it.isDegraded)
            assertTrue(HdrRules.stateLabel(it).isNotBlank())
        }
        assertEquals("HDR 输出", HdrRules.stateLabel(HdrState.ENABLED))
        assertEquals("HDR 待命", HdrRules.stateLabel(HdrState.PENDING))
    }

    @Test
    fun `HDR 容器扩展名本身不误标`() {
        assertEquals(HdrKind.NONE, HdrRules.fromName("普通照片.heic"))
        assertEquals(HdrKind.NONE, HdrRules.fromName("普通照片.avif"))
    }

    @Test
    fun `四项能力齐备才算 HDR 已启用`() {
        assertEquals(
            HdrState.ENABLED,
            HdrRules.resolveState(HdrKind.HDR10, true, true, true)
        )
    }

    @Test
    fun `任一项不满足落到对应降级原因，优先级按元数据到屏幕到解码器`() {
        assertEquals(
            HdrState.DEGRADED_METADATA,
            HdrRules.resolveState(HdrKind.HDR10, false, false, false)
        )
        assertEquals(
            HdrState.DEGRADED_SCREEN,
            HdrRules.resolveState(HdrKind.HDR10, true, false, false)
        )
        assertEquals(
            HdrState.DEGRADED_DECODER,
            HdrRules.resolveState(HdrKind.HDR10, true, true, false)
        )
    }

    @Test
    fun `非 HDR 与浏览态不误报启用`() {
        assertEquals(
            HdrState.PENDING,
            HdrRules.resolveState(HdrKind.NONE, false, false, false)
        )
        assertEquals(HdrState.PENDING, HdrRules.pendingState(HdrKind.HDR10))
        assertEquals(HdrState.ENABLED, HdrRules.pendingState(HdrKind.NONE))
    }

    @Test
    fun `isDolbyVisionProfile5 准确识别纯 Profile 5`() {
        assertTrue(HdrRules.isDolbyVisionProfile5("dvhe.05.06"))
        assertTrue(HdrRules.isDolbyVisionProfile5("dvh1.05.01"))
        assertFalse(HdrRules.isDolbyVisionProfile5("dvhe.07.06"))
        assertFalse(HdrRules.isDolbyVisionProfile5("dvhe.08.06"))
        assertFalse(HdrRules.isDolbyVisionProfile5("hvc1.2.4.L153.B0"))
        assertFalse(HdrRules.isDolbyVisionProfile5(null))
    }

    @Test
    fun `resolvePlaybackState 覆盖真 HDR、DV 回退、半残补全与色调映射`() {
        val normal = HdrRules.resolvePlaybackState(
            rawKind = HdrKind.HDR10,
            mode = HdrColorMode.AUTO,
            metadataComplete = true,
            metadataPatched = false,
            screenSupportsHdr = true,
            decoderSupportsHdr = true,
            dvFallbackToHevc = false,
            toneMappedToSdr = false
        )
        assertEquals(HdrState.ENABLED, normal.state)
        assertTrue(normal.preferSurfaceView)

        val hdr10Plus = HdrRules.resolvePlaybackState(
            rawKind = HdrKind.HDR10_PLUS,
            mode = HdrColorMode.AUTO,
            metadataComplete = true,
            metadataPatched = false,
            screenSupportsHdr = true,
            decoderSupportsHdr = true,
            dvFallbackToHevc = false,
            toneMappedToSdr = false
        )
        assertEquals(HdrState.DYNAMIC_BASE_HDR, hdr10Plus.state)
        assertTrue(hdr10Plus.preferSurfaceView)
        assertFalse(hdr10Plus.state.isDegraded)

        val dvFallback = HdrRules.resolvePlaybackState(
            rawKind = HdrKind.DOLBY_VISION,
            mode = HdrColorMode.AUTO,
            metadataComplete = true,
            metadataPatched = false,
            screenSupportsHdr = true,
            decoderSupportsHdr = true,
            dvFallbackToHevc = true,
            toneMappedToSdr = false
        )
        assertEquals(HdrKind.DOLBY_VISION, dvFallback.effectiveKind)
        assertEquals(HdrState.DV_FALLBACK_HDR10, dvFallback.state)
        assertTrue(dvFallback.preferSurfaceView)

        val patchedHlg = HdrRules.resolvePlaybackState(
            rawKind = HdrKind.NONE,
            mode = HdrColorMode.FORCE_HLG,
            metadataComplete = false,
            metadataPatched = true,
            screenSupportsHdr = true,
            decoderSupportsHdr = true,
            dvFallbackToHevc = false,
            toneMappedToSdr = false
        )
        assertEquals(HdrKind.HLG, patchedHlg.effectiveKind)
        assertEquals(HdrState.METADATA_PATCHED, patchedHlg.state)
        assertTrue(patchedHlg.preferSurfaceView)

        val sdrMapped = HdrRules.resolvePlaybackState(
            rawKind = HdrKind.HDR10,
            mode = HdrColorMode.TONE_MAP_SDR,
            metadataComplete = true,
            metadataPatched = false,
            screenSupportsHdr = true,
            decoderSupportsHdr = true,
            dvFallbackToHevc = false,
            toneMappedToSdr = true
        )
        assertEquals(HdrState.TONE_MAPPED_SDR, sdrMapped.state)
        assertFalse(sdrMapped.preferSurfaceView)

        val sdrScreenFallback = HdrRules.resolvePlaybackState(
            rawKind = HdrKind.HDR10,
            mode = HdrColorMode.AUTO,
            metadataComplete = true,
            metadataPatched = false,
            screenSupportsHdr = false,
            decoderSupportsHdr = true,
            dvFallbackToHevc = false,
            toneMappedToSdr = true
        )
        assertEquals(HdrState.TONE_MAPPED_SDR, sdrScreenFallback.state)
        assertFalse(sdrScreenFallback.preferSurfaceView)

        val noDecoder = HdrRules.resolvePlaybackState(
            rawKind = HdrKind.DOLBY_VISION,
            mode = HdrColorMode.AUTO,
            metadataComplete = true,
            metadataPatched = false,
            screenSupportsHdr = true,
            decoderSupportsHdr = false,
            dvFallbackToHevc = false,
            toneMappedToSdr = false
        )
        assertEquals(HdrState.DEGRADED_DECODER, noDecoder.state)
        assertFalse(noDecoder.preferSurfaceView)
    }

    @Test
    fun `badgeTone 与 compactStateLabel 保持极简且语义准确`() {
        assertEquals(HdrBadgeTone.ACTIVE, HdrRules.badgeTone(null))
        assertEquals(HdrBadgeTone.ACTIVE, HdrRules.badgeTone(HdrState.ENABLED))
        assertEquals(HdrBadgeTone.ACTIVE, HdrRules.badgeTone(HdrState.DYNAMIC_BASE_HDR))
        assertEquals(HdrBadgeTone.ACTIVE, HdrRules.badgeTone(HdrState.DV_FALLBACK_HDR10))
        assertEquals(HdrBadgeTone.ACTIVE, HdrRules.badgeTone(HdrState.METADATA_PATCHED))
        assertEquals(HdrBadgeTone.MUTED, HdrRules.badgeTone(HdrState.PENDING))
        assertEquals(HdrBadgeTone.MUTED, HdrRules.badgeTone(HdrState.TONE_MAPPED_SDR))
        assertEquals(HdrBadgeTone.DEGRADED, HdrRules.badgeTone(HdrState.DEGRADED_SCREEN))
        assertEquals(HdrBadgeTone.DEGRADED, HdrRules.badgeTone(HdrState.DEGRADED_DECODER))
        assertEquals(HdrBadgeTone.DEGRADED, HdrRules.badgeTone(HdrState.DEGRADED_METADATA))

        assertEquals(null, HdrRules.compactStateLabel(HdrState.ENABLED))
        assertEquals(null, HdrRules.compactStateLabel(HdrState.PENDING))
        assertEquals("基础层", HdrRules.compactStateLabel(HdrState.DYNAMIC_BASE_HDR))
        assertEquals("HDR10 层", HdrRules.compactStateLabel(HdrState.DV_FALLBACK_HDR10))
        assertEquals("已补全", HdrRules.compactStateLabel(HdrState.METADATA_PATCHED))
        assertEquals("SDR", HdrRules.compactStateLabel(HdrState.TONE_MAPPED_SDR))
        assertEquals("降级·屏", HdrRules.compactStateLabel(HdrState.DEGRADED_SCREEN))
        assertEquals("降级·解", HdrRules.compactStateLabel(HdrState.DEGRADED_DECODER))
        assertEquals("降级·缺", HdrRules.compactStateLabel(HdrState.DEGRADED_METADATA))
    }

    @Test
    fun `fromColorTransfer 与 mergeBrowseKind 三层合并逻辑准确`() {
        assertEquals(HdrKind.HDR10, HdrRules.fromColorTransfer(6))
        assertEquals(HdrKind.HLG, HdrRules.fromColorTransfer(7))
        assertEquals(HdrKind.NONE, HdrRules.fromColorTransfer(3))
        assertEquals(HdrKind.NONE, HdrRules.fromColorTransfer(null))

        // 播放实测真值覆盖文件名猜测
        assertEquals(
            HdrKind.DOLBY_VISION,
            HdrRules.mergeBrowseKind(HdrKind.NONE, HdrKind.DOLBY_VISION, fromPlayback = true)
        )
        assertEquals(
            HdrKind.NONE,
            HdrRules.mergeBrowseKind(HdrKind.HDR10, HdrKind.NONE, fromPlayback = true)
        )
        // 抽帧发现 PQ 但文件名已有更细分的杜比视界/HDR10+ 时保留细分标签
        assertEquals(
            HdrKind.DOLBY_VISION,
            HdrRules.mergeBrowseKind(HdrKind.DOLBY_VISION, HdrKind.HDR10, fromPlayback = false)
        )
        assertEquals(
            HdrKind.HDR10_PLUS,
            HdrRules.mergeBrowseKind(HdrKind.HDR10_PLUS, HdrKind.HDR10, fromPlayback = false)
        )
        // 无关键字文件名靠抽帧发现真实 HDR10
        assertEquals(
            HdrKind.HDR10,
            HdrRules.mergeBrowseKind(HdrKind.NONE, HdrKind.HDR10, fromPlayback = false)
        )
        // 短标签适配小网格
        assertEquals("DV", HdrRules.microBadge(HdrKind.DOLBY_VISION))
        assertEquals("HDR10+", HdrRules.microBadge(HdrKind.HDR10_PLUS))
        assertEquals("HLG", HdrRules.microBadge(HdrKind.HLG))
    }
}
