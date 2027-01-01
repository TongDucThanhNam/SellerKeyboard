package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.ime.InputFieldKind
import java.math.BigDecimal
import java.math.RoundingMode

/** How a field wants its numbers. A number field drops the characters that it does not know. */
internal enum class AmountFormat {
    TEXT,
    DECIMAL,
    WHOLE;

    fun format(number: String): String = when (this) {
        TEXT -> formatNumber(number)
        DECIMAL -> number
        WHOLE -> BigDecimal(number).setScale(0, RoundingMode.HALF_UP).toPlainString()
    }

    companion object {
        fun of(kind: InputFieldKind): AmountFormat = when (kind) {
            InputFieldKind.DECIMAL, InputFieldKind.SIGNED_DECIMAL -> DECIMAL
            InputFieldKind.INTEGER, InputFieldKind.SIGNED_NUMBER -> WHOLE
            else -> TEXT
        }
    }
}

/** The general calculator and the seller formulas. As tall as [height], where that fits. */
@Composable
internal fun CalculatorPanel(height: Dp, format: AmountFormat, onInsert: (String) -> Unit) {
    var state by remember { mutableStateOf(CalculatorState()) }
    var formula by remember { mutableStateOf<SellerCalculation?>(null) }
    val selected = formula
    if (selected == null) {
        GeneralCalculator(
            height = height,
            state = { state },
            format = format,
            onStateChange = { state = it },
            onOpenFormulas = { formula = SellerCalculation.DISCOUNT },
            onInsert = onInsert
        )
    } else {
        SellerCalculator(
            height = height,
            calculation = selected,
            format = format,
            onSelect = { formula = it },
            onInsert = onInsert
        )
    }
}

@Composable
private fun GeneralCalculator(
    height: Dp,
    /** Read per key, because several keys can arrive before the next composition. */
    state: () -> CalculatorState,
    format: AmountFormat,
    onStateChange: (CalculatorState) -> Unit,
    onOpenFormulas: () -> Unit,
    onInsert: (String) -> Unit
) {
    val isLandscape = LocalInImeTyping.current.style.isLandscape
    val shown = state()
    val chips: @Composable () -> Unit = {
        PanelChip(stringResource(R.string.calculator_seller), onOpenFormulas)
        val writtenOut = if (shown.hasCalculation && format == AmountFormat.TEXT) shown.writtenOut() else null
        if (writtenOut != null) {
            PanelChip(
                text = stringResource(R.string.calculator_whole),
                onClick = {
                    onInsert(writtenOut)
                    onStateChange(reduceCalculatorState(shown, CalculatorAction.Commit))
                },
                description = stringResource(R.string.calculator_insert_value, writtenOut)
            )
        }
    }
    CalculatorLayout(
        height = height,
        headerHeight = 54.dp,
        header = {
            if (isLandscape) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
                CalculatorDisplay(shown, Modifier.fillMaxWidth().weight(1f))
            } else {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    chips()
                    CalculatorDisplay(shown, Modifier.weight(1f))
                }
            }
        }
    ) { rowPitch ->
        val insert = stringResource(R.string.panel_insert)
        val insertResult = stringResource(R.string.calculator_insert_result)
        val rows = remember(insert, insertResult) { generalRows(insert, insertResult) }
        PanelKeys(
            rows = rows,
            rowPitch = rowPitch,
            onAction = { action ->
                val (step, key) = when (action) {
                    is KeyboardAction.KeyPress -> CalculatorAction.Input to action.key
                    KeyboardAction.Delete -> CalculatorAction.Backspace to ""
                    KeyboardAction.DeleteWord -> CalculatorAction.Clear to ""
                    else -> CalculatorAction.Commit to ""
                }
                val next = reduceCalculatorState(state(), step, key)
                onStateChange(next)
                if (step == CalculatorAction.Commit) next.result?.let { onInsert(format.format(it)) }
            }
        )
    }
}

/** What was typed, and below it the value that the insert key inserts. */
@Composable
private fun CalculatorDisplay(state: CalculatorState, modifier: Modifier) {
    val colors = LocalInImeTyping.current.style.colors
    Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.End) {
        Text(
            text = formatExpression(state.expression),
            color = colors.hintColor,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis
        )
        if (state.hasError) {
            Text(
                text = stringResource(R.string.invalid_expression),
                color = colors.iconColor,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        } else {
            AmountText(
                text = if (state.expression.isEmpty()) "0" else state.result?.let(::formatNumber) ?: "–",
                color = if (state.expression.isEmpty()) colors.hintColor else colors.iconColor,
                maxFontSize = 26.sp
            )
        }
    }
}

/** The numbers above the keys, or next to them where the screen is low. */
@Composable
internal fun CalculatorLayout(
    height: Dp,
    headerHeight: Dp,
    header: @Composable ColumnScope.() -> Unit,
    pad: @Composable (rowPitch: Dp) -> Unit
) {
    if (LocalInImeTyping.current.style.isLandscape) {
        Row(Modifier.fillMaxWidth().height(height)) {
            Column(
                modifier = Modifier.weight(0.45f).fillMaxHeight().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = header
            )
            Box(Modifier.weight(0.55f)) { pad(height / PAD_ROWS) }
        }
    } else {
        Column {
            Column(
                modifier = Modifier.fillMaxWidth().height(headerHeight).padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = header
            )
            pad(((height - headerHeight) / PAD_ROWS).coerceAtLeast(MIN_PAD_PITCH))
        }
    }
}

private fun generalRows(insert: String, insertResult: String): List<List<KeyboardKeyDefinition>> = listOf(
    listOf(padKey("7"), padKey("8"), padKey("9"), operatorKey("÷", "/", listOf("√")), DELETE_KEY),
    listOf(padKey("4"), padKey("5"), padKey("6"), operatorKey("×", "*", listOf("^")), operatorKey("( )", PARENTHESIS_KEY)),
    listOf(padKey("1"), padKey("2"), padKey("3"), operatorKey("−", "-"), operatorKey("%", "%")),
    listOf(padKey("0"), padKey("000"), padKey(",", NumberEntry.DECIMAL_KEY), operatorKey("+", "+"), insertKey(insert, insertResult))
)

internal fun padKey(label: String, value: String = label) = KeyboardKeyDefinition(
    id = "pad-$label",
    label = label,
    contentDescription = label,
    role = KeyboardKeyRole.CHARACTER,
    action = KeyboardAction.KeyPress(value),
    alternatives = emptyList()
)

private fun operatorKey(label: String, value: String, alternatives: List<String> = emptyList()) =
    padKey(label, value).copy(isMuted = true, alternatives = alternatives)

internal fun insertKey(label: String, description: String) = KeyboardKeyDefinition(
    id = "pad-insert",
    label = label,
    contentDescription = description,
    role = KeyboardKeyRole.ENTER,
    action = KeyboardAction.Enter
)

/** Held down, it clears everything. */
internal val DELETE_KEY = KeyboardKeyDefinition(
    id = "pad-delete",
    label = "delete",
    contentDescription = "Delete",
    role = KeyboardKeyRole.DELETE,
    action = KeyboardAction.Delete
)

private const val PAD_ROWS = 4
/** The most that fits under the fields of a formula without making the keyboard taller. */
private val MIN_PAD_PITCH = 38.dp
