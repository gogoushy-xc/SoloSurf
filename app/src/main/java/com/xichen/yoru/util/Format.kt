package com.xichen.yoru.util

import java.util.Locale

object Format {
    /** 小于一小时 mm:ss，否则 h:mm:ss。 */
    fun duration(ms: Long): String {
        val total = (ms.coerceAtLeast(0L) / 1000L)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    /** 目录/空条目要显示成空白，用这个；需要"至少说个数字"的场合用 [sizeOrZero]。 */
    fun size(bytes: Long): String {
        if (bytes <= 0L) return ""
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024.0 && unit < units.lastIndex) {
            value /= 1024.0
            unit++
        }
        return if (unit == 0) {
            "${bytes} B"
        } else {
            String.format(Locale.US, "%.1f %s", value, units[unit])
        }
    }

    /** 缓存占用这类"必须看得见数字"的场景：0 也写出来，别留成空白。 */
    fun sizeOrZero(bytes: Long): String = if (bytes <= 0L) "0 B" else size(bytes)

    fun percent(value: Int): String = "$value%"

    /**
     * 字幕延迟的读法：正数=字幕晚出，负数=提前。
     * 步进是 500ms，所以小数最多一位。
     */
    fun subtitleOffset(ms: Int): String = when {
        ms == 0 -> "0 秒"
        ms % 1000 == 0 -> "${if (ms > 0) "+" else ""}${ms / 1000} 秒"
        else -> String.format(Locale.US, "%s%.1f 秒", if (ms > 0) "+" else "", ms / 1000.0)
    }
}
