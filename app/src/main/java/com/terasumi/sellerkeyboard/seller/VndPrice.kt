package com.terasumi.sellerkeyboard.seller

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Reads a price the way sellers write it: 350000, 350.000, 350,000đ, 350k, 1tr2 or 1,5 triệu.
 * The dong has no smaller unit, so a separator in front of three digits only groups them.
 */
object VndPrice {
    fun parse(text: String): BigDecimal? {
        val value = text.lowercase().replace(UNIT, "").replace(" ", "").replace("\u00A0", "")
        GROUPED.matchEntire(value)?.let { return it.value.filter(Char::isDigit).toBigDecimalOrNull() }
        val short = SHORT.matchEntire(value) ?: return null
        val (whole, fraction, suffix, rest) = short.destructured
        // Either 1,5tr or 1tr5, never both.
        if (fraction.isNotEmpty() && rest.isNotEmpty()) return null
        val scale = if (suffix == "k" || suffix.startsWith("ng")) THOUSAND else MILLION
        val number = "$whole.${fraction + rest}0".toBigDecimal() * scale
        return number.takeIf { it.stripTrailingZeros().scale() <= 0 }?.setScale(0, RoundingMode.UNNECESSARY)
    }

    private val UNIT = Regex("(đ|₫|vnđ|vnd|đồng)\\s*$")
    private val GROUPED = Regex("\\d+|\\d{1,3}([.,]\\d{3})+")
    private val SHORT = Regex("(\\d+)(?:[.,](\\d+))?(k|ngàn|nghìn|triệu|tr)(\\d*)")
    private val THOUSAND = BigDecimal(1_000)
    private val MILLION = BigDecimal(1_000_000)
}
