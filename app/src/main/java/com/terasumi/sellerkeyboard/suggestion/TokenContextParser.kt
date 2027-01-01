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
    fun parse(textBeforeCursor: CharSequence?): TokenContext {
        if (textBeforeCursor.isNullOrEmpty()) return TokenContext("", null)
        // Use concrete String to unlock JVM charAt/lastIndexOf intrinsics (no CharSequence vtable dispatch).
        val text = if (textBeforeCursor is String) textBeforeCursor else textBeforeCursor.toString()
        val len = text.length
        val lineStart = text.lastIndexOf('\n') + 1

        var currentStart = len
        while (currentStart > lineStart && !text[currentStart - 1].isWhitespace()) {
            currentStart--
        }
        if (currentStart < len && !text[len - 1].belongsToToken()) {
            return TokenContext("", null)
        }

        var trimmedCurrentStart = currentStart
        while (trimmedCurrentStart < len && !text[trimmedCurrentStart].belongsToToken()) {
            trimmedCurrentStart++
        }
        val currentToken = if (trimmedCurrentStart < len) {
            text.substring(trimmedCurrentStart, len)
        } else {
            ""
        }

        var prevEnd = currentStart
        while (prevEnd > lineStart && text[prevEnd - 1].isWhitespace()) {
            prevEnd--
        }
        if (prevEnd <= lineStart || !text[prevEnd - 1].isLetterOrDigit()) {
            return TokenContext(currentToken = currentToken, previousToken = null)
        }

        var prevStart = prevEnd
        while (prevStart > lineStart && !text[prevStart - 1].isWhitespace()) {
            prevStart--
        }
        while (prevStart < prevEnd && !text[prevStart].isLetterOrDigit()) {
            prevStart++
        }
        val previousToken = if (prevStart < prevEnd) {
            text.substring(prevStart, prevEnd)
        } else {
            null
        }
        return TokenContext(currentToken = currentToken, previousToken = previousToken)
    }

    private fun Char.belongsToToken(): Boolean = when (this) {
        '@', '#', '/', '+', '\u20AB', '$', '\u20AC' -> true
        else -> isLetterOrDigit()
    }
}
