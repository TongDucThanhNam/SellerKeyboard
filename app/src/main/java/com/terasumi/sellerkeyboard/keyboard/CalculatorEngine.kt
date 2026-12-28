package com.terasumi.sellerkeyboard.keyboard

import com.terasumi.sellerkeyboard.seller.SellerCalculatorEngine
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.pow
import kotlin.math.sqrt

internal enum class CalculatorAction {
    Input,
    Backspace,
    Clear,
    Commit
}

/**
 * [expression] is written with + - * / ^ √ % ( ) and a plain "." for decimals, whatever the keys
 * and the display show.
 */
internal data class CalculatorState(
    val expression: String = "",
    val hasError: Boolean = false,
    /** The result was used. An operator goes on from it, and a digit starts over. */
    val isCommitted: Boolean = false
) {
    /** Without what still waits for a number, so that there is a result while typing. */
    private val finished: String
        get() = expression.trimEnd { it in "+-*/^√(." }

    /** The value of what has been typed so far, or null when it has none, as with 5 ÷ 0. */
    val result: String? get() = evaluateExpression(finished)

    /** There is more to show than the number itself. */
    val hasCalculation: Boolean get() = finished.drop(1).any { it in "+-*/^%" } || '√' in finished

    /** The calculation and its result as text for a chat, such as 2 × 350.000 = 700.000. */
    fun writtenOut(): String? {
        val open = finished.count { it == '(' } - finished.count { it == ')' }
        return result?.let { "${formatExpression(finished + ")".repeat(open))} = ${formatNumber(it)}" }
    }
}

internal fun reduceCalculatorState(
    state: CalculatorState,
    action: CalculatorAction,
    value: String = ""
): CalculatorState = when (action) {
    CalculatorAction.Input -> {
        val text = when {
            !state.isCommitted -> state.expression
            value in BINARY_OPERATORS || value == "%" -> state.result.orEmpty().let {
                if (it.startsWith("-") && value == "^") "($it)" else it
            }
            else -> ""
        }
        CalculatorState(appendKey(text, value).takeIf { it.length <= MAX_LENGTH } ?: text)
    }
    CalculatorAction.Backspace -> CalculatorState(state.expression.dropLast(1))
    CalculatorAction.Clear -> CalculatorState()
    CalculatorAction.Commit -> if (state.result == null) {
        state.copy(hasError = true)
    } else {
        state.copy(hasError = false, isCommitted = true)
    }
}

/** Adds a key and keeps the expression well-formed: 5 × then + becomes 5 +, and 2 ( becomes 2 × (. */
private fun appendKey(text: String, key: String): String {
    val last = text.lastOrNull()
    val endsWithNumber = last != null && (last in '0'..'9' || last == '.')
    val endsWithValue = endsWithNumber || last == ')' || last == '%'
    return when (key) {
        in BINARY_OPERATORS -> appendOperator(text, key)
        "%" -> if (endsWithNumber || last == ')') text.removeSuffix(".") + key else text
        "√" -> if (endsWithValue) "$text*√" else "$text√"
        PARENTHESIS_KEY -> when {
            !endsWithValue -> "$text("
            text.count { it == '(' } > text.count { it == ')' } -> text.removeSuffix(".") + ")"
            else -> "$text*("
        }
        else -> {
            val base = if (endsWithValue && !endsWithNumber) "$text*" else text
            val number = base.takeLastWhile { it in '0'..'9' || it == '.' }
            base.dropLast(number.length) + NumberEntry.type(number, key)
        }
    }
}

private fun appendOperator(text: String, operator: String): String {
    val value = text.trimEnd { it in "+-*/^." }
    return when {
        operator == "-" && (text.isEmpty() || text.last() in "*/^(") -> "$text-"
        value.isEmpty() || value.last() in "(√" -> text
        else -> value + operator
    }
}

/** Types digits into a number that is written with a plain "." for decimals. */
internal object NumberEntry {
    const val DECIMAL_KEY = "."

    fun type(number: String, key: String, maxDigits: Int = MAX_DIGITS): String = when {
        key == DECIMAL_KEY -> if (DECIMAL_KEY in number) number else number.ifEmpty { "0" } + DECIMAL_KEY
        key.isEmpty() || key.any { it !in '0'..'9' } -> number
        number.isEmpty() || number == "0" -> key.trimStart('0').ifEmpty { "0" }
        number.count { it != '.' } + key.length > maxDigits -> number
        else -> number + key
    }

    private const val MAX_DIGITS = 15
}

/** Reads 1250000.5 as 1.250.000,5, the way prices are written in Vietnam. */
internal fun formatNumber(number: String): String {
    val whole = number.substringBefore('.')
    val sign = if (whole.startsWith('-')) "-" else ""
    val grouped = sign + SellerCalculatorEngine.groupThousands(whole.removePrefix("-"))
    return if ('.' in number) "$grouped,${number.substringAfter('.')}" else grouped
}

internal fun formatExpression(expression: String): String = buildString {
    TOKEN.findAll(expression).forEach { match ->
        val token = match.value
        val isSign = token == "-" && (match.range.first == 0 || expression[match.range.first - 1] in "+-*/^(√")
        append(
            when {
                token[0] in '0'..'9' -> formatNumber(token)
                isSign || token !in SPACED_OPERATORS -> token
                else -> " ${SPACED_OPERATORS.getValue(token)} "
            }
        )
    }
}

/** The value of a complete expression, or null for one that has none. */
internal fun evaluateExpression(expression: String): String? {
    val value = try {
        ExpressionParser(expression).parse()
    } catch (_: ArithmeticException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    }
    val rounded = value.setScale(DECIMALS, RoundingMode.HALF_UP)
    return when {
        rounded.signum() == 0 -> "0"
        rounded.precision() - rounded.scale() > MAX_WHOLE_DIGITS -> null
        else -> rounded.stripTrailingZeros().toPlainString()
    }
}

/**
 * A percentage is taken of what stands before the plus or minus, as on a pocket calculator:
 * 350000 - 10% is 315000. Elsewhere it is a hundredth: 350000 * 10% is 35000.
 */
private class ExpressionParser(private val text: String) {
    private class Term(val amount: BigDecimal, val isPercent: Boolean = false)

    private var position = 0

    fun parse(): BigDecimal = sum().also { require(position == text.length) }

    private fun sum(): BigDecimal {
        var total = product().amount
        while (true) {
            val isPlus = take('+')
            if (!isPlus && !take('-')) return total
            val term = product()
            val amount = if (term.isPercent) total.multiply(term.amount, PRECISION) else term.amount
            total = if (isPlus) total.add(amount, PRECISION) else total.subtract(amount, PRECISION)
        }
    }

    private fun product(): Term {
        var term = signed()
        while (true) {
            term = when {
                take('*') -> Term(term.amount.multiply(signed().amount, PRECISION))
                take('/') -> Term(term.amount.divide(signed().amount, PRECISION))
                else -> return term
            }
        }
    }

    private fun signed(): Term = if (take('-')) Term(signed().amount.negate()) else power()

    private fun power(): Term {
        val base = root()
        return if (take('^')) Term(raise(base.amount, signed().amount)) else base
    }

    private fun root(): Term =
        if (take('√')) Term(sqrt(root().amount.toDouble()).toBigDecimal()) else percentage()

    private fun percentage(): Term {
        val number = number()
        return if (take('%')) Term(number.divide(HUNDRED, PRECISION), isPercent = true) else Term(number)
    }

    private fun number(): BigDecimal {
        if (take('(')) {
            val inner = sum()
            require(take(')') || position == text.length)
            return inner
        }
        val start = position
        while (position < text.length && (text[position] in '0'..'9' || text[position] == '.')) position++
        return BigDecimal(text.substring(start, position))
    }

    private fun raise(base: BigDecimal, exponent: BigDecimal): BigDecimal {
        val isWhole = exponent.signum() == 0 || exponent.stripTrailingZeros().scale() <= 0
        return if (isWhole && exponent.abs() <= MAX_EXPONENT) {
            base.pow(exponent.toInt(), PRECISION)
        } else {
            base.toDouble().pow(exponent.toDouble()).toBigDecimal()
        }
    }

    private fun take(symbol: Char): Boolean {
        val isNext = position < text.length && text[position] == symbol
        if (isNext) position++
        return isNext
    }
}

/** One key that opens or closes, whichever fits. */
internal const val PARENTHESIS_KEY = "()"
private const val MAX_LENGTH = 120
private const val DECIMALS = 8
private const val MAX_WHOLE_DIGITS = 18
private val PRECISION = MathContext(34, RoundingMode.HALF_UP)
private val HUNDRED = BigDecimal(100)
private val MAX_EXPONENT = BigDecimal(999)
private val BINARY_OPERATORS = setOf("+", "-", "*", "/", "^")
private val SPACED_OPERATORS = mapOf("+" to "+", "-" to "-", "*" to "×", "/" to "÷")
private val TOKEN = Regex("[0-9][0-9.]*|.")
