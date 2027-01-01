package com.terasumi.sellerkeyboard.vietnamese

import java.text.Normalizer
import java.util.Locale

/**
 * A word taken apart for matching: "giảm" is the letters "giam", the same letters with their
 * shape marks, and the tone "hỏi". Typed text may leave marks out, but the marks it does have
 * must match, so "gia" finds "giá" and "giao" while "giá" does not find "giao".
 */
internal class WordKey private constructor(
    val letters: String,
    private val shapes: String,
    private val tone: Char?
) {
    fun isPrefixOf(word: WordKey): Boolean {
        val len = letters.length
        if (len > word.letters.length) return false
        if (!word.letters.startsWith(letters)) return false
        if (tone != null && tone != word.tone) return false
        for (i in 0 until len) {
            val s = shapes[i]
            if (s != letters[i] && s != word.shapes[i]) return false
        }
        return true
    }

    companion object {
        private const val GRAVE = '\u0300'
        private const val ACUTE = '\u0301'
        private const val CIRCUMFLEX = '\u0302'
        private const val TILDE = '\u0303'
        private const val BREVE = '\u0306'
        private const val HOOK = '\u0309'
        private const val HORN = '\u031B'
        private const val DOT_BELOW = '\u0323'

        private const val LATIN_EXT_START = 0x00C0
        private const val LATIN_EXT_END = 0x01B0
        private const val LATIN_EXT_SIZE = LATIN_EXT_END - LATIN_EXT_START + 1

        private const val VIET_EXT_START = 0x1EA0
        private const val VIET_EXT_END = 0x1EF9
        private const val VIET_EXT_SIZE = VIET_EXT_END - VIET_EXT_START + 1

        private val latinExtLetter = CharArray(LATIN_EXT_SIZE)
        private val latinExtShape = CharArray(LATIN_EXT_SIZE)
        private val latinExtTone = CharArray(LATIN_EXT_SIZE)

        private val vietExtLetter = CharArray(VIET_EXT_SIZE)
        private val vietExtShape = CharArray(VIET_EXT_SIZE)
        private val vietExtTone = CharArray(VIET_EXT_SIZE)

        init {
            fillTable(LATIN_EXT_START, LATIN_EXT_END, latinExtLetter, latinExtShape, latinExtTone)
            fillTable(VIET_EXT_START, VIET_EXT_END, vietExtLetter, vietExtShape, vietExtTone)
        }

        private fun fillTable(
            start: Int,
            end: Int,
            letterOut: CharArray,
            shapeOut: CharArray,
            toneOut: CharArray
        ) {
            for (code in start..end) {
                val idx = code - start
                val lower = code.toChar().toString().lowercase(Locale.ROOT)
                if (lower == "\u0111") {
                    letterOut[idx] = 'd'
                    shapeOut[idx] = '\u0111'
                    toneOut[idx] = '\u0000'
                    continue
                }
                val nfd = Normalizer.normalize(lower, Normalizer.Form.NFD)
                if (nfd.isEmpty()) continue
                var base = '\u0000'
                var shape = '\u0000'
                var tone = '\u0000'
                var multiBase = false
                for (i in 0 until nfd.length) {
                    val c = nfd[i]
                    when (c) {
                        GRAVE, ACUTE, TILDE, HOOK, DOT_BELOW -> tone = c
                        HORN, BREVE, CIRCUMFLEX -> shape = c
                        else -> {
                            if (base != '\u0000') {
                                multiBase = true
                                break
                            }
                            base = c
                            shape = c
                        }
                    }
                }
                if (!multiBase && base != '\u0000') {
                    letterOut[idx] = base
                    shapeOut[idx] = shape
                    toneOut[idx] = tone
                }
            }
        }

        fun of(word: String): WordKey {
            val len = word.length
            var hasNonAscii = false
            var hasUpper = false
            for (i in 0 until len) {
                val c = word[i]
                if (c.code >= 0x80) {
                    hasNonAscii = true
                    break
                }
                if (c in 'A'..'Z') hasUpper = true
            }
            if (!hasNonAscii) {
                val lower = if (hasUpper) word.lowercase(Locale.ROOT) else word
                return WordKey(lower, lower, null)
            }

            val letters = CharArray(len)
            val shapes = CharArray(len)
            var tone: Char? = null
            var fastOk = true
            for (i in 0 until len) {
                val c = word[i]
                val code = c.code
                when {
                    code < 0x80 -> {
                        val lc = if (c in 'A'..'Z') (code + 32).toChar() else c
                        letters[i] = lc
                        shapes[i] = lc
                    }
                    code in LATIN_EXT_START..LATIN_EXT_END -> {
                        val idx = code - LATIN_EXT_START
                        val base = latinExtLetter[idx]
                        if (base == '\u0000') {
                            fastOk = false
                            break
                        }
                        letters[i] = base
                        shapes[i] = latinExtShape[idx]
                        val t = latinExtTone[idx]
                        if (t != '\u0000') tone = t
                    }
                    code in VIET_EXT_START..VIET_EXT_END -> {
                        val idx = code - VIET_EXT_START
                        val base = vietExtLetter[idx]
                        if (base == '\u0000') {
                            fastOk = false
                            break
                        }
                        letters[i] = base
                        shapes[i] = vietExtShape[idx]
                        val t = vietExtTone[idx]
                        if (t != '\u0000') tone = t
                    }
                    else -> {
                        fastOk = false
                        break
                    }
                }
            }
            if (fastOk) {
                return WordKey(String(letters), String(shapes), tone)
            }
            return ofSlow(word)
        }

        private fun ofSlow(word: String): WordKey {
            val lower = word.lowercase(Locale.ROOT)
            val letters = StringBuilder(lower.length)
            val shapes = StringBuilder(lower.length)
            var tone: Char? = null
            val nfd = Normalizer.normalize(lower, Normalizer.Form.NFD)
            for (i in 0 until nfd.length) {
                val char = nfd[i]
                when (char) {
                    GRAVE, ACUTE, TILDE, HOOK, DOT_BELOW -> tone = char
                    HORN, BREVE, CIRCUMFLEX -> if (shapes.isNotEmpty()) shapes[shapes.lastIndex] = char
                    '\u0111' -> {
                        letters.append('d')
                        shapes.append('\u0111')
                    }
                    else -> {
                        letters.append(char)
                        shapes.append(char)
                    }
                }
            }
            return WordKey(letters.toString(), shapes.toString(), tone)
        }
    }
}
