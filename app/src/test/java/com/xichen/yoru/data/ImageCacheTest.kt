package com.xichen.yoru.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 文件头解不出宽高就说明不是完整图片，阅读器该走失败态而不是留一页黑。 */
class ImageCacheTest {

    @Test
    fun `正常图片的宽高通过校验`() {
        assertTrue(decodableBounds(1920, 1080))
        assertTrue(decodableBounds(1, 1))
    }

    @Test
    fun `截断或非图片文件拿不到宽高直接拒绝`() {
        assertFalse(decodableBounds(-1, -1))
        assertFalse(decodableBounds(0, 1080))
        assertFalse(decodableBounds(1920, 0))
    }
}
