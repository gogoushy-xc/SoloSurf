package com.xichen.yoru.util

/**
 * 目录优先、自然排序：数字段按数值比较，忽略大小写。
 * 12.jpg 排在 2.jpg 之后；1.jpg 排在 01.jpg 之前（同数值时前导零更少者优先）。
 */
object NaturalSort : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            // 只把 ASCII 0-9 当数字段，避免全角数字（如 '１'）与字母形成比较环触发 TimSort 崩溃。
            if (ca in '0'..'9' && cb in '0'..'9') {
                var i2 = i
                var j2 = j
                while (i2 < a.length && a[i2] in '0'..'9') i2++
                while (j2 < b.length && b[j2] in '0'..'9') j2++
                val da = a.substring(i, i2)
                val db = b.substring(j, j2)
                val ta = da.trimStart('0').ifEmpty { "0" }
                val tb = db.trimStart('0').ifEmpty { "0" }
                if (ta.length != tb.length) return ta.length - tb.length
                val cmp = ta.compareTo(tb)
                if (cmp != 0) return cmp
                // 数值相等：前导零更少的排前面（1.jpg 在 01.jpg 前）。
                if (da.length != db.length) return da.length - db.length
                i = i2
                j = j2
                continue
            }
            val la = ca.lowercaseChar()
            val lb = cb.lowercaseChar()
            if (la != lb) return la.compareTo(lb)
            i++
            j++
        }
        return (a.length - i) - (b.length - j)
    }
}

fun List<String>.naturalSorted(): List<String> = sortedWith(NaturalSort)
