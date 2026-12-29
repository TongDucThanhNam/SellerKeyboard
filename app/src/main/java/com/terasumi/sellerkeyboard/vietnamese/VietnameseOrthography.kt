package com.terasumi.sellerkeyboard.vietnamese

/** Where the tone mark goes on the open rimes "oa", "oe" and "uy". */
enum class TonePlacement {
    /** hòa, khỏe, thúy. */
    CLASSIC,

    /** hoà, khoẻ, thuý. */
    MODERN
}

internal enum class VietnameseTone(val command: Char) {
    ACUTE('s'),
    GRAVE('f'),
    HOOK('r'),
    TILDE('x'),
    DOT('j');

    /** Syllables ending in p, t, c, ch only ever carry the acute or dot tone. */
    val fitsStopCoda: Boolean get() = this == ACUTE || this == DOT

    companion object {
        fun fromCommand(command: Char): VietnameseTone? = entries.firstOrNull { it.command == command }
    }
}

/**
 * Spelling rules of written Vietnamese, expressed over lowercase letters that carry their shape
 * (â, ă, ê, ô, ơ, ư, đ) but no tone.
 */
internal object VietnameseOrthography {
    private const val VOWELS = "aăâeêioôơuưy"
    private const val TONED =
        "áàảãạắằẳẵặấầẩẫậéèẻẽẹếềểễệíìỉĩịóòỏõọốồổỗộớờởỡợúùủũụứừửữựýỳỷỹỵ"
    private const val TONED_BASES = "aăâeêioôơuưy"

    private val initials = setOf(
        "", "b", "c", "ch", "d", "dz", "đ", "g", "gh", "gi", "h", "k", "kh", "l", "m", "n", "ng",
        "ngh", "nh", "p", "ph", "qu", "r", "s", "t", "th", "tr", "v", "x", "z",
        // Chat abbreviations that still take a normal rime: bnhiêu, hnào, kbiết.
        "bnh", "hn", "kb"
    )

    private val openRimes = listOf(
        "a", "ai", "ao", "au", "ay", "âu", "ây", "e", "eo", "ê", "êu", "i", "ia", "iu", "iêu",
        "o", "oi", "oa", "oai", "oao", "oay", "oe", "oeo", "ô", "ôi", "ơ", "ơi",
        "u", "ua", "ui", "uê", "uơ", "uy", "uya", "uyu", "uôi", "uây",
        "ư", "ưa", "ưi", "ưu", "ươi", "ươu", "y", "yêu"
    )

    private val closedRimes = mapOf(
        "a" to "c ch m n ng nh p t",
        "ă" to "c k m n ng p t",
        "â" to "c m n ng p t",
        "e" to "c m n ng p t",
        "ê" to "c ch m n nh p t",
        "i" to "c ch m n nh p t",
        "iê" to "c m n ng p t",
        "yê" to "m n ng t",
        "o" to "c m n ng p t",
        "ô" to "c m n ng p t",
        "ơ" to "m n p t",
        "oa" to "c ch m n ng nh p t",
        "oă" to "c m n ng p t",
        "oe" to "n t",
        "u" to "c m n ng p t",
        "uâ" to "n ng t",
        "uê" to "ch nh",
        "uô" to "c m n ng t",
        "uy" to "ch n nh p t",
        "uyê" to "n t",
        "ư" to "c m n ng t",
        "ươ" to "c m n ng p t"
    ).flatMap { (nucleus, codas) -> codas.split(' ').map { nucleus + it } }

    /** After "qu" the u belongs to the initial, so rimes such as "yên" and "yt" stand alone. */
    private val quRimes = openRimes.filter { it.first() !in "uư" } +
        closedRimes.filter { it.first() !in "uư" } +
        listOf("yt", "yn", "ynh", "ych", "yêt", "yp", "yu", "ya")

    private val rimes = (openRimes + closedRimes).toSet()
    private val viable = viablePrefixes(openRimes + closedRimes)
    private val viableAfterQu = viablePrefixes(quRimes)

    fun isVowel(char: Char): Boolean = char in VOWELS

    fun baseOf(char: Char): Char = when (char) {
        'ă', 'â' -> 'a'
        'ê' -> 'e'
        'ô', 'ơ' -> 'o'
        'ư' -> 'u'
        'đ' -> 'd'
        else -> char
    }

    fun isStopCoda(rime: String): Boolean = rime.isNotEmpty() && rime.last() in "ptck" ||
        rime.endsWith("ch")

    /** Splits toneless letters into initial consonants and rime; "gi" and "qu" are initials. */
    fun split(letters: String): Pair<String, String> {
        val firstVowel = letters.indexOfFirst(::isVowel)
        if (firstVowel < 0) return letters to ""
        val next = letters.getOrNull(firstVowel + 1)
        val previous = letters.getOrNull(firstVowel - 1)
        val glideBelongsToInitial = next != null && isVowel(next) && (
            previous == 'g' && letters[firstVowel] == 'i' && firstVowel == 1 ||
                previous == 'q' && letters[firstVowel] == 'u'
            )
        val cut = if (glideBelongsToInitial) firstVowel + 1 else firstVowel
        return letters.substring(0, cut) to letters.substring(cut)
    }

    /** True for "t", "th" and "ngh", but not for "sh" or "cl". */
    fun isStartOfInitial(consonants: String): Boolean = initials.any { it.startsWith(consonants) }

    /**
     * True when [initial] + [rime] is a syllable, or can still become one by typing further
     * letters or shape keys.
     */
    fun isViable(initial: String, rime: String): Boolean {
        if (rime.isEmpty()) return true
        if (initial == "q") return rime == "u"
        // đth(oại), sđ(t): a deliberate đ may be followed by an ordinary initial.
        val effectiveInitial = initial.substringAfterLast('đ').ifEmpty {
            if ('đ' in initial) "đ" else initial
        }
        if (effectiveInitial !in initials) return false
        if (effectiveInitial == "qu") return rime in viableAfterQu
        if (effectiveInitial == "gi") return rime in viable || "i$rime" in viable
        val first = rime.first()
        val isFrontVowel = first in "ieêy"
        val spellingFits = when (effectiveInitial) {
            "c" -> !isFrontVowel
            "k" -> isFrontVowel
            "g" -> !isFrontVowel || first == 'i'
            "gh", "ngh" -> isFrontVowel
            else -> true
        }
        val yRimeFits = !(rime.length > 1 && first == 'y') || effectiveInitial.isEmpty()
        return spellingFits && yRimeFits && rime in viable
    }

    /** True when nothing is missing any more, neither a letter nor a shape mark. */
    fun isSyllable(initial: String, rime: String): Boolean = isViable(initial, rime) && when (initial) {
        "qu" -> rime in quRimes
        "gi" -> rime in rimes || "i$rime" in rimes || "iê${rime.removePrefix("ê")}" in rimes
        else -> rime in rimes
    }

    /** Index inside [rime] of the vowel that carries the tone. */
    fun toneIndex(rime: String, placement: TonePlacement): Int? {
        val vowels = rime.takeWhile(::isVowel)
        if (vowels.isEmpty()) return null
        val shaped = vowels.indexOfLast { it in "ăâêôơ" }
        if (shaped >= 0) return shaped
        val horned = vowels.indexOf('ư')
        if (horned >= 0) return horned
        val hasCoda = rime.length > vowels.length
        return when {
            vowels.length == 1 -> 0
            hasCoda -> vowels.lastIndex
            vowels.length >= 3 -> 1
            vowels == "oa" || vowels == "oe" || vowels == "uy" ->
                if (placement == TonePlacement.MODERN) 1 else 0
            // Not finished yet: the shape key that turns these into iê, yê, uô, ươ is still due.
            vowels == "ie" || vowels == "ye" || vowels == "uo" || vowels == "ue" -> 1
            else -> 0
        }
    }

    fun withTone(char: Char, tone: VietnameseTone): Char {
        val index = TONED_BASES.indexOf(char)
        return if (index < 0) char else TONED[index * VietnameseTone.entries.size + tone.ordinal]
    }

    /** Splits a lowercase letter into its toneless form and its tone. */
    fun withoutTone(char: Char): Pair<Char, VietnameseTone?> {
        val index = TONED.indexOf(char)
        if (index < 0) return char to null
        val toneCount = VietnameseTone.entries.size
        return TONED_BASES[index / toneCount] to VietnameseTone.entries[index % toneCount]
    }

    private fun viablePrefixes(rimes: List<String>): Set<String> = buildSet {
        rimes.forEach { rime ->
            for (length in 1..rime.length) addAll(unshapedVariants(rime.substring(0, length)))
        }
    }

    /** Every way of leaving shape marks out: "ươ" also yields "uo", "ưo" and "uơ". */
    private fun unshapedVariants(text: String): List<String> =
        text.fold(listOf("")) { variants, char ->
            val base = baseOf(char)
            if (base == char) variants.map { it + char }
            else variants.flatMap { listOf(it + char, it + base) }
        }
}
