package com.terasumi.sellerkeyboard.suggestion

import com.terasumi.sellerkeyboard.vietnamese.VietnameseOrthography
import com.terasumi.sellerkeyboard.vietnamese.WordKey
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

/**
 * Suggestions from a word list on the device.
 *
 * The list is taken apart once, on the worker thread of the first query; after that a key press
 * only compares strings.
 */
class LocalCandidateEngine(
    private val dictionary: Map<String, Int> = SellerLexicon.words,
    private val nextWords: Map<String, List<String>> = SellerLexicon.nextWords,
    private val commonNextWords: List<String> = emptyList(),
    private val personalWords: () -> Set<String> = { emptySet() },
    private val correctionThreshold: Double = 0.72
) : CandidateProvider {
    private class Entry(val word: String, val frequency: Double, val kind: CandidateKind) {
        val key = WordKey.of(word)
    }

    private val entries: List<Entry> by lazy {
        dictionary.map { (word, count) -> Entry(word, relativeFrequency(count), CandidateKind.DICTIONARY) }
    }
    private val knownLetters: Set<String> by lazy {
        buildSet {
            entries.forEach { add(it.key.letters) }
            nextWords.forEach { (word, followers) ->
                add(WordKey.of(word).letters)
                followers.forEach { add(WordKey.of(it).letters) }
            }
        }
    }
    private val nextWordsByLowercase: Map<String, List<String>> by lazy {
        nextWords.mapKeys { it.key.lowercase(Locale.ROOT) }
    }

    override fun suggest(query: CandidateQuery): List<TextCandidate> {
        if (query.isSensitive || query.maxResults <= 0) return emptyList()
        val token = query.currentToken.trim()
        if (token.isEmpty()) return nextWordCandidates(query.previousToken, query.maxResults)
        if (ProtectedTokenClassifier.isProtected(token)) {
            return listOf(TextCandidate(token, CandidateKind.PROTECTED_TOKEN, 1.0, token.length))
        }

        val likelyNext = query.previousToken?.let(::followersOf).orEmpty()
        val matches = completions(token, likelyNext)
        val others = matches.ifEmpty { corrections(token) }
            .filterNot { it.text.equals(token, ignoreCase = true) }
            .sortedWith(compareByDescending<TextCandidate> { it.score }.thenBy { it.text })
        val typed = typedCandidate(token, query.rawTelexToken, matches)
        // What was typed is always on offer: accepting it ends the word without changing it.
        return (others.take(query.maxResults - 1) + typed)
            .sortedByDescending(TextCandidate::score)
    }

    override fun autoCorrection(query: CandidateQuery): AutoCorrectionDecision? {
        val original = query.currentToken
        if (query.isSensitive || original.length < MIN_CORRECTED_LENGTH) return null
        if (ProtectedTokenClassifier.isProtected(original)) return null
        // Marks are typed on purpose, and an unmarked Vietnamese syllable may be meant as it is.
        if (!original.all { it in 'a'..'z' || it in 'A'..'Z' }) return null
        val letters = original.lowercase(Locale.ROOT)
        if (letters in knownLetters || personalWords().any { WordKey.of(it).letters == letters }) return null
        val (initial, rime) = VietnameseOrthography.split(letters)
        if (rime.isNotEmpty() && VietnameseOrthography.isViable(initial, rime)) return null

        // Any other edit could be a word this short list does not know: shopping is not shipping.
        val correction = corrections(original).firstOrNull { candidate ->
            candidate.text.all { it.code < 0x80 } &&
                isSingleAdjacentTransposition(letters, candidate.text.lowercase(Locale.ROOT))
        } ?: return null
        val confidence = 1.0 - 1.0 / original.length
        if (confidence < correctionThreshold) return null
        return AutoCorrectionDecision(original, correction.text, confidence)
    }

    private fun completions(token: String, likelyNext: List<String>): List<TextCandidate> {
        val typed = WordKey.of(token)
        val personal = personalWords().map { Entry(it, PERSONAL_FREQUENCY, CandidateKind.USER_WORD) }
        return (personal.asSequence() + entries.asSequence())
            .filter { typed.isPrefixOf(it.key) }
            .map { entry ->
                val missingLetters = entry.key.letters.length - typed.letters.length
                val position = likelyNext.indexOf(entry.word)
                val fit = if (position < 0) 0.0 else FOLLOWS_PREVIOUS_WORD - position * 0.03
                TextCandidate(
                    text = matchCase(token, entry.word),
                    kind = entry.kind,
                    score = (0.5 * entry.frequency + fit - 0.015 * missingLetters).coerceIn(0.01, 0.95),
                    replaceBeforeUtf16 = token.length
                )
            }
            .distinctBy(TextCandidate::text)
            .toList()
    }

    private fun typedCandidate(
        token: String,
        rawTelexToken: String?,
        matches: List<TextCandidate>
    ): TextCandidate {
        val raw = rawTelexToken?.takeIf { it.isNotBlank() && !it.equals(token, ignoreCase = true) }
        if (raw != null && raw.lowercase(Locale.ROOT) in dictionary) {
            // An English word that Telex has turned into something else.
            return TextCandidate(raw, CandidateKind.TYPED, 0.96, token.length)
        }
        val known = matches.firstOrNull { it.text.equals(token, ignoreCase = true) }
        val hasMarks = token.any { it.code >= 0x80 }
        val score = when {
            known != null && hasMarks -> 0.98
            known != null -> known.score + 0.1
            else -> 0.0
        }
        val kind = if (raw != null) CandidateKind.TELEX_NORMALIZED else CandidateKind.TYPED
        return TextCandidate(token, kind, score, token.length)
    }

    /** Words one slip away, for when nothing starts with what was typed. */
    private fun corrections(token: String): List<TextCandidate> {
        if (token.length < MIN_CORRECTED_LENGTH) return emptyList()
        val letters = WordKey.of(token).letters
        return entries
            .filter { abs(it.key.letters.length - letters.length) <= 1 && isOneEditAway(letters, it.key.letters) }
            .map { entry ->
                TextCandidate(
                    text = matchCase(token, entry.word),
                    kind = CandidateKind.CORRECTION,
                    score = 0.5 * entry.frequency,
                    replaceBeforeUtf16 = token.length
                )
            }
            .sortedByDescending(TextCandidate::score)
    }

    private fun nextWordCandidates(previousToken: String?, maxResults: Int): List<TextCandidate> {
        if (previousToken == null) return emptyList()
        return (followersOf(previousToken) + commonNextWords)
            .distinct()
            .filterNot { it.equals(previousToken, ignoreCase = true) }
            .take(maxResults)
            .mapIndexed { index, word ->
                TextCandidate(word, CandidateKind.NEXT_WORD, 0.9 - index * 0.05, 0)
            }
    }

    private fun followersOf(word: String): List<String> =
        nextWordsByLowercase[word.lowercase(Locale.ROOT)].orEmpty()

    /** One capital is the start of a sentence; only two or more mean "all capitals". */
    private fun matchCase(original: String, replacement: String): String = when {
        original.length > 1 && original.all(Char::isUpperCase) -> replacement.uppercase(Locale.ROOT)
        original.first().isUpperCase() -> replacement.replaceFirstChar(Char::uppercase)
        else -> replacement
    }

    private companion object {
        const val MIN_CORRECTED_LENGTH = 4
        const val PERSONAL_FREQUENCY = 0.95
        const val FOLLOWS_PREVIOUS_WORD = 0.4

        fun relativeFrequency(count: Int): Double =
            ln(count.coerceIn(1, 10_000).toDouble() + 1) / ln(10_001.0)

        /** A letter swapped with its neighbour, replaced, missing or doubled. */
        fun isOneEditAway(left: String, right: String): Boolean {
            if (left == right) return false
            val shared = left.commonPrefixWith(right).length
            val a = left.substring(shared)
            val b = right.substring(shared)
            return when (a.length - b.length) {
                0 -> a.drop(1) == b.drop(1) || isSingleAdjacentTransposition(left, right)
                1 -> a.drop(1) == b
                -1 -> a == b.drop(1)
                else -> false
            }
        }

        fun isSingleAdjacentTransposition(left: String, right: String): Boolean {
            if (left.length != right.length) return false
            val first = left.indices.firstOrNull { left[it] != right[it] } ?: return false
            return first + 1 < left.length &&
                left[first] == right[first + 1] && left[first + 1] == right[first] &&
                left.substring(first + 2) == right.substring(first + 2)
        }
    }
}
