package com.terasumi.sellerkeyboard.suggestion

import com.terasumi.sellerkeyboard.vietnamese.KnownWords

/** A word that [typed][EnglishWords.search] may have been meant to be. */
internal class EnglishMatch(
    val text: String,
    /** How badly the typed letters are misspelt; 10 is one wrong letter, 0 is no mistake. */
    val cost: Int,
    /** How many letters are still to be typed. */
    val missingLetters: Int,
    val score: Int
)

/**
 * The English words the keyboard knows, found by what they start with even when that is misspelt.
 *
 * [text] has one word and its frequency per line, in alphabetical order of their letters. The
 * search compares the typed letters with one word after the other, but words that begin alike share
 * the work: what is known about "recom" holds for every word that follows it, or rules them all
 * out at once. Read-only after construction, so any thread may use it.
 */
internal class EnglishWords(private val text: ByteArray) : KnownWords {
    val size: Int = text.count { it == NEWLINE }

    private val textStart = IntArray(size)
    private val letterStart = IntArray(size + 1)

    /** The letters of all words, a = 0, without the apostrophes and capitals of [text]. */
    private val letters: ByteArray
    private val frequency = ByteArray(size)

    /** How many letters a word has in common with the one before it. */
    private val shared = ByteArray(size)

    /** The next word that has less in common with its predecessor than this one. */
    private val nextBranch = IntArray(size)

    init {
        val found = ByteArray(text.size)
        var position = 0
        var used = 0
        for (word in 0 until size) {
            textStart[word] = position
            letterStart[word] = used
            while (text[position] != SPACE) {
                val letter = (text[position++].toInt() or LOWERCASE_BIT) - 'a'.code
                if (letter in 0 until ALPHABET) found[used++] = letter.toByte()
            }
            position++
            var number = 0
            while (text[position] != NEWLINE) number = number * 10 + (text[position++] - '0'.code)
            position++
            frequency[word] = number.toByte()
            if (word > 0) shared[word] = commonLetters(found, letterStart[word - 1], letterStart[word], used).toByte()
        }
        letterStart[size] = used
        letters = found.copyOf(used)
        for (word in size - 1 downTo 0) {
            var next = word + 1
            while (next < size && shared[next] >= shared[word]) next = nextBranch[next]
            nextBranch[word] = next
        }
    }

    private fun commonLetters(source: ByteArray, first: Int, second: Int, end: Int): Int {
        val limit = minOf(second - first, end - second)
        var count = 0
        while (count < limit && source[first + count] == source[second + count]) count++
        return count
    }

    /** How common [word] is, from 1 to 255, or 0 when it is unknown. Ten more is four times as common. */
    override fun frequencyOf(word: String): Int {
        val typed = lettersOf(word) ?: return 0
        var index = firstFrom(typed)
        var best = 0
        while (index < size && lengthOf(index) == typed.size && startsWith(index, typed)) {
            best = maxOf(best, frequencyAt(index))
            index++
        }
        return best
    }

    override fun bestFrequencyStartingWith(prefix: String): Int {
        val typed = lettersOf(prefix) ?: return 0
        var index = firstFrom(typed)
        var best = 0
        while (index < size && startsWith(index, typed)) best = maxOf(best, frequencyAt(index++))
        return best
    }

    /**
     * The words that [typed] most likely stands for, the best first. It may be the beginning of
     * a word, and unless [allowsMistakes] is false it may be misspelt.
     */
    fun search(typed: String, maxResults: Int, allowsMistakes: Boolean = true): List<EnglishMatch> {
        val keys = lettersOf(typed)?.takeIf { it.size <= MAX_TYPED && maxResults > 0 } ?: return emptyList()
        return Search(keys, if (allowsMistakes) mostMistakes(keys.size) else 0, maxResults).run()
    }

    /** Short words have too many neighbours to guess at. */
    private fun mostMistakes(length: Int): Int = when {
        length < 4 -> 0
        length < 6 -> 10
        length < 9 -> 18
        else -> 26
    }

    private fun lettersOf(word: String): ByteArray? {
        if (word.isEmpty()) return null
        return ByteArray(word.length) { index ->
            val letter = (word[index].code or LOWERCASE_BIT) - 'a'.code
            if (letter !in 0 until ALPHABET) return null
            letter.toByte()
        }
    }

    /** Index of the first word that is [typed] or comes after it in the alphabet. */
    private fun firstFrom(typed: ByteArray): Int {
        var low = 0
        var high = size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (compare(middle, typed) < 0) low = middle + 1 else high = middle
        }
        return low
    }

    private fun compare(word: Int, typed: ByteArray): Int {
        val start = letterStart[word]
        val length = lengthOf(word)
        for (index in 0 until minOf(length, typed.size)) {
            val difference = letters[start + index] - typed[index]
            if (difference != 0) return difference
        }
        return length - typed.size
    }

    private fun startsWith(word: Int, typed: ByteArray): Boolean =
        lengthOf(word) >= typed.size && typed.indices.all { letters[letterStart[word] + it] == typed[it] }

    private fun lengthOf(word: Int): Int = letterStart[word + 1] - letterStart[word]

    private fun frequencyAt(word: Int): Int = frequency[word].toInt() and 0xFF

    private fun textAt(word: Int): String {
        val start = textStart[word]
        var end = start
        while (text[end] != SPACE) end++
        return String(text, start, end - start, Charsets.US_ASCII)
    }

    /**
     * Weighted edit distance between [typed] and the beginnings of the words. Row d of the table
     * belongs to the first d letters of a word, column i to the first i typed letters; only the
     * columns from [low] to [high] of a row are within [limit].
     */
    private inner class Search(
        private val typed: ByteArray,
        private val limit: Int,
        private val maxResults: Int
    ) {
        private val columns = typed.size + 1
        private val table = IntArray((MAX_WORD + 1) * columns)
        private val low = IntArray(MAX_WORD + 1)
        private val high = IntArray(MAX_WORD + 1)

        /** The lowest cost in each row. */
        private val least = IntArray(MAX_WORD + 1)
        private val extra = IntArray(typed.size) { SpellingMistakes.extra(typed, it) }

        /** The best reading of all typed letters as the first letters of a word, up to each depth. */
        private val reading = IntArray(MAX_WORD + 1)
        private val readingDepth = IntArray(MAX_WORD + 1)

        private val found = ArrayList<Hit>(maxResults + 1)

        fun run(): List<EnglishMatch> {
            startTable()
            var word = 0
            var known = 0
            while (word < size) {
                val length = lengthOf(word)
                if (length > MAX_WORD) {
                    known = minOf(known, shared[word].toInt())
                    word++
                    continue
                }
                var depth = minOf(known, shared[word].toInt())
                var isOver = false
                while (depth < length && !isOver) {
                    extend(letterStart[word], depth)
                    depth++
                    isOver = isExhausted(depth)
                }
                known = depth
                if (!isOver) {
                    offer(word, depth, length)
                    word++
                } else if (reading[depth] == UNREADABLE) {
                    word++
                    while (word < size && shared[word] >= depth) word = nextBranch[word]
                } else {
                    // Further letters change nothing but the length.
                    do {
                        offer(word, depth, lengthOf(word))
                        word++
                    } while (word < size && shared[word] >= depth)
                }
            }
            return found.map { EnglishMatch(textAt(it.word), it.cost, it.missingLetters, it.score) }
        }

        private fun startTable() {
            for (column in 1 until columns) {
                table[column] = table[column - 1] + extra[column - 1]
            }
            high[0] = (0 until columns).last { table[it] <= limit }
            reading[0] = UNREADABLE
        }

        /** Works out row [depth] + 1 from the one above. */
        private fun extend(wordStart: Int, depth: Int) {
            val above = depth * columns
            val row = above + columns
            val from = low[depth]
            val to = high[depth]
            val missing = SpellingMistakes.missing(letters, wordStart, depth)
            val meant = letters[wordStart + depth]
            val meantBefore = if (depth > 0) letters[wordStart + depth - 1] else NO_LETTER
            var lowest = columns
            var highest = -1
            var cheapest = TOO_MUCH
            val start = if (depth > 0) minOf(from, low[depth - 1] + 2) else from
            var column = start
            while (column < columns) {
                var cost = if (column in from..to) table[above + column] + missing else TOO_MUCH
                if (column - 1 in from..to) {
                    val isFirst = column == 1 && depth == 0
                    val wrong = SpellingMistakes.wrong(typed[column - 1], meant, isFirst)
                    cost = minOf(cost, table[above + column - 1] + wrong)
                }
                if (column > start) {
                    cost = minOf(cost, table[row + column - 1] + extra[column - 1])
                }
                if (column > 1 && typed[column - 1] == meantBefore && typed[column - 2] == meant &&
                    meant != meantBefore && column - 2 in low[depth - 1]..high[depth - 1]
                ) {
                    cost = minOf(cost, table[above - columns + column - 2] + SpellingMistakes.SWAPPED)
                }
                table[row + column] = cost
                if (cost <= limit) {
                    if (lowest == columns) lowest = column
                    highest = column
                    cheapest = minOf(cheapest, cost)
                } else if (column > maxOf(to, if (depth > 0) high[depth - 1] + 1 else 0) + 1) {
                    break
                }
                column++
            }
            low[depth + 1] = lowest
            high[depth + 1] = highest
            least[depth + 1] = cheapest

            reading[depth + 1] = reading[depth]
            readingDepth[depth + 1] = readingDepth[depth]
            if (highest == typed.size) {
                val value = (depth + 1) * PER_MISSING_LETTER - table[row + typed.size] * PER_COST
                if (value > reading[depth]) {
                    reading[depth + 1] = value
                    readingDepth[depth + 1] = depth + 1
                }
            }
        }

        /** True when no further letter can bring a new reading of the typed ones. */
        private fun isExhausted(depth: Int): Boolean =
            high[depth] < 0 && least[depth - 1] + SpellingMistakes.SWAPPED > limit

        private fun offer(word: Int, depth: Int, length: Int) {
            val isWholeReadable = depth == length && high[depth] == typed.size
            val whole = if (isWholeReadable) {
                length * PER_MISSING_LETTER - table[depth * columns + typed.size] * PER_COST + FINISHED
            } else {
                UNREADABLE
            }
            val best = maxOf(reading[depth], whole)
            if (best == UNREADABLE) return
            val score = frequencyAt(word) + best - length * PER_MISSING_LETTER
            if (found.size == maxResults && score <= found.last().score) return
            val usedDepth = if (whole >= reading[depth]) length else readingDepth[depth]
            val cost = table[usedDepth * columns + typed.size]
            val hit = Hit(word, cost, length - usedDepth, score)
            found.add(found.indexOfFirst { it.score < score }.let { if (it < 0) found.size else it }, hit)
            if (found.size > maxResults) found.removeAt(found.lastIndex)
        }
    }

    private class Hit(val word: Int, val cost: Int, val missingLetters: Int, val score: Int)

    private companion object {
        const val ALPHABET = 26
        const val LOWERCASE_BIT = 0x20
        const val SPACE = ' '.code.toByte()
        const val NEWLINE = '\n'.code.toByte()
        const val NO_LETTER: Byte = -1

        const val MAX_TYPED = 24
        const val MAX_WORD = 24
        const val TOO_MUCH = 10_000
        const val UNREADABLE = -1_000_000

        // Measured with lists of real misspellings, in units of the word frequency.
        const val PER_COST = 7
        const val PER_MISSING_LETTER = 5
        const val FINISHED = 20
    }
}
