package com.terasumi.sellerkeyboard.vietnamese

/**
 * Turns the raw keys of one word into Vietnamese text.
 *
 * The keys are replayed over a syllable model (initial + rime + tone) instead of only looking at
 * the previous character. That makes shape and tone keys work wherever they are typed
 * ("vietej", "vieetj" and "vieejt" all give "việt"), and lets text that cannot be a Vietnamese
 * syllable ("order", "good") stay exactly as typed.
 */
class TelexEngine(
    private val tonePlacement: () -> TonePlacement = { TonePlacement.CLASSIC }
) {
    fun transform(rawSyllable: String): String = replay(rawSyllable).render()

    /**
     * The text to leave in the editor once the word is finished. It differs from [transform] only
     * when the finished word shows that the keys were meant literally.
     */
    fun complete(rawSyllable: String): String {
        val lower = rawSyllable.lowercase()
        if (lower in LiteralWords) return rawSyllable
        val syllable = replay(rawSyllable)
        return if (syllable.looksLiteralWhenFinished(lower)) rawSyllable else syllable.render()
    }

    /**
     * Raw keys that reproduce [text], or null when Telex cannot produce it. Used to keep editing
     * a word that is already in the editor.
     */
    fun decompose(text: String): String? {
        if (text.isEmpty()) return null
        val raw = StringBuilder()
        var tone: VietnameseTone? = null
        var toneIsUpper = false
        text.forEach { char ->
            val (letter, letterTone) = VietnameseOrthography.withoutTone(char.lowercaseChar())
            if (letterTone != null) {
                if (tone != null) return null
                tone = letterTone
                toneIsUpper = char.isUpperCase()
            }
            val base = VietnameseOrthography.baseOf(letter)
            if (base !in 'a'..'z') return null
            raw.append(base.withCaseOf(char))
            shapeKeyFor(letter)?.let { raw.append(it.withCaseOf(char)) }
        }
        tone?.let { raw.append(if (toneIsUpper) it.command.uppercaseChar() else it.command) }
        val candidate = raw.toString()
        return candidate.takeIf { sameIgnoringTonePlacement(transform(it), text) }
    }

    private fun sameIgnoringTonePlacement(left: String, right: String): Boolean {
        if (left.length != right.length) return false
        fun parts(text: String) = text.map { char ->
            VietnameseOrthography.withoutTone(char.lowercaseChar()).first.withCaseOf(char)
        } to text.firstNotNullOfOrNull { char ->
            VietnameseOrthography.withoutTone(char.lowercaseChar()).second
        }
        return parts(left) == parts(right)
    }

    private fun shapeKeyFor(letter: Char): Char? = when (letter) {
        'â' -> 'a'
        'ê' -> 'e'
        'ô' -> 'o'
        'đ' -> 'd'
        'ă', 'ơ', 'ư' -> 'w'
        else -> null
    }

    private fun replay(raw: String): Syllable {
        val syllable = Syllable(raw, tonePlacement())
        raw.forEach(syllable::type)
        return syllable
    }

    private class Syllable(private val raw: String, private val tonePlacement: TonePlacement) {
        private val letters = StringBuilder()
        private val upper = mutableListOf<Boolean>()
        private var tone: VietnameseTone? = null

        /** The user cancelled a shape or tone by repeating its key; the rest is plain text. */
        private var literal = false

        /** The keys cannot form a Vietnamese syllable, so they are shown untouched. */
        private var broken = false
        private var shapedAcrossCoda = false

        /** The only vowel so far came from a bare w ("nhw"), so another w takes it back. */
        private var vowelIsBareW = false

        fun type(char: Char) {
            if (broken) return
            if (literal) {
                append(char)
                return
            }
            val key = char.lowercaseChar()
            val handled = when (key) {
                'z' -> clearTone()
                's', 'f', 'r', 'x', 'j' -> applyTone(key, char)
                'a', 'e', 'o' -> applyCircumflex(key, char)
                'w' -> applyHorn(char)
                'd' -> applyStroke(char)
                else -> false
            }
            if (!handled) append(char)
            joinHornedPair()
            if (!literal && !isViable()) {
                // A đ typed before any vowel ("ddag", "ddawks") is always deliberate.
                if (hasDeliberateStroke()) literal = true else broken = true
            }
        }

        fun render(): String {
            if (broken) return raw
            val (initial, rime) = split()
            val activeTone = tone
            if (!literal && activeTone != null && !activeTone.fitsStopCoda &&
                VietnameseOrthography.isStopCoda(rime)
            ) {
                return raw
            }
            val toneIndex = activeTone?.let {
                VietnameseOrthography.toneIndex(rime, tonePlacement)?.plus(initial.length)
            }
            return buildString(letters.length) {
                letters.forEachIndexed { index, letter ->
                    val shown = activeTone?.takeIf { index == toneIndex }
                        ?.let { VietnameseOrthography.withTone(letter, it) }
                        ?: letter
                    append(if (upper[index]) shown.uppercaseChar() else shown)
                }
            }
        }

        fun looksLiteralWhenFinished(lowerRaw: String): Boolean {
            if (broken || literal) return false
            val rime = split().second
            // "data", "photo": the vowel key landed after a stop consonant and no tone followed,
            // which no Vietnamese syllable allows.
            if (shapedAcrossCoda && tone == null && VietnameseOrthography.isStopCoda(rime)) return true
            return lowerRaw.startsWith('w') && rime == "ươ"
        }

        private fun clearTone(): Boolean {
            if (tone == null) return false
            tone = null
            return true
        }

        private fun applyTone(key: Char, char: Char): Boolean {
            if (split().second.none(VietnameseOrthography::isVowel)) return false
            val requested = VietnameseTone.fromCommand(key) ?: return false
            if (tone == requested) {
                tone = null
                append(char)
                literal = true
            } else {
                tone = requested
            }
            return true
        }

        private fun applyCircumflex(key: Char, char: Char): Boolean {
            val circumflexed = when (key) {
                'a' -> 'â'
                'e' -> 'ê'
                else -> 'ô'
            }
            val (initial, rime) = split()
            val target = rime.indexOfLast { VietnameseOrthography.baseOf(it) == key }
            if (target < 0) return false
            if (rime[target] == circumflexed) {
                letters[initial.length + target] = key
                append(char)
                literal = true
                return true
            }
            val shaped = StringBuilder(rime).apply {
                // ươ + o becomes uô, not ưô.
                if (target > 0 && this[target - 1] == 'ư') this[target - 1] = 'u'
                this[target] = circumflexed
            }.toString()
            return replaceRime(initial, rime, shaped)
        }

        private fun applyHorn(char: Char): Boolean {
            val (initial, rime) = split()
            if (rime.isEmpty()) {
                if (!VietnameseOrthography.isViable(initial, "ư")) return false
                append(if (char.isUpperCase()) 'Ư' else 'ư')
                vowelIsBareW = true
                return true
            }
            if (rime == "ư" && vowelIsBareW) {
                letters[letters.lastIndex] = 'w'
                literal = true
                return true
            }
            for (candidate in hornCandidates(initial, rime)) {
                if (candidate != rime && replaceRime(initial, rime, candidate)) return true
            }
            if (rime.none { it in "ăơư" }) return false
            rime.forEachIndexed { index, letter ->
                if (letter in "ăơư") {
                    letters[initial.length + index] = VietnameseOrthography.baseOf(letter)
                }
            }
            append(char)
            literal = true
            return true
        }

        private fun hornCandidates(initial: String, rime: String): List<String> {
            fun replaceAt(index: Int, char: Char) = StringBuilder(rime).apply { this[index] = char }.toString()
            val candidates = mutableListOf<String>()
            val pair = rime.zipWithNext().indexOfFirst { (first, second) ->
                VietnameseOrthography.baseOf(first) == 'u' && VietnameseOrthography.baseOf(second) == 'o'
            }
            if (pair >= 0) {
                val standsAlone = pair + 2 == rime.length
                // thuở, huơ, khuơ keep a plain u until a coda arrives.
                candidates += if (standsAlone && rime[pair] == 'u' && initial in setOf("h", "th", "kh")) {
                    StringBuilder(rime).apply { this[pair + 1] = 'ơ' }.toString()
                } else {
                    StringBuilder(rime).apply {
                        this[pair] = 'ư'
                        this[pair + 1] = 'ơ'
                    }.toString()
                }
                return candidates
            }
            rime.indexOf('u').takeIf { it >= 0 }?.let { candidates += replaceAt(it, 'ư') }
            rime.indexOfLast { it == 'o' || it == 'ô' }.takeIf { it >= 0 }
                ?.let { candidates += replaceAt(it, 'ơ') }
            rime.indexOfLast { it == 'a' || it == 'â' }.takeIf { it >= 0 }
                ?.let { candidates += replaceAt(it, 'ă') }
            return candidates
        }

        private fun applyStroke(char: Char): Boolean {
            if (letters.isEmpty()) return false
            val hasVowel = letters.any(VietnameseOrthography::isVowel)
            val target = if (hasVowel) 0 else letters.lastIndex
            return when (letters[target]) {
                'd' -> {
                    letters[target] = 'đ'
                    true
                }
                'đ' -> {
                    letters[target] = 'd'
                    append(char)
                    literal = true
                    true
                }
                else -> false
            }
        }

        private fun replaceRime(initial: String, old: String, new: String): Boolean {
            if (!VietnameseOrthography.isViable(initial, new)) return false
            for (index in new.indices) letters[initial.length + index] = new[index]
            if (old.any { !VietnameseOrthography.isVowel(it) }) shapedAcrossCoda = true
            return true
        }

        /** "ưo" and "uơ" only exist as "ươ" once anything follows: "dduwong" is "đương". */
        private fun joinHornedPair() {
            if (literal) return
            val (initial, rime) = split()
            val pair = maxOf(rime.indexOf("ưo"), rime.indexOf("uơ"))
            if (pair < 0 || pair + 2 >= rime.length) return
            letters[initial.length + pair] = 'ư'
            letters[initial.length + pair + 1] = 'ơ'
        }

        private fun isViable(): Boolean {
            val (initial, rime) = split()
            return VietnameseOrthography.isViable(initial, rime)
        }

        private fun hasDeliberateStroke(): Boolean = split().first.contains('đ')

        private fun split(): Pair<String, String> = VietnameseOrthography.split(letters.toString())

        private fun append(char: Char) {
            letters.append(char.lowercaseChar())
            upper += char.isUpperCase()
        }
    }

    private companion object {
        /**
         * Words Vietnamese sellers type in English whose keys also spell a Telex syllable. They
         * are restored when the word is finished; "tets" still gives "tét".
         */
        val LiteralWords = setOf(
            "best", "boot", "boss", "box", "deep", "error", "issue", "keep", "kiss", "less", "lesson",
            "massage", "meet", "meme", "message", "messenger", "miss", "momo", "off", "offer",
            "office", "pass", "passport", "password", "post", "root", "test", "www", "yes"
        )
    }
}

internal fun Char.withCaseOf(source: Char): Char =
    if (source.isUpperCase()) uppercaseChar() else this
