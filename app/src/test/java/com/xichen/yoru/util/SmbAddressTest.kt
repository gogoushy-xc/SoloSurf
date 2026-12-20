package com.xichen.yoru.util

import org.junit.Assert.assertEquals
import org.junit.Test

class SmbAddressTest {

    @Test
    fun `普通 ip 与端口原样保留`() {
        assertEquals("192.0.2.10", SmbAddress.normalize("192.0.2.10"))
        assertEquals("192.0.2.10:4455", SmbAddress.normalize(" 192.0.2.10:4455 "))
    }

    @Test
    fun `去掉 smb 前缀目录与账号信息`() {
        assertEquals("192.0.2.10", SmbAddress.normalize("smb://192.0.2.10/share/"))
        assertEquals("192.0.2.10", SmbAddress.normalize("SMB://user@192.0.2.10/share"))
        assertEquals("nas.local:445", SmbAddress.normalize("smb://user:pw@nas.local:445/movie"))
    }

    @Test
    fun `斜杠开头的地址不会被截成空串`() {
        // 用户常从资源管理器复制 \\HOST\share，旧实现会先按 '/' 切一刀得到空串。
        assertEquals("192.0.2.10", SmbAddress.normalize("//192.0.2.10"))
        assertEquals("192.0.2.10", SmbAddress.normalize("""\\\\192.0.2.10\\share"""))
    }

    @Test
    fun `全角标点与空格归一`() {
        assertEquals("192.0.2.10", SmbAddress.normalize("192。0。2。10"))
        assertEquals("nas.local", SmbAddress.normalize("nas。local"))
        assertEquals("192.0.2.10:445", SmbAddress.normalize("192.0.2.10：445"))
        assertEquals("nas.local", SmbAddress.normalize("　nas.local　"))
        assertEquals("nas.local", SmbAddress.normalize("nas. local"))
    }

    @Test
    fun `结尾冒号不残留`() {
        assertEquals("nas.local", SmbAddress.normalize("nas.local:"))
    }

    @Test
    fun `host 与 port 拆分`() {
        assertEquals("192.0.2.10", SmbAddress.hostPart("192.0.2.10:445"))
        assertEquals("192.0.2.10", SmbAddress.hostPart("192.0.2.10"))
        assertEquals(445, SmbAddress.port("192.0.2.10:445"))
        assertEquals(null, SmbAddress.port("192.0.2.10"))
        assertEquals(null, SmbAddress.port("192.0.2.10:abc"))
    }
}
