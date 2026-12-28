package com.terasumi.sellerkeyboard.keyboard

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.seller.SellerCalculatorEngine
import java.math.BigDecimal

internal enum class FormulaUnit(val maxDigits: Int) { MONEY(12), PERCENT(5), COUNT(6) }

internal class FormulaField(
    @param:StringRes val label: Int,
    val unit: FormulaUnit = FormulaUnit.MONEY,
    /** Counts as nothing while it is empty. */
    val isOptional: Boolean = false
)

internal sealed interface FormulaResult {
    /** [firstEmpty] is the next field to fill in. */
    data class Missing(val firstEmpty: Int) : FormulaResult
    data class Impossible(@param:StringRes val reason: Int) : FormulaResult
    data class Amount(val value: BigDecimal) : FormulaResult
}

internal enum class SellerCalculation(
    @param:StringRes val label: Int,
    @param:StringRes val resultLabel: Int,
    vararg val fields: FormulaField
) {
    DISCOUNT(
        R.string.formula_discount,
        R.string.formula_discounted_price,
        FormulaField(R.string.formula_price),
        FormulaField(R.string.formula_discount_percent, FormulaUnit.PERCENT)
    ),
    MARKUP(
        R.string.formula_markup,
        R.string.formula_selling_price,
        FormulaField(R.string.formula_cost),
        FormulaField(R.string.formula_markup_percent, FormulaUnit.PERCENT)
    ),
    MARGIN(
        R.string.formula_margin,
        R.string.formula_selling_price,
        FormulaField(R.string.formula_cost),
        FormulaField(R.string.formula_margin_percent, FormulaUnit.PERCENT)
    ),
    PLATFORM_FEE(
        R.string.formula_platform_fee,
        R.string.formula_platform_fee,
        FormulaField(R.string.formula_gross),
        FormulaField(R.string.formula_fee_percent, FormulaUnit.PERCENT)
    ),
    SHIPPING(
        R.string.formula_shipping,
        R.string.formula_shipping,
        FormulaField(R.string.formula_shipping_total),
        FormulaField(R.string.formula_quantity_count, FormulaUnit.COUNT)
    ),
    QUANTITY(
        R.string.formula_quantity,
        R.string.formula_total,
        FormulaField(R.string.formula_unit_price),
        FormulaField(R.string.formula_quantity_count, FormulaUnit.COUNT)
    ),
    PROFIT(
        R.string.formula_profit,
        R.string.formula_profit,
        FormulaField(R.string.formula_revenue),
        FormulaField(R.string.formula_product_cost),
        FormulaField(R.string.formula_fee_amount, isOptional = true),
        FormulaField(R.string.formula_shipping_cost, isOptional = true)
    );

    /** [inputs] has one number per field, written with a plain "." or left empty. */
    fun result(inputs: List<String>): FormulaResult {
        val firstEmpty = fields.indices.firstOrNull { inputs[it].isEmpty() && !fields[it].isOptional }
        if (firstEmpty != null) return FormulaResult.Missing(firstEmpty)
        val numbers = inputs.map { it.toBigDecimalOrNull() ?: BigDecimal.ZERO }
        val amount = when (this) {
            DISCOUNT -> SellerCalculatorEngine.discount(numbers[0], numbers[1]).takeIf { it.signum() >= 0 }
                ?: return FormulaResult.Impossible(R.string.formula_discount_too_high)
            MARKUP -> SellerCalculatorEngine.markup(numbers[0], numbers[1])
            MARGIN -> SellerCalculatorEngine.priceForMargin(numbers[0], numbers[1])
                ?: return FormulaResult.Impossible(R.string.formula_margin_too_high)
            PLATFORM_FEE -> SellerCalculatorEngine.platformFee(numbers[0], numbers[1])
            SHIPPING -> SellerCalculatorEngine.shippingPerItem(numbers[0], numbers[1].toInt())
                ?: return FormulaResult.Impossible(R.string.formula_no_quantity)
            QUANTITY -> SellerCalculatorEngine.quantityTotal(numbers[1].toInt(), numbers[0])
                ?: return FormulaResult.Impossible(R.string.formula_no_quantity)
            PROFIT -> SellerCalculatorEngine.profitEstimate(numbers[0], numbers[1], numbers[2], numbers[3])
        }
        return FormulaResult.Amount(amount)
    }
}

/** The fields of one formula and which of them the keys type into. */
internal data class FormulaEntry(
    val inputs: List<String>,
    val active: Int = 0,
    /** The next digit starts the number over, as after selecting all of it. */
    val isReplacing: Boolean = false
) {
    fun type(key: String, field: FormulaField): FormulaEntry {
        if (key == NumberEntry.DECIMAL_KEY && field.unit != FormulaUnit.PERCENT) return this
        val number = if (isReplacing) "" else inputs[active]
        return with(NumberEntry.type(number, key, field.unit.maxDigits))
    }

    fun backspace(): FormulaEntry = with(inputs[active].dropLast(1))

    fun clear(): FormulaEntry = with("")

    fun select(index: Int): FormulaEntry = copy(active = index, isReplacing = true)

    private fun with(number: String) = copy(
        inputs = inputs.mapIndexed { index, input -> if (index == active) number else input },
        isReplacing = false
    )
}

@Composable
internal fun SellerCalculator(
    height: Dp,
    calculation: SellerCalculation,
    format: AmountFormat,
    /** Null leads back to the general calculator. */
    onSelect: (SellerCalculation?) -> Unit,
    onInsert: (String) -> Unit
) {
    var entry by remember(calculation) { mutableStateOf(FormulaEntry(List(calculation.fields.size) { "" })) }
    val result = remember(calculation, entry.inputs) { calculation.result(entry.inputs) }
    val isLandscape = LocalInImeTyping.current.style.isLandscape

    CalculatorLayout(
        height = height,
        headerHeight = PANEL_CHIP_HEIGHT + FIELD_HEIGHT + 10.dp,
        header = {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { PanelChip(stringResource(R.string.calculator), onClick = { onSelect(null) }) }
                items(SellerCalculation.entries, key = SellerCalculation::name) { item ->
                    PanelChip(
                        text = stringResource(item.label),
                        onClick = { onSelect(item) },
                        isSelected = item == calculation
                    )
                }
            }
            calculation.fields.withIndex().chunked(if (isLandscape) 2 else MAX_FIELDS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (index, field) ->
                        FormulaInput(
                            label = stringResource(field.label),
                            value = entry.inputs[index],
                            isActive = index == entry.active,
                            isReplacing = index == entry.active && entry.isReplacing,
                            onClick = { entry = entry.select(index) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    ) { rowPitch ->
        // Reads the entry per key, because several keys can arrive before the next composition.
        val onAction: (KeyboardAction) -> Unit = { action ->
            when (action) {
                is KeyboardAction.KeyPress -> entry = if (action.key == TAB) {
                    entry.select((entry.active + 1) % entry.inputs.size)
                } else {
                    entry.type(action.key, calculation.fields[entry.active])
                }
                KeyboardAction.Delete -> entry = entry.backspace()
                KeyboardAction.DeleteWord -> entry = entry.clear()
                KeyboardAction.Enter -> entry = when (val typed = calculation.result(entry.inputs)) {
                    is FormulaResult.Missing -> entry.select(typed.firstEmpty)
                    is FormulaResult.Impossible -> entry
                    is FormulaResult.Amount -> {
                        onInsert(formatAmount(typed.value, format))
                        // The next product usually has another price and the same percentage.
                        entry.select(0)
                    }
                }
                else -> Unit
            }
        }
        val unit = calculation.fields[entry.active].unit
        Row {
            PanelKeys(
                rows = remember(unit) { digitRows(unit) },
                rowPitch = rowPitch,
                onAction = onAction,
                modifier = Modifier.weight(3f)
            )
            Column(Modifier.weight(2f)) {
                val next = stringResource(R.string.calculator_next)
                PanelKeys(
                    rows = remember(next) { listOf(listOf(nextKey(next), DELETE_KEY)) },
                    rowPitch = rowPitch,
                    onAction = onAction
                )
                FormulaResultText(
                    label = stringResource(calculation.resultLabel),
                    result = result,
                    modifier = Modifier.fillMaxWidth().height(rowPitch * 2)
                )
                val insert = stringResource(R.string.panel_insert)
                val insertResult = stringResource(R.string.calculator_insert_result)
                PanelKeys(
                    rows = remember(insert, insertResult) { listOf(listOf(insertKey(insert, insertResult))) },
                    rowPitch = rowPitch,
                    onAction = onAction
                )
            }
        }
    }
}

@Composable
private fun FormulaInput(
    label: String,
    value: String,
    isActive: Boolean,
    isReplacing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val typing = LocalInImeTyping.current
    val colors = typing.style.colors
    val shape = RoundedCornerShape(10.dp)
    val shown = formatNumber(value.ifEmpty { "0" })
    Column(
        modifier = modifier
            .height(FIELD_HEIGHT)
            .clip(shape)
            .background(colors.spaceBarBackground)
            .border(2.dp, if (isActive) colors.keyActionBackground else Color.Transparent, shape)
            .clickable(role = Role.Button) {
                typing.onKeyDown()
                onClick()
            }
            .semantics(mergeDescendants = true) {
                contentDescription = label
                stateDescription = shown
                selected = isActive
            }
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            color = colors.hintColor,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        AmountText(
            text = shown,
            color = if (value.isEmpty()) colors.hintColor else colors.iconColor,
            maxFontSize = 17.sp,
            modifier = if (isReplacing && value.isNotEmpty()) {
                Modifier.background(colors.keyActionBackground.copy(alpha = 0.25f), RoundedCornerShape(3.dp))
            } else {
                Modifier
            }
        )
    }
}

@Composable
private fun FormulaResultText(label: String, result: FormulaResult, modifier: Modifier) {
    val colors = LocalInImeTyping.current.style.colors
    Column(
        modifier = modifier.padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (result is FormulaResult.Amount) {
            Text(
                text = label,
                color = colors.hintColor,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            AmountText(SellerCalculatorEngine.formatVnd(result.value), colors.iconColor, maxFontSize = 24.sp)
        } else {
            val note = if (result is FormulaResult.Impossible) result.reason else R.string.calculator_estimate_note
            Text(
                text = stringResource(note),
                color = if (result is FormulaResult.Impossible) colors.iconColor else colors.hintColor,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun formatAmount(value: BigDecimal, format: AmountFormat): String {
    val text = SellerCalculatorEngine.formatVnd(value)
    return if (format == AmountFormat.TEXT) text else text.filter { it.isDigit() || it == '-' }
}

private fun digitRows(unit: FormulaUnit): List<List<KeyboardKeyDefinition>> = listOf(
    listOf(padKey("7"), padKey("8"), padKey("9")),
    listOf(padKey("4"), padKey("5"), padKey("6")),
    listOf(padKey("1"), padKey("2"), padKey("3")),
    if (unit == FormulaUnit.PERCENT) {
        listOf(padKey("0"), padKey(",", NumberEntry.DECIMAL_KEY))
    } else {
        listOf(padKey("0"), padKey("00"), padKey("000"))
    }
)

private fun nextKey(label: String) = padKey(label, TAB).copy(isMuted = true)

private const val TAB = "\t"
private const val MAX_FIELDS = 4
private val FIELD_HEIGHT = 48.dp
