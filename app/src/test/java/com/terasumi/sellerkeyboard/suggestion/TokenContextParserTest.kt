package com.terasumi.sellerkeyboard.suggestion

import org.junit.Assert.assertEquals
import org.junit.Test

class TokenContextParserTest {
    @Test
    fun parser_extractsBoundedCurrentAndPreviousTokens() {
        assertEquals(
            TokenContext("shi", "free"),
            TokenContextParser.parse("We offer free shi")
        )
        assertEquals(
            TokenContext("ORD-123", "mã"),
            TokenContextParser.parse("mã ORD-123")
        )
    }

    @Test
    fun trailingSpace_requestsNextWordForPreviousToken() {
        assertEquals(
            TokenContext("", "cảm"),
            TokenContextParser.parse("cảm ")
        )
    }

    @Test
    fun punctuationAfterAWord_leavesNothingToReplace() {
        // Accepting a suggestion for "chào" here would have deleted "hào,".
        listOf("chào,", "chào.", "(chào)", "chào!", "chào, ", "chào. ", "chào\n").forEach { text ->
            assertEquals(text, TokenContext("", null), TokenContextParser.parse(text))
        }
    }

    @Test
    fun currentToken_alwaysEndsAtTheCursor() {
        listOf("(giá", "xin chào b", "\"bạn", "mã #sale", "giá 125.000₫").forEach { text ->
            assert(text.endsWith(TokenContextParser.parse(text).currentToken)) { text }
        }
    }
}
