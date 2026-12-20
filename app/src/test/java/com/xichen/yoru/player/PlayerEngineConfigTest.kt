package com.xichen.yoru.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerEngineConfigTest {

    @Test
    fun fastStartAndBackBufferConfigMatchesContract() {
        assertEquals(20_000, PlayerBufferConfig.MIN_BUFFER_MS)
        assertEquals(90_000, PlayerBufferConfig.MAX_BUFFER_MS)
        assertEquals(500, PlayerBufferConfig.BUFFER_FOR_PLAYBACK_MS)
        assertEquals(1_000, PlayerBufferConfig.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
        assertEquals(10_000, PlayerBufferConfig.BACK_BUFFER_DURATION_MS)
        assertTrue(PlayerBufferConfig.RETAIN_BACK_BUFFER_FROM_KEYFRAME)
        assertTrue(PlayerBufferConfig.MIN_BUFFER_MS >= PlayerBufferConfig.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
        assertTrue(PlayerBufferConfig.MAX_BUFFER_MS >= PlayerBufferConfig.MIN_BUFFER_MS)
    }
}
