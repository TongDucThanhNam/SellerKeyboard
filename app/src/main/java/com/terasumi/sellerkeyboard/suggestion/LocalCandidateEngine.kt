package com.terasumi.sellerkeyboard.suggestion

import com.terasumi.sellerkeyboard.vietnamese.VietnameseOrthography
import com.terasumi.sellerkeyboard.vietnamese.WordKey
import java.util.Locale
import kotlin.math.ln

/**
 * Suggestions from word lists on the device.
 *
 * Someone who writes Vietnamese knows how to spell it, but may not know how to spell the English
 * word in the middle of the sentence. So letters that cannot be Vietnamese are answered with
 * English words, however they are misspelt, and letters that can be keep one place for English.
 */
internal class LocalCandidateEngine(
    private val dictionary: Map<String, Int>? = null,
    private val nextWords: Map<String, List<String>>? = null,
    private val commonNextWords: List<String> = emptyList(),
    private val personalWords: () -> Set<String> = { emptySet() },
    private val englishWords: () -> EnglishWords? = { null }
) : CandidateProvider {
    private class Entry(val word: String, val frequency: Double, val kind: CandidateKind) {
        val key = WordKey.of(word)
    }

    // Defer SellerLexicon parsing until the first background query (never on the UI thread).
    private val sortedEntries: List<Entry> by lazy {
        val source = dictionary ?: SellerLexicon.words
        source.entries
            .map { (word, count) -> Entry(word, relativeFrequency(count), CandidateKind.DICTIONARY) }
            .sortedBy { it.key.letters }
    }

    // Length buckets let 1-edit correction scan only lengths [len-1, len, len+1].
    private val entriesByLength: Map<Int, List<Entry>> by lazy {
        sortedEntries.groupBy { it.key.letters.length }
    }

    private val nextWordsByLowercase: Map<String, List<String>> by lazy {
        val source = nextWords ?: SellerLexicon.nextWords
        source.mapKeys { it.key.lowercase(Locale.ROOT) }
    }

    @Volatile
    private var cachedPersonal: Pair<Set<String>, List<Entry>>? = null

    private fun personalEntries(): List<Entry> {
        val words = personalWords()
        if (words.isEmpty()) return emptyList()
        val cached = cachedPersonal
        if (cached != null && (cached.first === words || cached.first == words)) {
            return cached.second
        }
        val built = words.map { Entry(it, PERSONAL_FREQUENCY, CandidateKind.USER_WORD) }
        cachedPersonal = words to built
        return built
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
        val chars = CharArray(token.length)
        for (i in 0 until token.length) {
            val (letter, tone) = VietnameseOrthography.withoutTone(token[i].lowercaseChar())
            if (tone != null) hasTone = true
            chars[i] = letter
        }
        val (initial, rime) = VietnameseOrthography.split(String(chars))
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
        val prefix = typed.letters
        val results = ArrayList<TextCandidate>(8)
        val seen = HashSet<String>(16)

        fun consider(entry: Entry) {
            if (!typed.isPrefixOf(entry.key)) return
            val text = matchCase(token, entry.word)
            if (!seen.add(text)) return
            val missingLetters = entry.key.letters.length - prefix.length
            val position = likelyNext.indexOf(entry.word)
            val fit = if (position < 0) 0.0 else FOLLOWS_PREVIOUS_WORD - position * 0.03
            results.add(
                TextCandidate(
                    text = text,
                    kind = entry.kind,
                    score = (0.5 * entry.frequency + fit - 0.015 * missingLetters).coerceIn(0.01, 0.95),
                    replaceBeforeUtf16 = token.length
                )
            )
        }

        val personal = personalEntries()
        for (i in personal.indices) {
            consider(personal[i])
        }

        // Binary-search the sorted dictionary prefix range in O(log N + K).
        val entries = sortedEntries
        var index = lowerBound(entries, prefix)
        while (index < entries.size && entries[index].key.letters.startsWith(prefix)) {
            consider(entries[index])
            index++
        }
        return results
    }

    private fun lowerBound(entries: List<Entry>, prefix: String): Int {
        var low = 0
        var high = entries.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (entries[mid].key.letters < prefix) low = mid + 1 else high = mid
        }
        return low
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
        val len = letters.length
        val found = ArrayList<TextCandidate>(4)
        for (bucketLen in (len - 1)..(len + 1)) {
            val bucket = entriesByLength[bucketLen] ?: continue
            for (i in bucket.indices) {
                val entry = bucket[i]
                if (isOneEditAway(letters, entry.key.letters)) {
                    found.add(
                        TextCandidate(
                            text = matchCase(token, entry.word),
                            kind = CandidateKind.CORRECTION,
                            score = 0.5 * entry.frequency,
                            replaceBeforeUtf16 = token.length
                        )
                    )
                }
            }
        }
        found.sortByDescending(TextCandidate::score)
        return found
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

        /** Zero-allocation check for a letter swapped, replaced, missing, or doubled. */
        fun isOneEditAway(left: String, right: String): Boolean {
            val lenA = left.length
            val lenB = right.length
            val diff = lenA - lenB
            if (diff < -1 || diff > 1) return false
            val minLen = if (lenA < lenB) lenA else lenB
            var i = 0
            while (i < minLen && left[i] == right[i]) i++
            if (i == minLen) return diff != 0
            return when (diff) {
                0 -> left.regionMatches(i + 1, right, i + 1, lenA - i - 1) ||
                    (i + 1 < lenA &&
                        left[i] == right[i + 1] &&
                        left[i + 1] == right[i] &&
                        left.regionMatches(i + 2, right, i + 2, lenA - i - 2))
                1 -> left.regionMatches(i + 1, right, i, lenB - i)
                else -> left.regionMatches(i, right, i + 1, lenA - i)
            }
        }
    }
}
