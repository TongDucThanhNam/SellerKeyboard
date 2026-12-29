package com.terasumi.sellerkeyboard.ime

/**
 * The places a drag can take the cursor to, from left to right, and the one it starts from. It is
 * read once, when the drag begins, so that following the finger needs no answer from the app.
 */
internal class CursorTrack(val stops: List<Int>, val origin: Int) {
    val start: Int get() = stops[origin]

    companion object {
        /**
         * One stop per visible character, so that a drag never ends inside an emoji. Where the app
         * does not show its text there is one per position, as far as [reach].
         */
        fun ofCharacters(before: CharSequence?, after: CharSequence?, cursor: Int, reach: Int): CursorTrack {
            val left = if (before == null || (before.isEmpty() && cursor > 0)) {
                (cursor - minOf(cursor, reach)..cursor).toList()
            } else {
                val text = before.withoutHalfCharacter()
                boundaries(text).map { cursor - text.length + it }.filter { it >= 0 }
            }
            val right = if (after == null) {
                (cursor..cursor + reach).toList()
            } else {
                boundaries(after).map { cursor + it }
            }
            return CursorTrack(left + right.drop(1), origin = left.lastIndex)
        }

        /** The beginnings of the words in front of the cursor. */
        fun ofWords(before: CharSequence, cursor: Int): CursorTrack {
            val text = before.withoutHalfCharacter()
            val stops = ArrayDeque(listOf(cursor))
            var end = text.length
            while (end > 0) {
                end = previousWordStart(text, end)
                stops.addFirst((cursor - text.length + end).coerceAtLeast(0))
            }
            return CursorTrack(stops, origin = stops.lastIndex)
        }

        /** Where the last word before [end] begins; the spaces behind a word belong to it. */
        fun previousWordStart(text: CharSequence, end: Int = text.length): Int {
            var start = end
            while (start > 0 && text[start - 1].isWhitespace()) start--
            while (start > 0 && !text[start - 1].isWhitespace()) start--
            return start
        }

        /** Text of a limited length may begin with the second half of an emoji. */
        fun CharSequence.withoutHalfCharacter(): CharSequence =
            if (isNotEmpty() && Character.isLowSurrogate(this[0])) subSequence(1, length) else this

        /** From the first character boundary to the end of [text]. */
        private fun boundaries(text: CharSequence): List<Int> {
            val found = ArrayDeque(listOf(text.length))
            while (found.first() > 0) {
                val end = found.first()
                val tail = text.subSequence((end - LONGEST_CHARACTER).coerceAtLeast(0), end)
                found.addFirst(end - GraphemeDeletion.previousClusterUtf16Length(tail))
            }
            return found
        }

        /** Longer than any emoji. */
        private const val LONGEST_CHARACTER = 32
    }
}
