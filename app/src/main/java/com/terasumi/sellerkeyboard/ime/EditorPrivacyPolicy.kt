package com.terasumi.sellerkeyboard.ime

/**
 * A fail-closed capability decision shared by every context-bearing IME feature.
 * Feature code consumes these capabilities instead of independently interpreting
 * EditorInfo flags.
 */
data class EditorPrivacyPolicy(
    val isSensitive: Boolean,
    /** The value itself is a secret. Private profiles are sensitive without being secret. */
    val isSecret: Boolean,
    val canReadSurroundingText: Boolean,
    val canOfferCandidates: Boolean,
    val canLearn: Boolean,
    val canCaptureClipboard: Boolean,
    val canOfferClipboard: Boolean,
    val canUseSellerTools: Boolean,
    val canUseVoice: Boolean,
    val canUseTranslation: Boolean,
    val canCommitRichContent: Boolean,
    val canUseInlineAutofill: Boolean
) {
    companion object {
        fun resolve(
            isPassword: Boolean,
            isAuthenticationValue: Boolean = false,
            writingToolsEnabled: Boolean = true,
            isPrivateProfile: Boolean = false,
            hasEditor: Boolean = true,
            /** False when the editor asks not to be learned from, like an incognito tab. */
            allowsLearning: Boolean = true,
            /** False when the editor asks for no word suggestions. */
            allowsSuggestions: Boolean = true
        ): EditorPrivacyPolicy {
            val secret = isPassword || isAuthenticationValue
            val sensitive = secret || isPrivateProfile
            val open = hasEditor && !sensitive

            return EditorPrivacyPolicy(
                isSensitive = sensitive,
                isSecret = secret,
                canReadSurroundingText = open,
                canOfferCandidates = open && allowsSuggestions,
                canLearn = open && allowsLearning,
                canCaptureClipboard = open && allowsLearning,
                canOfferClipboard = open,
                canUseSellerTools = open,
                canUseVoice = open,
                // Android 16 turns writing tools off for every field that is not plain text, so
                // it says nothing about secrets: only text written by a model stays out.
                canUseTranslation = open && writingToolsEnabled,
                canCommitRichContent = open,
                // Android inline autofill does not reveal hidden values until
                // the user explicitly selects a system-owned suggestion.
                canUseInlineAutofill = hasEditor
            )
        }
    }
}
