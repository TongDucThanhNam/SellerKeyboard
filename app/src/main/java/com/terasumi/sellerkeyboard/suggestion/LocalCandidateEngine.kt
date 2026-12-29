package com.terasumi.sellerkeyboard.suggestion

import com.terasumi.sellerkeyboard.vietnamese.VietnameseOrthography
import com.terasumi.sellerkeyboard.vietnamese.WordKey
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

/**
 * Suggestions from word lists on the device.
 *
 * Someone who writes Vietnamese knows how to spell it, but may not know how to spell the English
 * word in the middle of the sentence. So letters that cannot be Vietnamese are answered with
 * English words, however they are misspelt, and letters that can be keep one place for English.
 */
internal class LocalCandidateEngine(
    private val dictionary: Map<String, Int> = SellerLexicon.words,
    private val nextWords: Map<String, List<String>> = SellerLexicon.nextWords,
    private val commonNextWords: List<String> = emptyList(),
    private val personalWords: () -> Set<String> = { emptySet() },
    private val englishWords: () -> EnglishWords? = { null }
) : CandidateProvider {
    private class Entry(val word: String, val frequency: Double, val kind: CandidateKind) {
        val key = WordKey.of(word)
    }

    private val entries: List<Entry> by lazy {
        dictionary.map { (word, count) -> Entry(word, relativeFrequency(count), CandidateKind.DICTIONARY) }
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
        val completions = completions(token, likelyNext)
        val ownWords = completions.ifEmpty { corrections(token) }
            .filterNot { it.text.equals(token, ignoreCase = true) }
            .sortedWith(compareByDescending<TextCandidate> { it.score }.thenBy { it.text })
        val syllable = if (query.isEnglish) Syllable.IMPOSSIBLE else syllableOf(token)
        return if (syllable == Syllable.IMPOSSIBLE) {
            englishFirst(query, token, ownWords)
        } else {
            vietnameseFirst(query, token, ownWords, completions, syllable)
        }
    }

    private fun englishFirst(
        query: CandidateQuery,
        token: String,
        ownWords: List<TextCandidate>
    ): List<TextCandidate> {
        val english = englishWords()?.search(query.keys(token), query.maxResults).orEmpty()
            .map { it.toCandidate(token) }
        val ranked = if (ownWords.firstOrNull()?.kind == CandidateKind.CORRECTION) {
            english.take(1) + ownWords.take(1) + english.drop(1)
        } else {
            ownWords.take(query.maxResults - 1) + english
        }
        // Without better ideas what was typed is on offer: accepting it only ends the word.
        val typed = TextCandidate(token, CandidateKind.TYPED, 0.0, token.length)
        return (ranked + typed).distinctBy { it.text.lowercase(Locale.ROOT) }.take(query.maxResults)
    }

    private fun vietnameseFirst(
        query: CandidateQuery,
        token: String,
        ownWords: List<TextCandidate>,
        completions: List<TextCandidate>,
        syllable: Syllable
    ): List<TextCandidate> {
        val typed = typedCandidate(token, query.rawTelexToken, completions)
        val english = englishFor(query.keys(token), token, syllable)
            ?.takeIf { word -> ownWords.none { it.text.equals(word.text, ignoreCase = true) } }
        val places = query.maxResults - if (english == null) 1 else 2
        val vietnamese = (ownWords.take(places.coerceAtLeast(0)) + typed)
            .sortedByDescending(TextCandidate::score)
        return when {
            english == null -> vietnamese
            // An English word that Telex has turned into something Vietnamese does not know.
            english.kind == CandidateKind.TYPED && typed.score == 0.0 -> listOf(english) + vietnamese
            else -> vietnamese + english
        }.take(query.maxResults)
    }

    /** The English word to offer next to the Vietnamese ones, if there is a likely one. */
    private fun englishFor(keys: String, token: String, syllable: Syllable): TextCandidate? {
        val words = englishWords() ?: return null
        if (keys != token && words.frequencyOf(keys) >= COMMON_ENGLISH) {
            return TextCandidate(keys, CandidateKind.TYPED, 0.0, token.length)
        }
        if (keys.length < MIN_KEYS_FOR_ENGLISH) return null
        val allowsMistakes = syllable == Syllable.UNFINISHED && keys.length > MIN_CORRECTED_LENGTH
        return words.search(keys, maxResults = 2, allowsMistakes)
            .firstOrNull { !it.text.equals(token, ignoreCase = true) && it.score >= COMMON_ENGLISH - 2 * keys.length }
            ?.toCandidate(token)
    }

    /** The keys behind [token], which are not the same letters once Telex has added marks. */
    private fun CandidateQuery.keys(token: String): String = rawTelexToken?.takeIf(String::isNotBlank) ?: token

    private fun EnglishMatch.toCandidate(token: String) = TextCandidate(
        text = matchCase(token, text),
        kind = if (cost == 0) CandidateKind.DICTIONARY else CandidateKind.CORRECTION,
        score = 0.0,
        replaceBeforeUtf16 = token.length
    )

    private enum class Syllable { WHOLE, UNFINISHED, IMPOSSIBLE }

    /** Whether [token] is a Vietnamese syllable, or can still become one. */
    private fun syllableOf(token: String): Syllable {
        var hasTone = false
        val letters = token.map { char ->
            val (letter, tone) = VietnameseOrthography.withoutTone(char.lowercaseChar())
            if (tone != null) hasTone = true
            letter
        }.joinToString("")
        val (initial, rime) = VietnameseOrthography.split(letters)
        return when {
            rime.isEmpty() ->
                if (VietnameseOrthography.isStartOfInitial(initial)) Syllable.UNFINISHED else Syllable.IMPOSSIBLE
            !VietnameseOrthography.isViable(initial, rime) -> Syllable.IMPOSSIBLE
            VietnameseOrthography.isSyllable(initial, rime) &&
                (hasTone || !VietnameseOrthography.isStopCoda(rime)) -> Syllable.WHOLE
            else -> Syllable.UNFINISHED
        }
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
        val known = matches.firstOrNull { it.text.equals(token, ignoreCase = true) }
        val hasMarks = token.any { it.code >= 0x80 }
        val score = when {
            known != null && hasMarks -> 0.98
            known != null -> known.score + 0.1
            else -> 0.0
        }
        val isTelex = rawTelexToken != null && rawTelexToken != token
        val kind = if (isTelex) CandidateKind.TELEX_NORMALIZED else CandidateKind.TYPED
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
        // iPhone and TikTok have their own.
        replacement.any(Char::isUpperCase) -> replacement
        original.first().isUpperCase() -> replacement.replaceFirstChar(Char::uppercase)
        else -> replacement
    }

    private companion object {
        const val MIN_CORRECTED_LENGTH = 4
        const val MIN_KEYS_FOR_ENGLISH = 3

        /** A frequency of [EnglishWords]; about the ten thousand most common words have it. */
        const val COMMON_ENGLISH = 165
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
