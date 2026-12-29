package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/** A key with the area it is drawn in and the larger area whose touches belong to it. */
@Immutable
internal data class KeyBounds(
    val key: KeyboardKeyDefinition,
    val visual: Rect,
    val touch: Rect
)

/** Sizes in pixels. A pitch is the distance between two rows or columns, gap included. */
@Immutable
internal data class KeyboardDimensions(
    val width: Float,
    val rowPitch: Float,
    val numberRowPitch: Float,
    val horizontalGap: Float,
    val verticalGap: Float,
    /** Empty room below the last row that still belongs to its keys. */
    val bottomMargin: Float = 0f
)

/**
 * Places the keys of one layout. Touch areas tile the whole surface, so a finger that lands
 * between two keys, or in the margin next to "a" and "l", still types the nearest one. The gap
 * below a key is all its own: fingers land lower than people aim, not higher.
 */
@Immutable
internal data class KeyboardGeometry(
    val width: Float,
    val height: Float,
    val rows: List<List<KeyBounds>>
) {
    val keys: List<KeyBounds> = rows.flatten()
    val isPad: Boolean = rows.all { it.size <= MAX_PAD_COLUMNS }

    fun keyAt(position: Offset): KeyBounds? {
        if (position.y < 0f || position.y >= height) return null
        val row = rows.firstOrNull { it.isNotEmpty() && position.y < it.first().touch.bottom }
            ?: return null
        return row.firstOrNull { position.x < it.touch.right } ?: row.last()
    }

    companion object {
        fun resolve(
            rows: List<List<KeyboardKeyDefinition>>,
            dimensions: KeyboardDimensions
        ): KeyboardGeometry {
            val columns = columnCount(rows)
            var top = 0f
            val placed = rows.mapIndexed { index, row ->
                val pitch = if (row.isNumberRow() && rows.size > MAIN_ROWS) {
                    dimensions.numberRowPitch
                } else {
                    dimensions.rowPitch
                }
                val touchTop = if (index == 0) 0f else top + dimensions.verticalGap / 2f
                val touchBottom = top + pitch +
                    if (index == rows.lastIndex) dimensions.bottomMargin else dimensions.verticalGap / 2f
                placeRow(row, columns, top, top + pitch, touchTop, touchBottom, dimensions).also { top += pitch }
            }
            return KeyboardGeometry(dimensions.width, top + dimensions.bottomMargin, placed)
        }

        fun height(rows: List<List<KeyboardKeyDefinition>>, rowPitch: Float, numberRowPitch: Float): Float {
            val hasNumberRow = rows.size > MAIN_ROWS && rows.first().isNumberRow()
            return if (hasNumberRow) numberRowPitch + (rows.size - 1) * rowPitch else rows.size * rowPitch
        }

        private fun placeRow(
            row: List<KeyboardKeyDefinition>,
            columns: Float,
            top: Float,
            bottom: Float,
            touchTop: Float,
            touchBottom: Float,
            dimensions: KeyboardDimensions
        ): List<KeyBounds> {
            val units = keyUnits(row, columns)
            val unit = dimensions.width / columns
            var left = (columns - units.sum()) / 2f * unit
            return row.mapIndexed { index, key ->
                val right = left + units[index] * unit
                val visual = Rect(
                    left + dimensions.horizontalGap / 2f,
                    top + dimensions.verticalGap / 2f,
                    right - dimensions.horizontalGap / 2f,
                    bottom - dimensions.verticalGap / 2f
                )
                val touch = Rect(
                    if (index == 0) 0f else left,
                    touchTop,
                    if (index == row.lastIndex) dimensions.width else right,
                    touchBottom
                )
                left = right
                KeyBounds(key, visual, touch)
            }
        }
    }
}

private const val TEXT_COLUMNS = 10f
private const val MAX_PAD_COLUMNS = 5
private const val WIDE_KEY_UNITS = 1.5f

/** Rows of a text layout without its optional number row. */
private const val MAIN_ROWS = 4

/** Number pads have up to five wide columns, everything else is a ten-column grid. */
internal fun columnCount(rows: List<List<KeyboardKeyDefinition>>): Float {
    val widest = rows.maxOf { it.size }
    return if (widest <= MAX_PAD_COLUMNS) widest.toFloat() else TEXT_COLUMNS
}

private fun List<KeyboardKeyDefinition>.isNumberRow(): Boolean =
    size == TEXT_COLUMNS.toInt() && all { it.label.length == 1 && it.label[0].isDigit() }

/** Key widths in columns. Space, or the zero of a keypad, takes whatever its row leaves over. */
internal fun keyUnits(row: List<KeyboardKeyDefinition>, columns: Float): List<Float> {
    val isPad = columns <= MAX_PAD_COLUMNS
    val fixed = row.map { key ->
        when {
            isPad -> 1f
            key.role == KeyboardKeyRole.SPACE -> 0f
            key.role == KeyboardKeyRole.CHARACTER || key.role == KeyboardKeyRole.EMOJI -> 1f
            else -> WIDE_KEY_UNITS
        }
    }
    val flexible = row.indexOfFirst { if (isPad) it.label == "0" else it.role == KeyboardKeyRole.SPACE }
    val spare = (columns - fixed.sum()).coerceAtLeast(0f)
    return fixed.mapIndexed { index, units -> if (index == flexible) units + spare else units }
}
