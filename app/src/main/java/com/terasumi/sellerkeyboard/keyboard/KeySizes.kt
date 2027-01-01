package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.settings.KeyboardHeightPreset

/**
 * The sizes of the keys of a page. They were measured on Gboard, so that fingers used to it land
 * right here as well: portrait with a number row on version 17.7, the rest on 15.1.
 */
@Immutable
internal data class KeySizes(
    /** Empty room above the first row. Its touches count for that row. */
    val topMargin: Dp,
    val sideMargin: Dp,
    val horizontalGap: Dp,
    /** Letter rows of a page that has a number row. */
    val row: KeyRowSize,
    val numberRow: KeyRowSize,
    /** Rows of a page of four, which is as tall as one of five. */
    val tallRow: KeyRowSize,
    val bottomRow: KeyRowSize
) {
    val height: Dp get() = topMargin + tallRow.pitch * 3 + bottomRow.pitch

    fun toPx(density: Density, width: Float, bottomMargin: Dp): KeyboardDimensions = with(density) {
        fun KeyRowSize.px() = KeyRowDimensions(pitch.toPx(), gap.toPx())
        KeyboardDimensions(
            width = width,
            topMargin = topMargin.toPx(),
            sideMargin = sideMargin.toPx(),
            horizontalGap = horizontalGap.toPx(),
            row = row.px(),
            numberRow = numberRow.px(),
            tallRow = tallRow.px(),
            bottomRow = bottomRow.px(),
            bottomMargin = bottomMargin.toPx()
        )
    }

    companion object {
        private val WITH_NUMBER_ROW = KeySizes(
            topMargin = 8.dp,
            sideMargin = 2.2.dp,
            horizontalGap = 4.4.dp,
            row = KeyRowSize(45.94.dp, 8.dp),
            numberRow = KeyRowSize(42.9.dp, 6.9.dp),
            tallRow = KeyRowSize(60.24.dp, 16.4.dp),
            bottomRow = KeyRowSize(51.27.dp, 9.8.dp)
        )
        private val WITHOUT_NUMBER_ROW = WITH_NUMBER_ROW.copy(
            tallRow = KeyRowSize(58.9.dp, 11.9.dp),
            bottomRow = KeyRowSize(59.4.dp, 11.8.dp)
        )
        private val LANDSCAPE = KeySizes(
            topMargin = 2.dp,
            sideMargin = 0.dp,
            horizontalGap = 5.3.dp,
            row = KeyRowSize(43.2.dp, 3.8.dp),
            numberRow = KeyRowSize(43.2.dp, 3.8.dp),
            tallRow = KeyRowSize(43.2.dp, 3.8.dp),
            bottomRow = KeyRowSize(40.8.dp, 3.8.dp)
        )

        fun of(preset: KeyboardHeightPreset, isLandscape: Boolean, hasNumberRow: Boolean): KeySizes {
            val sizes = when {
                isLandscape -> LANDSCAPE
                hasNumberRow -> WITH_NUMBER_ROW
                else -> WITHOUT_NUMBER_ROW
            }
            val scale = when (preset) {
                KeyboardHeightPreset.COMPACT -> 0.9f
                KeyboardHeightPreset.STANDARD -> 1f
                KeyboardHeightPreset.TALL -> 1.15f
            }
            return sizes.copy(
                row = sizes.row * scale,
                numberRow = sizes.numberRow * scale,
                tallRow = sizes.tallRow * scale,
                bottomRow = sizes.bottomRow * scale
            )
        }
    }
}

/** [pitch] is the distance to the next row. It includes the [gap] below the keys. */
@Immutable
internal data class KeyRowSize(val pitch: Dp, val gap: Dp) {
    operator fun times(scale: Float) = KeyRowSize(pitch * scale, gap * scale)
}
