package com.terasumi.sellerkeyboard.keyboard

/** Characters offered by holding a key. */
object KeyAlternativeMap {
    private val alternatives = mapOf(
        "a" to listOf("á", "à", "ả", "ã", "ạ", "ă", "â"),
        "d" to listOf("đ"),
        "e" to listOf("é", "è", "ẻ", "ẽ", "ẹ", "ê"),
        "i" to listOf("í", "ì", "ỉ", "ĩ", "ị"),
        "o" to listOf("ó", "ò", "ỏ", "õ", "ọ", "ô", "ơ"),
        "u" to listOf("ú", "ù", "ủ", "ũ", "ụ", "ư"),
        "y" to listOf("ý", "ỳ", "ỷ", "ỹ", "ỵ"),
        "." to listOf(",", "?", "!", ":", ";", "…"),
        "," to listOf("@", "/", "-", "_"),
        "-" to listOf("–", "—", "_"),
        "'" to listOf("‘", "’", "\""),
        "/" to listOf("\\", "|"),
        "$" to listOf("₫", "€", "£", "¥"),
        "₫" to listOf("$", "€", "£", "¥"),
        "0" to listOf("°"),
        "%" to listOf("‰"),
        "?" to listOf("¿"),
        "!" to listOf("¡")
    )

    private val digits = mapOf(
        "q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5",
        "y" to "6", "u" to "7", "i" to "8", "o" to "9", "p" to "0"
    )

    private val symbols = mapOf(
        "q" to "%", "w" to "\\", "e" to "|", "r" to "=", "t" to "[",
        "y" to "]", "u" to "<", "i" to ">", "o" to "{", "p" to "}",
        "a" to "@", "s" to "#", "d" to "₫", "f" to "_", "g" to "&",
        "h" to "-", "j" to "+", "k" to "(", "l" to ")",
        "z" to "*", "x" to "\"", "c" to "'", "v" to ":", "b" to ";",
        "n" to "!", "m" to "?"
    )

    /** Zero-allocation check for whether holding [key] offers accent/symbol alternatives. */
    fun hasAlternatives(key: String): Boolean =
        key.length == 1 && alternatives.containsKey(key[0].lowercaseChar().toString()) ||
            (key.length != 1 && alternatives.containsKey(key.lowercase()))

    fun forKey(key: String): List<String> {
        val lower = key.lowercase()
        val values = alternatives[lower].orEmpty()
        return if (key.any(Char::isUpperCase)) {
            values.map(String::uppercase)
        } else {
            values
        }
    }

    /** The symbol printed small on a letter key, or its digit when there is no number row. */
    fun hintFor(key: String, hasNumberRow: Boolean): String? {
        val lower = key.lowercase()
        return (if (hasNumberRow) null else digits[lower]) ?: symbols[lower]
    }
}
