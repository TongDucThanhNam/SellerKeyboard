package com.terasumi.sellerkeyboard.ime

import org.junit.Assert.assertEquals
import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorInfoPolicyTest {
    private val typeClassText = 1
    private val typeClassNumber = 2
    private val typeClassPhone = 3
    private val typeClassDatetime = 4

    private val textVariationUri = 16
    private val textVariationEmailAddress = 32
    private val textVariationPassword = 128
    private val textVariationVisiblePassword = 144
    private val textVariationWebEmailAddress = 208
    private val textVariationWebPassword = 224
    private val numberVariationPassword = 16

    @Test
    fun passwordFields_areSensitiveAndDisableImeFeatures() {
        val inputTypes = listOf(
            typeClassText or textVariationPassword,
            typeClassText or textVariationVisiblePassword,
            typeClassText or textVariationWebPassword,
            typeClassNumber or numberVariationPassword
        )

        inputTypes.forEach { inputType ->
            val policy = EditorInfoPolicy.fromInputType(inputType)

            assertTrue(policy.isPasswordField)
            assertTrue(policy.isSensitiveField)
            assertFalse(policy.canUseTelex)
            assertFalse(policy.canAutoCapitalize)
            assertFalse(policy.canShowClipboard)
            assertFalse(policy.canUseVoiceTyping)
            assertTrue(policy.canUseInlineAutofill)
        }
    }

    @Test
    fun uriField_isNotMisclassifiedAsNumberPassword() {
        val policy = EditorInfoPolicy.fromInputType(typeClassText or textVariationUri)

        assertTrue(policy.isUrlField)
        assertFalse(policy.isPasswordField)
        assertFalse(policy.isSensitiveField)
        assertFalse(policy.canUseTelex)
    }

    @Test
    fun emailFields_areClassifiedAndDoNotUseTelex() {
        val emailPolicy = EditorInfoPolicy.fromInputType(typeClassText or textVariationEmailAddress)
        val webEmailPolicy = EditorInfoPolicy.fromInputType(typeClassText or textVariationWebEmailAddress)

        assertTrue(emailPolicy.isEmailField)
        assertTrue(webEmailPolicy.isEmailField)
        assertFalse(emailPolicy.canUseTelex)
        assertFalse(webEmailPolicy.canUseTelex)
        assertTrue(emailPolicy.canShowClipboard)
    }

    @Test
    fun normalTextField_allowsTextFeatures() {
        val policy = EditorInfoPolicy.fromInputType(typeClassText)

        assertTrue(policy.canUseTelex)
        assertTrue(policy.canShowClipboard)
        assertTrue(policy.canUseVoiceTyping)
        assertTrue(policy.canUseInlineAutofill)
    }

    @Test
    fun numericPhoneAndDateFields_switchKeyboardToNumbers() {
        listOf(typeClassNumber, typeClassPhone, typeClassDatetime).forEach { inputType ->
            val policy = EditorInfoPolicy.fromInputType(inputType)

            assertTrue(policy.isNumericField)
            assertFalse(policy.canUseTelex)
        }
    }

    @Test
    fun privateProfile_onlyKeepsPlainTyping() {
        val policy = EditorInfoPolicy.fromInputType(inputType = typeClassText, isPrivateProfile = true)

        assertTrue(policy.isSensitiveField)
        assertTrue(policy.canUseTelex)
        assertTrue(policy.canAutoCapitalize)
        assertFalse(policy.canShowClipboard)
        assertFalse(policy.canUseVoiceTyping)
        assertTrue(policy.canUseInlineAutofill)
    }

    /** What a number field looks like on Android 16, where only plain text keeps writing tools. */
    @Test
    fun numberFieldWithoutWritingTools_isNotASecret() {
        val policy = EditorInfoPolicy.fromInputType(inputType = typeClassNumber, writingToolsEnabled = false)

        assertFalse(policy.isSensitiveField)
        assertTrue(policy.canShowClipboard)
        assertTrue(policy.privacy.canUseSellerTools)
    }

    @Test
    fun editorFlags_areRespected() {
        val noSuggestions = EditorInfoPolicy.fromInputType(typeClassText or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        assertFalse(noSuggestions.privacy.canOfferCandidates)
        assertTrue(noSuggestions.canUseTelex)

        val incognito = EditorInfoPolicy.fromInputType(
            typeClassText,
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        )
        assertFalse(incognito.canCaptureClipboard)
        assertTrue(incognito.canShowClipboard)
        assertTrue(incognito.canUseTelex)

        val asciiOnly = EditorInfoPolicy.fromInputType(typeClassText, imeOptions = EditorInfo.IME_FLAG_FORCE_ASCII)
        assertFalse(asciiOnly.canUseTelex)
        assertTrue(asciiOnly.privacy.canOfferClipboard)
    }
}
