package com.terasumi.sellerkeyboard.keyboard

import com.terasumi.sellerkeyboard.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class SellerCalculationTest {
    @Test
    fun everyFormula_givesItsAmount() {
        mapOf(
            SellerCalculation.DISCOUNT to listOf("350000", "10") to "315000",
            SellerCalculation.MARKUP to listOf("200000", "50") to "300000",
            SellerCalculation.MARGIN to listOf("200000", "20") to "250000",
            SellerCalculation.PLATFORM_FEE to listOf("1000000", "2.5") to "25000",
            SellerCalculation.SHIPPING to listOf("90000", "3") to "30000",
            SellerCalculation.QUANTITY to listOf("350000", "2") to "700000",
            SellerCalculation.PROFIT to listOf("500000", "300000", "20000", "30000") to "150000"
        ).forEach { (question, expected) ->
            val (calculation, inputs) = question
            val result = calculation.result(inputs)
            assertTrue("$calculation: $result", result is FormulaResult.Amount)
            assertEquals("$calculation", 0, (result as FormulaResult.Amount).value.compareTo(BigDecimal(expected)))
        }
    }

    @Test
    fun missingFields_areNamedAndCostsAreOptional() {
        assertEquals(FormulaResult.Missing(1), SellerCalculation.DISCOUNT.result(listOf("350000", "")))
        assertEquals(FormulaResult.Missing(0), SellerCalculation.DISCOUNT.result(listOf("", "10")))
        val profit = SellerCalculation.PROFIT.result(listOf("500000", "300000", "", ""))
        assertEquals(0, (profit as FormulaResult.Amount).value.compareTo(BigDecimal(200_000)))
    }

    @Test
    fun impossibleInputs_sayWhy() {
        mapOf(
            SellerCalculation.DISCOUNT to listOf("350000", "120") to R.string.formula_discount_too_high,
            SellerCalculation.MARGIN to listOf("200000", "100") to R.string.formula_margin_too_high,
            SellerCalculation.SHIPPING to listOf("90000", "0") to R.string.formula_no_quantity
        ).forEach { (question, reason) ->
            assertEquals(FormulaResult.Impossible(reason), question.first.result(question.second))
        }
    }

    @Test
    fun typing_goesToTheActiveFieldAndReplacesASelectedNumber() {
        val (price, percent) = SellerCalculation.DISCOUNT.fields
        var entry = FormulaEntry(listOf("", ""))
        entry = entry.type("35", price).type("0", price).type(".", price).type("000", price)
        assertEquals(listOf("350000", ""), entry.inputs)
        entry = entry.select(1).type("2", percent).type(".", percent).type("5", percent)
        assertEquals(listOf("350000", "2.5"), entry.inputs)

        entry = entry.select(0)
        assertTrue(entry.isReplacing)
        assertEquals("35000", entry.backspace().inputs[0])
        entry = entry.type("9", price)
        assertEquals("9", entry.inputs[0])
        assertFalse(entry.isReplacing)
    }

    @Test
    fun amounts_followTheField() {
        assertEquals("315.000₫", formatAmount(BigDecimal("315000"), AmountFormat.TEXT))
        assertEquals("-5000", formatAmount(BigDecimal("-5000.4"), AmountFormat.WHOLE))
    }
}
