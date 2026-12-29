package com.terasumi.sellerkeyboard.suggestion

enum class CandidateKind {
    TYPED,
    TELEX_NORMALIZED,
    DICTIONARY,
    CORRECTION,
    NEXT_WORD,
    USER_WORD,
    PROTECTED_TOKEN
}

data class CandidateQuery(
    val currentToken: String,
    val previousToken: String? = null,
    val rawTelexToken: String? = null,
    /** The user has turned Vietnamese typing off. */
    val isEnglish: Boolean = false,
    val isSensitive: Boolean = false,
    val maxResults: Int = 3
)

data class TextCandidate(
    val text: String,
    val kind: CandidateKind,
    val score: Double,
    val replaceBeforeUtf16: Int
)

fun interface CandidateProvider {
    fun suggest(query: CandidateQuery): List<TextCandidate>
}
