package com.terasumi.sellerkeyboard.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageEditorTest {
    @Test
    fun blank_goesApartFromTheWordBeforeIt() {
        assertEquals(TextFieldValue("{{giá}}", TextRange(7)), insertBlank(TextFieldValue(""), "giá"))
        assertEquals(
            TextFieldValue("Dạ {{giá}}", TextRange(10)),
            insertBlank(TextFieldValue("Dạ", TextRange(2)), "giá")
        )
    }

    @Test
    fun blank_replacesTheSelectedText() {
        assertEquals(
            TextFieldValue("Giá {{giá}} ạ", TextRange(11)),
            insertBlank(TextFieldValue("Giá 20k ạ", TextRange(7, 4)), "giá")
        )
    }

    @Test
    fun textThatIsTooLong_isCutButNeverShorterThanItWas() {
        assertEquals("abc", TextFieldValue("abcdef").takeUpTo(3, previousLength = 0).text)
        assertEquals("abcde", TextFieldValue("abcdef").takeUpTo(3, previousLength = 5).text)
    }

    @Test
    fun blanks_areColouredWithoutChangingTheText() {
        val text = "Dạ {{tên khách}} giá {{giá}} ạ"
        val shown = highlightBlanks(text, Color.Blue)
        assertEquals(text, shown.text)
        assertEquals(
            listOf("{{tên khách}}", "{{giá}}"),
            shown.spanStyles.map { text.substring(it.start, it.end) }
        )
    }
}
