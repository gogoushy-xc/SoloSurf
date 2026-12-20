package com.xichen.yoru.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CacheKeysTest {

    @Test
    fun `同一内容同一尺寸得到同一文件名`() {
        val a = CacheKeys.thumbnailName("yoru-smb://c1/movie/a.mp4", 1_000_000L, 240)
        val b = CacheKeys.thumbnailName("yoru-smb://c1/movie/a.mp4", 1_000_000L, 240)
        assertEquals(a, b)
        assertEquals(40, a.length)
    }

    @Test
    fun `尺寸或内容变化都要重新生成`() {
        val base = CacheKeys.thumbnailName("yoru-smb://c1/movie/a.mp4", 1_000_000L, 240)
        val bigger = CacheKeys.thumbnailName("yoru-smb://c1/movie/a.mp4", 1_000_000L, 480)
        val replaced = CacheKeys.thumbnailName("yoru-smb://c1/movie/a.mp4", 2_000_000L, 240)
        val other = CacheKeys.thumbnailName("yoru-smb://c1/movie/b.mp4", 1_000_000L, 240)
        assertNotEquals(base, bigger)
        assertNotEquals(base, replaced)
        assertNotEquals(base, other)
    }

    @Test
    fun `sha1 输出小写十六进制`() {
        // 已知向量：SHA-1("abc")
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", CacheKeys.sha1("abc"))
        assertEquals(40, CacheKeys.sha1("").length)
    }
}
