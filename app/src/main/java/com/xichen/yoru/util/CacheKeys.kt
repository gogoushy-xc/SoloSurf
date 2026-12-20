package com.xichen.yoru.util

import java.security.MessageDigest

/**
 * 缓存文件的命名规则。命名一旦变化，旧缓存全部作废重新生成，所以这里保持纯函数、可单测。
 */
object CacheKeys {

    /**
     * 封面文件名：同一份内容 + 同一目标尺寸才复用。
     * 尺寸变了必须重算，否则小图被放大糊成一团；sizeBytes 变了说明文件已被替换。
     */
    fun thumbnailName(uri: String, sizeBytes: Long, targetPx: Int): String =
        sha1("$uri|$sizeBytes|$targetPx")

    fun sha1(value: String): String =
        MessageDigest.getInstance("SHA-1").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}
