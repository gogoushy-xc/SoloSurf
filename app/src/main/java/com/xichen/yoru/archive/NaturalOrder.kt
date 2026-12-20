package com.xichen.yoru.archive

/**
 * 漫画页序的自然排序纯函数（契约见 docs/05 §1.3）。
 *
 * 规则：
 * - 数字段按数值比较（001 与 1 等价，2 排在 12 之前）；
 * - 其余字符逐字比较，大小写不敏感；
 * - 扩展名不参与比较（001.jpg 与 001.png 视为同序）。
 *
 * 与 util/NaturalSort 的区别：后者面向浏览器列表（保留扩展名、目录优先、前导零更少者优先），
 * 这里只服务于漫画页序，刻意去掉扩展名干扰，独立可测、无 Android 依赖。
 */
object NaturalOrder : Comparator<String> {

    override fun compare(a: String, b: String): Int = compareCore(withoutExtension(a), withoutExtension(b))

    /** 去掉最后一个扩展名段；点名在首位（隐藏文件）或无点时保留原名。 */
    private fun withoutExtension(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) else name
    }

    private fun compareCore(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var i2 = i
                var j2 = j
                while (i2 < a.length && a[i2].isDigit()) i2++
                while (j2 < b.length && b[j2].isDigit()) j2++
                val ta = a.substring(i, i2).trimStart('0').ifEmpty { "0" }
                val tb = b.substring(j, j2).trimStart('0').ifEmpty { "0" }
                // 数值比较：先比有效位数，再按字典序（等价于数值大小，避免溢出）。
                if (ta.length != tb.length) return ta.length - tb.length
                val numeric = ta.compareTo(tb)
                if (numeric != 0) return numeric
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

/** 便捷扩展：按漫画页序自然排序。 */
fun List<String>.naturalPageOrder(): List<String> = sortedWith(NaturalOrder)