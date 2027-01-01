package com.terasumi.sellerkeyboard.seller

import java.text.Normalizer
import java.util.Locale

object SellerSearchNormalizer {
    private const val LATIN_EXT_START = 0x00C0
    private const val LATIN_EXT_END = 0x01B0
    private const val LATIN_EXT_SIZE = LATIN_EXT_END - LATIN_EXT_START + 1

    private const val VIET_EXT_START = 0x1EA0
    private const val VIET_EXT_END = 0x1EF9
    private const val VIET_EXT_SIZE = VIET_EXT_END - VIET_EXT_START + 1

    private val latinExtBase = CharArray(LATIN_EXT_SIZE)
    private val vietExtBase = CharArray(VIET_EXT_SIZE)

    init {
        fillBaseTable(LATIN_EXT_START, LATIN_EXT_END, latinExtBase)
        fillBaseTable(VIET_EXT_START, VIET_EXT_END, vietExtBase)
    }

    private fun fillBaseTable(start: Int, end: Int, out: CharArray) {
        for (code in start..end) {
            val idx = code - start
            val lower = code.toChar().toString().lowercase(Locale.ROOT)
            if (lower == "\u0111") {
                out[idx] = 'd'
                continue
            }
            val nfd = Normalizer.normalize(lower, Normalizer.Form.NFD)
            var base = '\u0000'
            var multi = false
            for (i in 0 until nfd.length) {
                val c = nfd[i]
                if (!isMark(c)) {
                    if (base != '\u0000') {
                        multi = true
                        break
                    }
                    base = c
                }
            }
            if (!multi) out[idx] = base
        }
    }

    fun normalize(value: String): String {
        val len = value.length
        if (len == 0) return ""
        val sb = StringBuilder(len)
        var pendingSpace = false
        for (i in 0 until len) {
            val c = value[i]
            if (c.isWhitespace()) {
                if (sb.isNotEmpty()) pendingSpace = true
                continue
            }
            val code = c.code
            val mapped = when {
                code < 0x80 -> if (c in 'A'..'Z') (code + 32).toChar() else c
                code in LATIN_EXT_START..LATIN_EXT_END -> latinExtBase[code - LATIN_EXT_START]
                code in VIET_EXT_START..VIET_EXT_END -> vietExtBase[code - VIET_EXT_START]
                else -> '\u0000'
            }
            if (mapped != '\u0000') {
                if (pendingSpace) {
                    sb.append(' ')
                    pendingSpace = false
                }
                sb.append(mapped)
            } else {
                val nfd = Normalizer.normalize(
                    c.toString().lowercase(Locale.ROOT).replace('\u0111', 'd'),
                    Normalizer.Form.NFD
                )
                for (j in 0 until nfd.length) {
                    val nc = nfd[j]
                    if (!isMark(nc)) {
                        if (pendingSpace) {
                            sb.append(' ')
                            pendingSpace = false
                        }
                        sb.append(nc)
                    }
                }
            }
        }
        return sb.toString()
    }

    fun matches(template: SellerReplyTemplate, query: String): Boolean =
        matchesNormalized(template, normalize(query))

    fun matchesNormalized(template: SellerReplyTemplate, needle: String): Boolean {
        if (needle.isEmpty()) return true
        val shortcut = template.shortcut
        if (shortcut != null && needle in normalize(shortcut)) return true
        if (needle in normalize(template.title)) return true
        if (needle in normalize(template.category)) return true
        val tags = template.tags
        if (tags.isNotEmpty()) {
            for (i in tags.indices) {
                if (needle in normalize(tags[i])) return true
            }
            if (tags.size > 1 && ' ' in needle && needle in normalize(tags.joinToString(" "))) {
                return true
            }
        }
        return needle in normalize(template.body)
    }

    private fun isMark(c: Char): Boolean {
        val type = Character.getType(c)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }
}
