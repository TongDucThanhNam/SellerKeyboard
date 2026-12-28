package com.terasumi.sellerkeyboard.keyboard

import com.terasumi.sellerkeyboard.ime.EditorInfoPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardStateTest {

    // Mimic Android's InputType constants
    private val TYPE_CLASS_TEXT = 1
    private val TYPE_CLASS_NUMBER = 2

    private val TYPE_TEXT_VARIATION_PASSWORD = 128
    private val TYPE_TEXT_VARIATION_VISIBLE_PASSWORD = 144
    private val TYPE_TEXT_VARIATION_WEB_PASSWORD = 224
    private val TYPE_NUMBER_VARIATION_PASSWORD = 16

    @Test
    fun testIsPasswordInputType_forPasswordFields_returnsTrue() {
        // Text password
        val textPasswordInputType = TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD
        assertTrue(EditorInfoPolicy.fromInputType(textPasswordInputType).isPasswordField)

        // Visible text password
        val visiblePasswordInputType = TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        assertTrue(EditorInfoPolicy.fromInputType(visiblePasswordInputType).isPasswordField)

        // Web password
        val webPasswordInputType = TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_WEB_PASSWORD
        assertTrue(EditorInfoPolicy.fromInputType(webPasswordInputType).isPasswordField)

        // Number password
        val numberPasswordInputType = TYPE_CLASS_NUMBER or TYPE_NUMBER_VARIATION_PASSWORD
        assertTrue(EditorInfoPolicy.fromInputType(numberPasswordInputType).isPasswordField)
    }

    @Test
    fun testIsPasswordInputType_forNonPasswordFields_returnsFalse() {
        // Normal text
        val normalTextInputType = TYPE_CLASS_TEXT
        assertFalse(EditorInfoPolicy.fromInputType(normalTextInputType).isPasswordField)

        // Email address
        val emailInputType = TYPE_CLASS_TEXT or 32 // TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        assertFalse(EditorInfoPolicy.fromInputType(emailInputType).isPasswordField)

        // Normal number
        val normalNumberInputType = TYPE_CLASS_NUMBER
        assertFalse(EditorInfoPolicy.fromInputType(normalNumberInputType).isPasswordField)
    }
}
