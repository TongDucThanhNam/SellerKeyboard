package com.terasumi.sellerkeyboard.keyboard.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Colors of the keyboard window. Text and icons use [iconColor] unless their surface has its own. */
@Immutable
data class KeyboardColors(
    /** Raised surfaces inside panels, such as calculator operators. */
    val keyBackground: Color,
    /** Shift, delete, Enter, the layout switches and the signs beside the space bar. */
    val keyAltBackground: Color,
    /** Text and icons on [keyAltBackground]. */
    val onAltColor: Color,
    /** Primary actions of the panels, and whatever is selected. */
    val keyActionBackground: Color,
    val keyboardBackground: Color,
    /** Letters and the space bar. */
    val spaceBarBackground: Color,
    val iconColor: Color,
    val onActionColor: Color,
    /** Secondary text, such as the symbol in the corner of a letter key. */
    val hintColor: Color,
    /** Letter popups and the alternatives panel, which float above the keys. */
    val popupBackground: Color,
    /** Drawn over a key while it is held. */
    val pressedOverlay: Color,
    /** Below everything that floats. */
    val keyShadow: Color,
    /** Sets the keys apart where their own color hardly does. */
    val keyEdge: Color = Color.Transparent
)

/** Used before Android 12, which has no colors from the wallpaper. */
val LightKeyboardColors = KeyboardColors(
    keyBackground = Color(0xFFE1E2EC),
    keyAltBackground = Color(0xFFDDE2F9),
    onAltColor = Color(0xFF414659),
    keyActionBackground = Color(0xFF435E91),
    keyboardBackground = Color(0xFFEEEDF4),
    spaceBarBackground = Color(0xFFFFFFFF),
    iconColor = Color(0xFF1A1B21),
    onActionColor = Color(0xFFFFFFFF),
    hintColor = Color(0xFF5D5E67),
    popupBackground = Color(0xFFFFFFFF),
    pressedOverlay = Color(0x1A1A1B21),
    keyShadow = Color(0x331A2340)
)

val DarkKeyboardColors = KeyboardColors(
    keyBackground = Color(0xFF373940),
    keyAltBackground = Color(0xFF3F4759),
    onAltColor = Color(0xFFDBE2F9),
    keyActionBackground = Color(0xFFADC7FF),
    keyboardBackground = Color(0xFF1D1F26),
    spaceBarBackground = Color(0xFF373940),
    iconColor = Color(0xFFE3E2E6),
    onActionColor = Color(0xFF0F2F60),
    hintColor = Color(0xFFC4C6D0),
    popupBackground = Color(0xFF50535C),
    pressedOverlay = Color(0x1AE3E2E6),
    keyShadow = Color(0x66000000)
)

val HighContrastLightKeyboardColors = KeyboardColors(
    keyBackground = Color.White,
    keyAltBackground = Color(0xFFE6E6E6),
    onAltColor = Color.Black,
    keyActionBackground = Color(0xFFFFD600),
    keyboardBackground = Color(0xFFF2F2F2),
    spaceBarBackground = Color.White,
    iconColor = Color.Black,
    onActionColor = Color.Black,
    hintColor = Color(0xFF303030),
    popupBackground = Color.White,
    pressedOverlay = Color(0x40000000),
    keyShadow = Color.Black,
    keyEdge = Color.Black
)

val HighContrastDarkKeyboardColors = KeyboardColors(
    keyBackground = Color.Black,
    keyAltBackground = Color(0xFF202020),
    onAltColor = Color.White,
    keyActionBackground = Color(0xFF005FCC),
    keyboardBackground = Color.Black,
    spaceBarBackground = Color(0xFF101010),
    iconColor = Color.White,
    onActionColor = Color.White,
    hintColor = Color(0xFFD0D0D0),
    popupBackground = Color(0xFF303030),
    pressedOverlay = Color(0x59FFFFFF),
    keyShadow = Color(0xFF8A8A8A),
    keyEdge = Color(0xFF8A8A8A)
)
