package com.terasumi.sellerkeyboard.keyboard

import android.text.InputType
import androidx.compose.ui.geometry.Offset
import com.terasumi.sellerkeyboard.ime.EditorSessionRequest
import com.terasumi.sellerkeyboard.ime.EditorSessionResolver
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

    private fun geometryFor(
        inputType: Int,
        includeNumberRow: Boolean = true,
        bottomMargin: Float = 0f
    ) = KeyboardGeometry.resolve(
        KeyboardLayoutResolver.resolve(session(inputType), KeyboardState.NOCAPS, includeNumberRow).rows,
        KeyboardDimensions(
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
        const val WIDTH = 1080f
        const val ROW = 160f
        const val NUMBER_ROW = 140f
        const val GAP = 15f
    }
}
