package com.terasumi.sellerkeyboard.suggestion

object ProtectedTokenClassifier {
    private val email = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val url = Regex("^(https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE)
    private val phone = Regex("^\\+?[0-9][0-9 .()-]{6,}$")
    private val money = Regex(
        "^(\u20AB|vnd|usd|\\$|\u20AC)?[0-9][0-9.,]*(\u20AB|vnd|usd|k|m)?$",
        RegexOption.IGNORE_CASE
    )
    private val identifier = Regex(
        "^(sku|order|ord|dh|tracking|track|trk|discount|promo|code)[-_:#]?[a-z0-9-]{2,}$",
        RegexOption.IGNORE_CASE
    )
    private const val IDENTIFIER_INITIALS = "sodtpc"
    private val mixedIdentifier = Regex("^(?=.*[a-zA-Z])(?=.*[0-9])[a-zA-Z0-9_-]{4,}$")

    fun isProtected(token: String): Boolean {
        val len = token.length
        if (len == 0) return false
        val first = token[0]
        if (first == '#' || first == '@') return true

        // One scan spares most words the regexes.
        var nonBlank = false
        var hasDigit = false
        var hasAt = false
        var hasDot = false
        for (i in 0 until len) {
            val c = token[i]
            if (!c.isWhitespace()) nonBlank = true
            when {
                c in '0'..'9' -> hasDigit = true
                c == '@' -> hasAt = true
                c == '.' -> hasDot = true
            }
        }
        if (!nonBlank) return false
        if (hasAt && hasDot && email.matches(token)) return true
        if (hasDot && (first == 'h' || first == 'H' || first == 'w' || first == 'W') && url.matches(token)) {
            return true
        }
        // Codes need no digit: "PROMO-SALE".
        if (first.lowercaseChar() in IDENTIFIER_INITIALS && identifier.matches(token)) return true
        if (!hasDigit) return false
        return phone.matches(token) || money.matches(token) || mixedIdentifier.matches(token)
    }
}
