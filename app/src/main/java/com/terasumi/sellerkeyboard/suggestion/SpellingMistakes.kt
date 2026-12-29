package com.terasumi.sellerkeyboard.suggestion

/**
 * What the ways to misspell a word cost: the likelier a mistake, the cheaper it is. A plain wrong
 * letter costs 10. Letters are numbered from a = 0.
 */
internal object SpellingMistakes {
    /** Two neighbouring letters in the wrong order: "recieve". */
    const val SWAPPED = 8

    private const val WRONG = 10
    private const val WRONG_VOWEL = 6
    private const val SOUNDS_ALIKE = 7
    private const val NEIGHBOUR_KEY = 8
    private const val EXTRA = 9
    private const val MISSING = 9
    private const val MISSING_QUIET = 7

    /** One letter instead of two, or two instead of one: "reccomend". */
    private const val DOUBLED = 4

    /** People rarely get the first letter wrong. */
    private const val FIRST_LETTER = 6

    private const val ALPHABET = 26
    private const val VOWELS = "aeiouy"
    private const val QUIET = "aeiouhy"

    private val soundAlikes = listOf(
        "ck", "cs", "cq", "kq", "sz", "sx", "cx", "gj", "iy", "fp", "fv", "vw", "dt", "mn", "bp", "lr"
    )
    private val keyRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    private val isQuiet = BooleanArray(ALPHABET) { 'a' + it in QUIET }
    private val wrongLetters = ByteArray(ALPHABET * ALPHABET) { index ->
        val typed = 'a' + index / ALPHABET
        val meant = 'a' + index % ALPHABET
        when {
            typed == meant -> 0
            typed in VOWELS && meant in VOWELS -> WRONG_VOWEL
            soundAlikes.any { typed in it && meant in it } -> SOUNDS_ALIKE
            areNeighbours(typed, meant) -> NEIGHBOUR_KEY
            else -> WRONG
        }.toByte()
    }

    fun wrong(typed: Byte, meant: Byte, isFirst: Boolean): Int = when {
        typed == meant -> 0
        isFirst -> wrongLetters[typed * ALPHABET + meant] + FIRST_LETTER
        else -> wrongLetters[typed * ALPHABET + meant].toInt()
    }

    /** The letter at [index] of [typed] does not belong in the word. */
    fun extra(typed: ByteArray, index: Int): Int = when {
        index == 0 -> EXTRA + FIRST_LETTER
        typed[index] == typed[index - 1] -> DOUBLED
        else -> EXTRA
    }

    /** The letter at [index] of the word that starts at [start] was left out. */
    fun missing(letters: ByteArray, start: Int, index: Int): Int {
        val meant = letters[start + index]
        return when {
            index == 0 -> MISSING + FIRST_LETTER
            meant == letters[start + index - 1] -> DOUBLED
            isQuiet[meant.toInt()] -> MISSING_QUIET
            else -> MISSING
        }
    }

    private fun areNeighbours(first: Char, second: Char): Boolean {
        val firstRow = keyRows.indexOfFirst { first in it }
        val secondRow = keyRows.indexOfFirst { second in it }
        val distance = keyRows[firstRow].indexOf(first) - keyRows[secondRow].indexOf(second)
        return when (firstRow - secondRow) {
            0 -> distance == 1 || distance == -1
            1 -> distance == 0 || distance == -1
            -1 -> distance == 0 || distance == 1
            else -> false
        }
    }
}
