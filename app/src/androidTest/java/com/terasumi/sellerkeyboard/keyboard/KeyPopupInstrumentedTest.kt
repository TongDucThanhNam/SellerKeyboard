package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.keyboard.theme.LightKeyboardColors
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Needs a real renderer: the popups once were there without the letter in them. */
class KeyPopupInstrumentedTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aPressedKey_showsItsLetterAboveTheFinger() {
        showKeyboard()
        // Between "t" and "y", which the popup covers.
        assertTrue(inkAbove("g", distance = 32.dp) > 20)
    }

    @Test
    fun thePopupOfTheFirstRow_reachesOverTheStrip() {
        showKeyboard()
        assertTrue(inkAbove("5", distance = 14.dp) > 20)
    }

    private fun showKeyboard() = rule.setContent {
        Box(Modifier.padding(top = 60.dp)) {
            Keyboard(
                keyboardRows = KeyboardLayoutResolver.resolve(EditorSession.Inactive, KeyboardState.NOCAPS).rows,
                keyboardState = KeyboardState.NOCAPS,
                myColor = LightKeyboardColors,
                isLandscape = false,
                onAction = {}
            )
        }
    }

    /** Dark pixels in the middle of the popup, [distance] above the touch area of [key]. */
    private fun inkAbove(key: String, distance: Dp): Int {
        val node = rule.onNodeWithContentDescription(key)
        val bounds = node.fetchSemanticsNode().boundsInRoot
        node.performTouchInput { down(center) }
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        node.performTouchInput { up() }
        val reach = with(rule.density) { 8.dp.roundToPx() }
        val x = bounds.center.x.toInt()
        val y = (bounds.top - with(rule.density) { distance.toPx() }).toInt()
        return (x - reach..x + reach).sumOf { column ->
            (y - reach..y + reach).count { row -> pixels[column, row].luminance() < 0.3f }
        }
    }
}
