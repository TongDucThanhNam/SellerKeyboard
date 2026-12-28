package com.terasumi.sellerkeyboard.clipboard

import com.terasumi.sellerkeyboard.seller.SellerSearchNormalizer

class ClipboardContentPolicy {
    fun normalizeForStorage(text: CharSequence?): String? {
        val normalized = text?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return normalized.take(MAX_STORED_TEXT_LENGTH)
    }

    fun canStore(text: String): Boolean {
        if (secretWords.containsMatchIn(SellerSearchNormalizer.normalize(text))) return false
        return cardNumber.findAll(text).none { hasValidCheckDigit(it.value.filter(Char::isDigit)) }
    }

    /** The Luhn check that every payment card number passes. */
    private fun hasValidCheckDigit(digits: String): Boolean = digits.reversed()
        .mapIndexed { index, char ->
            val digit = char.digitToInt()
            if (index % 2 == 0) digit else (digit * 2).let { if (it > 9) it - 9 else it }
        }
        .sum() % 10 == 0

    private companion object {
        private const val MAX_STORED_TEXT_LENGTH = 1_000

        // Matched against text without marks.
        private val secretWords = Regex(
            "\\b(password|passcode|otp|cvv|verification code|mat khau|ma xac thuc|ma pin)\\b"
        )

        // One number as printed on a card. An order message also holds a phone number, a price and
        // a house number, so counting all its digits together would drop most orders.
        private val cardNumber = Regex(
            "(?<![\\p{L}\\d])" +
                "(?:\\d{13,19}|\\d{4}([ -])\\d{4}\\1\\d{4}\\1\\d{1,7}|\\d{4}[ -]\\d{6}[ -]\\d{5})" +
                "(?![\\p{L}\\d])"
        )
    }
}
