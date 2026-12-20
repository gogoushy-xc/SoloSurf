package com.xichen.yoru.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackErrorsTest {

    private fun error(code: Int, cause: Throwable? = null) =
        PlaybackException("boom", cause, code)

    @Test
    fun `解码器缺失被识别为解码问题`() {
        assertTrue(isDecoderFailure(error(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)))
        assertTrue(isDecoderFailure(error(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)))
        assertTrue(isDecoderFailure(error(PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED)))
        assertFalse(isDecoderFailure(error(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)))
    }

    @Test
    fun `解码错误文案点名常见缺失编码`() {
        val text = describePlaybackError(
            error(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED),
            "broadcast.ts"
        )
        assertTrue(text, text.contains("解码器"))
        assertTrue(text, text.contains("broadcast.ts"))
        assertTrue(text, text.contains("MPEG-2") || text.contains("DTS"))
    }

    @Test
    fun `封装不认时提示容器问题`() {
        val text = describePlaybackError(
            error(PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED),
            "clip.flv"
        )
        assertTrue(text, text.contains("封装格式"))
    }

    @Test
    fun `底层抛出未识别格式时同样归到封装问题`() {
        // 生产代码按 simpleName 匹配这个类名；单测里用同名替身即可覆盖该分支
        // （真实类构造需要 Android Uri，JVM 单测拿不到）。
        val cause = UnrecognizedInputFormatException("nope")
        val text = describePlaybackError(
            error(PlaybackException.ERROR_CODE_IO_UNSPECIFIED, cause),
            "broken.ts"
        )
        assertTrue(text, text.contains("封装格式"))
    }

    @Test
    fun `读取类错误统一说 NAS 连接`() {
        listOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
            PlaybackException.ERROR_CODE_TIMEOUT
        ).forEach { code ->
            val text = describePlaybackError(error(code), "a.mp4")
            assertTrue("$code", text.contains("NAS") || text.contains("权限"))
        }
    }

    @Test
    fun `未知错误回退到原始信息`() {
        val e = PlaybackException("播放器内部错误", null, PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW)
        assertEquals("播放器内部错误", describePlaybackError(e, "a.mp4"))
    }
}

private class UnrecognizedInputFormatException(message: String) : Exception(message)
