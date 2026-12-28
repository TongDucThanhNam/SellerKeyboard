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
        if (!word.letters.startsWith(letters)) return false
        if (tone != null && tone != word.tone) return false
        return shapes.indices.all { shapes[it] == letters[it] || shapes[it] == word.shapes[it] }
    }

    companion object {
        fun of(word: String): WordKey {
            val lower = word.lowercase(Locale.ROOT)
            if (lower.all { it.code < 0x80 }) return WordKey(lower, lower, null)
            val letters = StringBuilder()
            val shapes = StringBuilder()
            var tone: Char? = null
            Normalizer.normalize(lower, Normalizer.Form.NFD).forEach { char ->
                when (char) {
                    GRAVE, ACUTE, TILDE, HOOK, DOT_BELOW -> tone = char
                    // Horn, breve and circumflex: a different letter shape, not a different letter.
                    HORN, BREVE, CIRCUMFLEX -> if (shapes.isNotEmpty()) shapes[shapes.lastIndex] = char
                    'đ' -> {
                        letters.append('d')
                        shapes.append('đ')
                    }
                    else -> {
                        letters.append(char)
                        shapes.append(char)
                    }
                }
            }
            return WordKey(letters.toString(), shapes.toString(), tone)
        }

        private const val GRAVE = '\u0300'
        private const val ACUTE = '\u0301'
        private const val CIRCUMFLEX = '\u0302'
        private const val TILDE = '\u0303'
        private const val BREVE = '\u0306'
        private const val HOOK = '\u0309'
        private const val HORN = '\u031B'
        private const val DOT_BELOW = '\u0323'
    }
}
