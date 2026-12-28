package com.terasumi.sellerkeyboard.suggestion

data class TokenContext(
    val currentToken: String,
    val previousToken: String?
)

/**
 * The word at the cursor and the one before it. The current token always ends at the cursor, so
 * replacing that many characters replaces exactly that word. Punctuation ends both: nothing
 * useful follows from "chào," until the next word starts.
 */
object TokenContextParser {
    private const val TOKEN_PUNCTUATION = "@#/+₫$€"

    fun parse(textBeforeCursor: CharSequence?): TokenContext {
        if (textBeforeCursor.isNullOrEmpty()) return TokenContext("", null)
        val line = textBeforeCursor.toString().substringAfterLast('\n')
        val current = line.takeLastWhile { !it.isWhitespace() }
        if (current.isNotEmpty() && !current.last().belongsToToken()) return TokenContext("", null)
        val previous = line
            .dropLast(current.length)
            .trimEnd()
            .takeLastWhile { !it.isWhitespace() }
        return TokenContext(
            currentToken = current.trimStart { !it.belongsToToken() },
            previousToken = previous
                .takeIf { it.isNotEmpty() && it.last().isLetterOrDigit() }
                ?.trimStart { !it.isLetterOrDigit() }
        )
    }

    private fun Char.belongsToToken(): Boolean = isLetterOrDigit() || this in TOKEN_PUNCTUATION
}
