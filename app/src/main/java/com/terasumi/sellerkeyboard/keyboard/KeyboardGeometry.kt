package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.floor
import kotlin.math.round

/** A key with the area it is drawn in and the larger area whose touches belong to it. */
@Immutable
internal data class KeyBounds(
    val key: KeyboardKeyDefinition,
    val visual: Rect,
    val touch: Rect
)

/** A row in pixels. [pitch] is the distance to the next row, with the [gap] below the keys. */
@Immutable
internal data class KeyRowDimensions(val pitch: Float, val gap: Float)

/** [KeySizes] in pixels, for a surface of a certain width. */
@Immutable
internal data class KeyboardDimensions(
    val width: Float,
    val topMargin: Float,
    val sideMargin: Float,
    val horizontalGap: Float,
    val row: KeyRowDimensions,
    val numberRow: KeyRowDimensions,
    val tallRow: KeyRowDimensions,
    val bottomRow: KeyRowDimensions,
    /** Empty room below the last row that still belongs to its keys. */
    val bottomMargin: Float = 0f
) {
    companion object {
        /** Equal rows with half a gap above the first and below the last, for the keys of a panel. */
        fun even(
            width: Float,
            rowPitch: Float,
            horizontalGap: Float,
            verticalGap: Float,
            sideMargin: Float = 0f,
            numberRowPitch: Float = rowPitch,
            bottomMargin: Float = 0f
        ): KeyboardDimensions {
            val row = KeyRowDimensions(rowPitch, verticalGap)
            return KeyboardDimensions(
                width = width,
                topMargin = verticalGap / 2f,
                sideMargin = sideMargin,
                horizontalGap = horizontalGap,
                row = row,
                numberRow = KeyRowDimensions(numberRowPitch, verticalGap),
                tallRow = row,
                bottomRow = KeyRowDimensions(rowPitch - verticalGap / 2f, verticalGap / 2f),
                bottomMargin = bottomMargin
            )
        }
    }
}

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
            val hasNumberRow = rows.size > MAIN_ROWS && rows.first().isNumberRow()
            var top = dimensions.topMargin
            val placed = rows.mapIndexed { index, row ->
                val size = when {
                    index == rows.lastIndex -> dimensions.bottomRow
                    hasNumberRow -> if (index == 0) dimensions.numberRow else dimensions.row
                    // The wide keys of a number pad need no more room between them than letters.
                    columns <= MAX_PAD_COLUMNS ->
                        dimensions.tallRow.copy(gap = minOf(dimensions.tallRow.gap, dimensions.row.gap))
                    else -> dimensions.tallRow
                }
                val isLast = index == rows.lastIndex
                val bounds = placeRow(
                    row = row,
                    columns = columns,
                    top = top,
                    bottom = top + size.pitch - size.gap,
                    touchTop = if (index == 0) 0f else top,
                    touchBottom = top + size.pitch + if (isLast) dimensions.bottomMargin else 0f,
                    dimensions = dimensions
                )
                top += size.pitch
                bounds
            }
            return KeyboardGeometry(dimensions.width, top + dimensions.bottomMargin, placed)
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
            val spareUnits = (columns - units.sum()).coerceAtLeast(0f) / 2f
            val cells = cellEdges(units, spareUnits, columns, dimensions)
            val spare = (dimensions.width - 2 * dimensions.sideMargin) / columns * spareUnits
            val halfGap = round(dimensions.horizontalGap / 2f)
            return row.mapIndexed { index, key ->
                val isFirst = index == 0
                val isLast = index == row.lastIndex
                // The outer cells of a short row reach to the side. Their keys are no wider for it.
                val left = if (isFirst) round(cells[index] + spare) else cells[index]
                val right = if (isLast) round(cells[index + 1] - spare) else cells[index + 1]
                KeyBounds(
                    key = key,
                    visual = Rect(left + halfGap, round(top), right - halfGap, round(bottom)),
                    touch = Rect(
                        if (isFirst) 0f else cells[index],
                        touchTop,
                        if (isLast) dimensions.width else cells[index + 1],
                        touchBottom
                    )
                )
            }
        }

        /**
         * The edges of the keys in whole pixels, since one between two pixels looks blurred. Each key
         * gets its share of what the ones before it left over, as in a LinearLayout with weights.
         */
        private fun cellEdges(
            units: List<Float>,
            spareUnits: Float,
            columns: Float,
            dimensions: KeyboardDimensions
        ): FloatArray {
            val edges = FloatArray(units.size + 1)
            edges[0] = round(dimensions.sideMargin)
            var room = round(dimensions.width) - 2 * edges[0]
            var unitsLeft = columns
            units.forEachIndexed { index, own ->
                val isLast = index == units.lastIndex
                val share = own + (if (index == 0) spareUnits else 0f) + (if (isLast) spareUnits else 0f)
                val width = if (isLast) room else floor(room * share / unitsLeft)
                edges[index + 1] = edges[index] + width
                room -= width
                unitsLeft -= share
            }
            return edges
        }
    }
}

private const val TEXT_COLUMNS = 10f
internal const val MAX_PAD_COLUMNS = 5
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
