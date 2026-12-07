package com.paipiange.mobiledance.util

import android.icu.text.Transliterator
import java.text.Normalizer

/**
 * 中文标签的拼音检索索引：用系统 ICU Han-Latin 转写（minSdk 29 起内置），
 * 去声调后得到全拼与首字母串，供抽屉搜索匹配（如 "taobao"/"tb" 命中「淘宝」）。
 */
object PinyinIndex {

    private val hanLatin by lazy { Transliterator.getInstance("Han-Latin") }
    private val cache = HashMap<String, Entry>()

    data class Entry(val pinyin: String, val initials: String)

    fun forLabel(label: String): Entry = cache.getOrPut(label) { build(label) }

    private fun build(label: String): Entry {
        val words = ArrayList<String>()
        // 按「连续汉字 / 非汉字」分段：汉字段整体转写（多音字按上下文取音），其余保留字母
        for (run in Regex("\\p{sc=Han}+|[^\\p{sc=Han}]+").findAll(label)) {
            val seg = run.value
            val conv = if (seg.first().code in 0x4E00..0x9FFF) hanLatin.transliterate(seg) else seg
            for (w in stripTones(conv).split(Regex("\\s+"))) {
                val letters = w.lowercase().filter { it in 'a'..'z' }
                if (letters.isNotEmpty()) words.add(letters)
            }
        }
        return Entry(words.joinToString(""), words.map { it.first() }.joinToString(""))
    }

    /** NFD 分解后去掉声调组合符，保留空格以便切分音节；ü 按拼音输入惯例转成 v。 */
    private fun stripTones(s: String): String {
        val nfd = Normalizer.normalize(s, Normalizer.Form.NFD)
        val sb = StringBuilder(nfd.length)
        var i = 0
        while (i < nfd.length) {
            val c = nfd[i]
            if ((c == 'u' || c == 'U') && i + 1 < nfd.length && nfd[i + 1] == '\u0308') {
                sb.append(if (c == 'u') 'v' else 'V')
                i += 2
                continue
            }
            if (Character.getType(c) != Character.NON_SPACING_MARK.toInt()) sb.append(c)
            i++
        }
        return sb.toString()
    }
}
