package com.terasumi.sellerkeyboard.keyboard

import android.text.InputType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.ime.EditorSessionRequest
import com.terasumi.sellerkeyboard.ime.EditorSessionResolver
import com.terasumi.sellerkeyboard.settings.KeyboardHeightPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardGeometryTest {
    @Test
    fun everyPointOfTheSurface_belongsToExactlyOneKey() {
        val layouts = listOf(
            InputType.TYPE_CLASS_TEXT,
            InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            InputType.TYPE_CLASS_PHONE,
            InputType.TYPE_CLASS_DATETIME
        )
        layouts.forEach { inputType ->
            val geometry = geometryFor(inputType)
            for (x in 0 until WIDTH.toInt() step 7) {
                for (y in 0 until geometry.height.toInt() step 7) {
                    val point = Offset(x.toFloat(), y.toFloat())
                    val key = checkNotNull(geometry.keyAt(point)) { "No key at $point" }
                    assertEquals(1, geometry.keys.count { it.touch.contains(point) })
                    assertTrue(key.touch.contains(point))
                }
            }
            assertNull(geometry.keyAt(Offset(10f, -1f)))
            assertNull(geometry.keyAt(Offset(10f, geometry.height)))
        }
    }

    @Test
    fun rows_fillTheWidthAndTheHomeRowIsCentered() {
        val geometry = geometryFor(InputType.TYPE_CLASS_TEXT)
        geometry.rows.forEach { row ->
            assertEquals(0f, row.first().touch.left, 0.01f)
            assertEquals(WIDTH, row.last().touch.right, 0.01f)
        }
        val homeRow = geometry.rows.first { row -> row.first().key.label == "a" }
        assertEquals(WIDTH / 20f + GAP / 2f, homeRow.first().visual.left, 0.01f)
        assertEquals(WIDTH - homeRow.last().visual.right, homeRow.first().visual.left, 0.01f)
    }

    @Test
    fun marginBesideTheHomeRow_typesTheNearestLetter() {
        val geometry = geometryFor(InputType.TYPE_CLASS_TEXT)
        val y = geometry.rows.first { it.first().key.label == "a" }.first().touch.center.y
        assertEquals("a", geometry.keyAt(Offset(1f, y))?.key?.label)
        assertEquals("l", geometry.keyAt(Offset(WIDTH - 1f, y))?.key?.label)
    }

    @Test
    fun theGapBelowAKey_belongsToThatKey() {
        val geometry = geometryFor(InputType.TYPE_CLASS_TEXT, bottomMargin = 30f)
        geometry.rows.forEach { row ->
            row.forEach { bounds ->
                val visual = bounds.visual
                val points = listOf(
                    Offset(visual.center.x, visual.top),
                    Offset(visual.center.x, visual.bottom),
                    Offset(visual.center.x, visual.bottom + GAP - 1f)
                )
                points.forEach { assertEquals(bounds.key, geometry.keyAt(it)?.key) }
            }
        }
        val space = geometry.keys.first { it.key.role == KeyboardKeyRole.SPACE }
        assertEquals(space.key, geometry.keyAt(Offset(space.visual.center.x, geometry.height - 1f))?.key)
        assertEquals(geometryFor(InputType.TYPE_CLASS_TEXT).height + 30f, geometry.height, 0.01f)
        assertEquals(4 * ROW + NUMBER_ROW - GAP / 2f, space.visual.bottom, 0.01f)
    }

    @Test
    fun numberRow_isAddedOnTopWithItsOwnHeight() {
        val without = geometryFor(InputType.TYPE_CLASS_TEXT, includeNumberRow = false)
        val with = geometryFor(InputType.TYPE_CLASS_TEXT, includeNumberRow = true)
        assertEquals(4 * ROW, without.height, 0.01f)
        assertEquals(4 * ROW + NUMBER_ROW, with.height, 0.01f)
        assertEquals("1", with.keys.first().key.label)
    }

    @Test
    fun landscape_dropsTheNumberRowOnly() {
        val rows = KeyboardLayoutResolver.resolve(session(1), KeyboardState.NOCAPS, true).rows
        assertEquals(5, visibleRows(rows, isLandscape = false).size)
        assertEquals("q", visibleRows(rows, isLandscape = true).first().first().label)
    }

    /** Key faces of Gboard 17.7 on a 1080 px wide phone with 2.75 px per dp, from the top of its keys. */
    @Test
    fun keys_matchGboardToThePixel() {
        val letters = gboardSized(KeyboardState.NOCAPS)
        letters.assertFace("1", 12, 22, 106, 121)
        letters.assertFace("0", 973, 22, 1068, 121)
        letters.assertFace("q", 12, 140, 106, 244)
        letters.assertFace("a", 66, 266, 160, 370)
        letters.assertFace("l", 919, 266, 1014, 370)
        letters.assertFace("shift", 12, 392, 160, 497)
        letters.assertFace("m", 812, 392, 907, 497)
        letters.assertFace("delete", 919, 392, 1068, 497)
        letters.assertFace("?123", 12, 519, 160, 633)
        letters.assertFace("space", 384, 519, 800, 633)
        letters.assertFace("enter", 919, 519, 1068, 633)
        assertEquals(660f, letters.height, 1f)

        val symbols = gboardSized(KeyboardState.NUMBERS)
        symbols.assertFace("1", 12, 22, 106, 142)
        symbols.assertFace("@", 12, 187, 106, 308)
        symbols.assertFace("*", 172, 353, 266, 474)
        symbols.assertFace("space", 384, 519, 800, 633)
        assertEquals("Switching pages must not move the app", letters.height, symbols.height, 1f)
    }

    @Test
    fun everyPageAndPreset_hasTheHeightThatThePanelsReserve() {
        KeyboardHeightPreset.entries.forEach { preset ->
            listOf(true, false).forEach { hasNumberRow ->
                listOf(true, false).forEach { isLandscape ->
                    val sizes = KeySizes.of(preset, isLandscape, hasNumberRow)
                    listOf(KeyboardState.NOCAPS, KeyboardState.NUMBERS, KeyboardState.SYMBOLS).forEach { state ->
                        val rows = KeyboardLayoutResolver.resolve(session(1), state, hasNumberRow).rows
                        val geometry = KeyboardGeometry.resolve(
                            visibleRows(rows, isLandscape),
                            sizes.toPx(PHONE, WIDTH, bottomMargin = 0.dp)
                        )
                        val expected = with(PHONE) { sizes.height.toPx() }
                        assertEquals("$preset $state $hasNumberRow $isLandscape", expected, geometry.height, 1f)
                    }
                }
            }
        }
    }

    /** Measured from the last row to the bottom of the screen, with the gap below the keys. */
    @Test
    fun theRoomBelowTheKeys_matchesGboard() {
        assertEquals(12.4.dp, imeBottomPadding(navigationBarHeight = 0.dp))
        assertEquals(48.dp, imeBottomPadding(navigationBarHeight = 24.dp))
        assertEquals(48.dp, imeBottomPadding(navigationBarHeight = 48.dp))
    }

    private fun gboardSized(state: KeyboardState) = KeyboardGeometry.resolve(
        KeyboardLayoutResolver.resolve(session(1), state, includeNumberRow = true).rows,
        KeySizes.of(KeyboardHeightPreset.STANDARD, isLandscape = false, hasNumberRow = true)
            .toPx(PHONE, WIDTH, bottomMargin = 0.dp)
    )

    private fun KeyboardGeometry.assertFace(label: String, left: Int, top: Int, right: Int, bottom: Int) {
        val face = keys.first { it.key.label == label }.visual
        listOf(left to face.left, top to face.top, right to face.right, bottom to face.bottom).forEach { (expected, actual) ->
            assertEquals("$label is at $face", expected.toFloat(), actual, 1f)
        }
    }

    private fun geometryFor(
        inputType: Int,
        includeNumberRow: Boolean = true,
        bottomMargin: Float = 0f
    ) = KeyboardGeometry.resolve(
        KeyboardLayoutResolver.resolve(session(inputType), KeyboardState.NOCAPS, includeNumberRow).rows,
        KeyboardDimensions.even(
            width = WIDTH,
            rowPitch = ROW,
            numberRowPitch = NUMBER_ROW,
            horizontalGap = GAP,
            verticalGap = GAP,
            bottomMargin = bottomMargin
        )
    )

    private fun session(inputType: Int) =
        EditorSessionResolver.resolve(EditorSessionRequest(id = 1, inputType = inputType, imeOptions = 0))

    private companion object {
        val PHONE = Density(2.75f)
        const val WIDTH = 1080f
        const val ROW = 160f
        const val NUMBER_ROW = 140f
        const val GAP = 16f
    }
}
