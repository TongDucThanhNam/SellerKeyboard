package com.terasumi.sellerkeyboard.seller

import java.text.Normalizer
import java.util.Locale

object SellerSearchNormalizer {
    private val MARKS = Regex("\\p{M}+")
    private val SPACES = Regex("\\s+")

    fun normalize(value: String): String = Normalizer
        .normalize(value.lowercase(Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD)
        .replace(MARKS, "")
        .replace(SPACES, " ")
        .trim()

    fun matches(template: SellerReplyTemplate, query: String): Boolean {
        val needle = normalize(query)
        if (needle.isEmpty()) return true
        return listOfNotNull(
            template.title,
            template.body,
            template.category,
            template.shortcut,
            template.tags.joinToString(" ")
        ).any { needle in normalize(it) }
    }
}
