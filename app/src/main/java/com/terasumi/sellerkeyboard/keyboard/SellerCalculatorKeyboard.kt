package com.terasumi.sellerkeyboard.keyboard

import android.content.ClipData
import android.content.ClipboardManager
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.seller.SellerCalculatorEngine
import java.math.BigDecimal

private enum class SellerCalculation(@param:StringRes val label: Int, @param:StringRes vararg val fields: Int) {
    DISCOUNT(R.string.formula_discount, R.string.formula_price, R.string.formula_discount_percent),
    MARKUP(R.string.formula_markup, R.string.formula_cost, R.string.formula_markup_percent),
    MARGIN(R.string.formula_margin, R.string.formula_cost, R.string.formula_margin_percent),
    PLATFORM_FEE(R.string.formula_platform_fee, R.string.formula_gross, R.string.formula_fee_percent),
    SHIPPING(R.string.formula_shipping, R.string.formula_shipping_total, R.string.formula_quantity_count),
    QUANTITY(R.string.formula_quantity, R.string.formula_unit_price, R.string.formula_quantity_count),
    PROFIT(
        R.string.formula_profit,
        R.string.formula_revenue,
        R.string.formula_product_cost,
        R.string.formula_fee_amount,
        R.string.formula_shipping_cost
    );

    fun result(inputs: List<BigDecimal>): BigDecimal? = when (this) {
        DISCOUNT -> SellerCalculatorEngine.discount(inputs[0], inputs[1])
        MARKUP -> SellerCalculatorEngine.markup(inputs[0], inputs[1])
        MARGIN -> SellerCalculatorEngine.priceForMargin(inputs[0], inputs[1])
        PLATFORM_FEE -> SellerCalculatorEngine.platformFee(inputs[0], inputs[1])
        SHIPPING -> SellerCalculatorEngine.shippingPerItem(inputs[0], inputs[1].toInt())
        QUANTITY -> SellerCalculatorEngine.quantityTotal(inputs[1].toInt(), inputs[0])
        PROFIT -> SellerCalculatorEngine.profitEstimate(inputs[0], inputs[1], inputs[2], inputs[3])
    }
}

@Composable
fun CalculatorHub(
    myColor: KeyboardColors,
    isLandscape: Boolean,
    formulaHeight: Dp,
    onAction: (KeyboardAction) -> Unit
) {
    var sellerMode by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = !sellerMode, onClick = { sellerMode = false }, label = { Text(stringResource(R.string.calculator_general)) })
            FilterChip(selected = sellerMode, onClick = { sellerMode = true }, label = { Text(stringResource(R.string.calculator_seller)) })
        }
        if (sellerMode) {
            Box(modifier = Modifier.height(formulaHeight)) {
                SellerCalculatorKeyboard(onInsert = { onAction(KeyboardAction.KeyPress(it)) })
            }
        } else {
            CalculatorKeyboard(myColor = myColor, isLandscape = isLandscape, onAction = onAction)
        }
    }
}

@Composable
private fun SellerCalculatorKeyboard(onInsert: (String) -> Unit) {
    var calculation by remember { mutableStateOf(SellerCalculation.DISCOUNT) }
    val inputs = remember { mutableStateListOf("", "", "", "") }
    var editedField by remember { mutableStateOf<Int?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        editedField?.let { index ->
            val label = stringResource(calculation.fields[index])
            InImeTextField(
                value = inputs[index],
                label = label,
                accessibilityLabel = label,
                onClick = {},
                modifier = Modifier.fillMaxWidth()
            )
            CompactInImeTextKeypad(
                value = { inputs[index] },
                onValueChange = { next ->
                    inputs[index] = next
                    result = null
                },
                onDone = { editedField = null },
                isNumeric = true
            )
            return@Column
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(SellerCalculation.entries, key = SellerCalculation::name) { item ->
                FilterChip(
                    selected = calculation == item,
                    onClick = {
                        calculation = item
                        result = null
                    },
                    label = { Text(stringResource(item.label)) }
                )
            }
        }
        calculation.fields.indices.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { index ->
                    val label = stringResource(calculation.fields[index])
                    InImeTextField(
                        value = inputs[index],
                        label = label,
                        accessibilityLabel = label,
                        onClick = { editedField = index },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        val numbers = calculation.fields.indices.mapNotNull { index ->
            inputs[index].toBigDecimalOrNull()?.takeIf { it >= BigDecimal.ZERO }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { result = calculation.result(numbers)?.let(SellerCalculatorEngine::formatVnd) },
                enabled = numbers.size == calculation.fields.size
            ) { Text(stringResource(R.string.calculator_calculate)) }
            result?.let { output ->
                Button(
                    onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Seller calculation", output))
                    }
                ) { Text(stringResource(R.string.panel_copy)) }
                Button(onClick = { onInsert(output) }) {
                    Text(stringResource(R.string.calculator_insert_value, output))
                }
            }
        }
        Text(
            text = stringResource(R.string.calculator_estimate_note),
            style = MaterialTheme.typography.bodySmall
        )
    }
}
