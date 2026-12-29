package com.terasumi.sellerkeyboard.keyboard

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.terasumi.sellerkeyboard.keyboard.theme.LightKeyboardColors
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ToolbarButtonInstrumentedTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    /** Needs a device: a picture that is drawn anew each time, as in the JVM tests, is always right. */
    @Test
    fun aNewIcon_isDrawnAtOnce() {
        var icon by mutableStateOf(Icons.Outlined.Settings)
        rule.setContent {
            Row(Modifier.height(48.dp)) {
                ToolbarButton(icon, "tool", LightKeyboardColors, onClick = {}, modifier = Modifier.width(48.dp))
            }
        }
        fun picture() = rule.onNode(hasContentDescription("tool")).captureToImage().toPixelMap().buffer
        val before = picture()
        icon = Icons.Outlined.Keyboard
        assertFalse(before.contentEquals(picture()))
    }
}
