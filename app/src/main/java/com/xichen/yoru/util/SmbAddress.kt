package com.xichen.yoru.util

/**
 * 连接 NAS 时对地址做规整：
 * 去空白、全角标点转半角、去 smb:// 前缀、只保留 host[:port]、去掉 @ 前的账号信息。
 */
object SmbAddress {
    fun normalize(raw: String): String {
        var value = raw.trim()
            .replace('。', '.')
            .replace('：', ':')
            .replace('／', '/')
            .replace(" ", "")
            .replace("\u3000", "")
        if (value.startsWith("smb://", ignoreCase = true)) {
            value = value.substring(6)
        }
        // Windows 风格 \\HOST\share 与 //host/share 也要先剥掉前导分隔符，
        // 否则 substringBefore('/') 会把整个地址截成空串。
        value = value.replace('\\', '/').trimStart('/')
        value = value.substringBefore('/')
        value = value.substringAfterLast('@')
        return value.trimEnd(':')
    }

    fun hostPart(hostWithPort: String): String {
        if (hostWithPort.startsWith("[")) {
            val end = hostWithPort.indexOf(']')
            if (end > 0) return hostWithPort.substring(1, end)
        }
        // 裸 IPv6（含多个冒号）原样保留，不按冒号截断。
        if (hostWithPort.count { it == ':' } > 1) return hostWithPort
        return hostWithPort.substringBefore(':')
    }

    fun port(hostWithPort: String): Int? {
        val raw = if (hostWithPort.startsWith("[")) {
            val end = hostWithPort.indexOf(']')
            if (end > 0 && end + 1 < hostWithPort.length && hostWithPort[end + 1] == ':') {
                hostWithPort.substring(end + 2)
            } else ""
        } else if (hostWithPort.count { it == ':' } == 1) {
            hostWithPort.substringAfter(':', "")
        } else ""
        return raw.toIntOrNull()?.takeIf { it in 1..65535 }
    }
}
