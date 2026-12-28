package com.terasumi.sellerkeyboard.keyboard

import com.terasumi.sellerkeyboard.ime.InputFieldKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorEngineTest {
    @Test
    fun evaluateExpression_followsTheUsualOrder() {
        mapOf(
            "1+2" to "3",
            "10/4" to "2.5",
            "2+3*4" to "14",
            "(2+3)*4" to "20",
            "√9" to "3",
            "2^3^2" to "512",
            "-2^2" to "-4",
            "5*-3" to "-15",
            "2^-1" to "0.5",
            "0.1+0.2" to "0.3",
            "10/3" to "3.33333333",
            "350000*3+30000" to "1080000",
            "(1+2" to "3"
        ).forEach { (expression, expected) -> assertEquals(expression, expected, evaluateExpression(expression)) }
    }

    @Test
    fun percent_isTakenOfTheAmountBeforePlusAndMinus() {
        mapOf(
            "350000-10%" to "315000",
            "350000+8%" to "378000",
            "350000-10%-5%" to "299250",
            "350000*10%" to "35000",
            "100000+350000*10%" to "135000",
            "50%" to "0.5"
        ).forEach { (expression, expected) -> assertEquals(expression, expected, evaluateExpression(expression)) }
    }

    @Test
    fun evaluateExpression_returnsNullWithoutAValue() {
        listOf("", "1+", "5/0", "√-1", "0^-1", "1..2", "2)", "abc", "9^999").forEach {
            assertNull(it, evaluateExpression(it))
        }
    }

    @Test
    fun typing_keepsTheExpressionWellFormed() {
        mapOf(
            listOf("5", "*", "+", "2") to "5+2",
            listOf("5", "*", "-", "2") to "5*-2",
            listOf("+", "5") to "5",
            listOf("-", "5") to "-5",
            listOf("0", "0", "5") to "5",
            listOf("000") to "0",
            listOf(".", "5", ".", "5") to "0.55",
            listOf("5", ".", "+", "1") to "5+1",
            listOf("2", "()", "3", "()", "4") to "2*(3)*4",
            listOf("9", "√", "4") to "9*√4",
            listOf("%", "5", "%", "%", "3") to "5%*3"
        ).forEach { (keys, expected) -> assertEquals("$keys", expected, type(*keys.toTypedArray()).expression) }
    }

    @Test
    fun result_isThereWhileTyping() {
        assertNull(CalculatorState().result)
        assertEquals("350000", type("350", "000").result)
        assertEquals("350000", type("350", "000", "*").result)
        assertEquals("700000", type("350", "000", "*", "2").result)
        assertFalse(type("350", "000", "*").hasCalculation)
        assertTrue(type("350", "000", "*", "2").hasCalculation)
    }

    @Test
    fun commit_withoutAResultIsAnErrorUntilTheNextKey() {
        val failed = reduceCalculatorState(type("5", "/", "0"), CalculatorAction.Commit)
        assertTrue(failed.hasError)
        assertFalse(failed.isCommitted)
        assertFalse(reduceCalculatorState(failed, CalculatorAction.Backspace).hasError)
        assertEquals("5/", reduceCalculatorState(failed, CalculatorAction.Backspace).expression)
    }

    @Test
    fun afterCommit_anOperatorGoesOnAndADigitStartsOver() {
        val committed = reduceCalculatorState(type("2", "*", "3"), CalculatorAction.Commit)
        assertEquals("6+1", type("+", "1", from = committed).expression)
        assertEquals("1", type("1", from = committed).expression)
        assertEquals("", reduceCalculatorState(committed, CalculatorAction.Clear).expression)
    }

    @Test
    fun numbers_areWrittenAsInVietnam() {
        assertEquals("1.250.000,5", formatNumber("1250000.5"))
        assertEquals("-50.000", formatNumber("-50000"))
        assertEquals("999", formatNumber("999"))
        assertEquals("-350.000 × (2 + 3) - 10%", formatExpression("-350000*(2+3)-10%"))
        assertEquals("2 × 350.000 = 700.000", type("2", "*", "350000").writtenOut())
        assertEquals("2 × (3 + 4) = 14", type("2", "()", "3", "+", "4", "*").writtenOut())
    }

    @Test
    fun numberFields_getOnlyWhatTheyAccept() {
        assertEquals("700.000,5", AmountFormat.of(InputFieldKind.TEXT).format("700000.5"))
        assertEquals("700000.5", AmountFormat.of(InputFieldKind.DECIMAL).format("700000.5"))
        assertEquals("700001", AmountFormat.of(InputFieldKind.INTEGER).format("700000.5"))
    }

    private fun type(vararg keys: String, from: CalculatorState = CalculatorState()): CalculatorState =
        keys.fold(from) { state, key -> reduceCalculatorState(state, CalculatorAction.Input, key) }
}
