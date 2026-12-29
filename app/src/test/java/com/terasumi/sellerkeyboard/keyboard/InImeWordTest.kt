package com.terasumi.sellerkeyboard.keyboard

import com.terasumi.sellerkeyboard.suggestion.TestEnglishWords
import com.terasumi.sellerkeyboard.vietnamese.TelexEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class InImeWordTest {
    private val word = InImeWord(TelexEngine({ TestEnglishWords.words }))

    private fun type(keys: String, start: String = "") = keys.fold(start) { text, key ->
        if (key == ' ') word.finish(text) + " " else word.type(text, key.toString())
    }

    @Test
    fun vietnameseAndEnglish_areTypedLikeInAChat() {
        assertEquals("cà phê hộp ", type("caf phee hoopj "))
        assertEquals("coffee office box ", type("coffee office box "))
        assertEquals("box, 2 áo", type("box, 2 aso"))
    }

    @Test
    fun aWordChangedInTheMeantime_isContinuedFromItsText() {
        assertEquals("giá", type("s", start = "gia"))
        assertEquals("họp", type("hopj"))
        assertEquals("học", type("c", start = "họ"))
    }
}
