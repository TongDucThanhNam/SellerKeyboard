package com.terasumi.sellerkeyboard.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.seller.TemplateRenderer

/** The title and the text of a reply on one sheet, with the blanks that can go into it. */
@Composable
internal fun MessageEditor(
    title: String,
    onTitleChange: (String) -> Unit,
    body: String,
    onBodyChange: (String) -> Unit,
    maxBodyLength: Int = Int.MAX_VALUE,
    footer: @Composable ColumnScope.() -> Unit = {}
) {
    // The cursor belongs to the field, while the text belongs to the caller.
    var typed by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(body)) }
    val field = if (typed.text == body) typed else TextFieldValue(body, TextRange(body.length))
    fun change(value: TextFieldValue) {
        // A longer text from elsewhere, such as a restored backup, is kept but cannot grow.
        if (value.text.length > maxOf(maxBodyLength, body.length)) return
        typed = value
        if (value.text != body) onBodyChange(value.text)
    }

    Group {
        FormField(
            label = stringResource(R.string.snippet_title),
            value = title,
            onChange = onTitleChange,
            placeholder = stringResource(R.string.snippet_title_placeholder),
            textStyle = MaterialTheme.typography.titleLarge
        )
        FieldDivider()
        TextField(
            value = field,
            onValueChange = { change(it.takeUpTo(maxBodyLength, body.length)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.snippet_content)) },
            placeholder = { Text(stringResource(R.string.snippet_content_placeholder)) },
            visualTransformation = blankHighlighter(MaterialTheme.colorScheme.primary),
            minLines = BODY_LINES,
            colors = plainFieldColors()
        )
        BlankChips(onInsert = { change(insertBlank(field, it)) })
        footer()
    }
}

/** Blanks are offered by name, so that nobody has to know how they are written. */
@Composable
private fun BlankChips(onInsert: (String) -> Unit) {
    val names = BLANK_NAMES.map { stringResource(it) }
    Text(
        text = stringResource(R.string.blank_insert),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)
    )
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) {
        items(names, key = { it }) { name ->
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable(role = Role.Button) { onInsert(name) }
                    .heightIn(min = 36.dp)
                    .padding(start = 10.dp, end = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val color = MaterialTheme.colorScheme.onSecondaryContainer
                Icon(Icons.Default.Add, null, Modifier.size(16.dp), color)
                Text(name, color = color, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Puts a blank where the cursor is, apart from the word before it, and the cursor after it. */
internal fun insertBlank(value: TextFieldValue, name: String): TextFieldValue {
    val before = value.text.take(value.selection.min)
    val after = value.text.drop(value.selection.max)
    val space = if (before.isEmpty() || before.last().isWhitespace()) "" else " "
    val start = "$before$space{{$name}}"
    return TextFieldValue(start + after, TextRange(start.length))
}

/** Cuts a paste that is too long instead of refusing it. */
internal fun TextFieldValue.takeUpTo(max: Int, previousLength: Int): TextFieldValue {
    val limit = maxOf(max, previousLength)
    if (text.length <= limit) return this
    return TextFieldValue(text.take(limit), TextRange(selection.end.coerceAtMost(limit)))
}

/** The text of a reply with its blanks in [color]. The characters stay the same. */
internal fun highlightBlanks(text: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    TemplateRenderer.blankRanges(text).forEach { range ->
        addStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold), range.first, range.last + 1)
    }
}

@Composable
private fun blankHighlighter(color: Color) = remember(color) {
    VisualTransformation { TransformedText(highlightBlanks(it.text, color), OffsetMapping.Identity) }
}

private const val BODY_LINES = 6
private val BLANK_NAMES = listOf(
    R.string.blank_customer_name,
    R.string.blank_product_name,
    R.string.blank_price,
    R.string.blank_order_id,
    R.string.blank_tracking_code,
    R.string.blank_shipping_date,
    R.string.blank_product_url
)
