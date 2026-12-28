package com.terasumi.sellerkeyboard.keyboard.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Colors of the keyboard window. Text and icons use [iconColor] except on the action key. */
@Immutable
data class KeyboardColors(
    /** Raised surfaces inside panels, such as calculator operators. */
    val keyBackground: Color,
    /** Shift, delete and the layout switches. */
    val keyAltBackground: Color,
    /** Enter and other primary actions. */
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
    val keyShadow: Color
)

val LightKeyboardColors = KeyboardColors(
    keyBackground = Color(0xFFDCE2EE),
    keyAltBackground = Color(0xFFCBD3E3),
    keyActionBackground = Color(0xFF2B5BD7),
    keyboardBackground = Color(0xFFE9ECF3),
    spaceBarBackground = Color(0xFFFFFFFF),
    iconColor = Color(0xFF1A1C22),
    onActionColor = Color(0xFFFFFFFF),
    hintColor = Color(0xFF6A7080),
    popupBackground = Color(0xFFFFFFFF),
    pressedOverlay = Color(0x1F1A1C22),
    keyShadow = Color(0x331A2340)
)

val DarkKeyboardColors = KeyboardColors(
    keyBackground = Color(0xFF3A3F4B),
    keyAltBackground = Color(0xFF282C35),
    keyActionBackground = Color(0xFFA8C1FF),
    keyboardBackground = Color(0xFF16181D),
    spaceBarBackground = Color(0xFF383C46),
    iconColor = Color(0xFFECEEF4),
    onActionColor = Color(0xFF0F2557),
    hintColor = Color(0xFFA6ACBA),
    popupBackground = Color(0xFF4A505D),
    pressedOverlay = Color(0x33FFFFFF),
    keyShadow = Color(0x66000000)
)

val HighContrastLightKeyboardColors = KeyboardColors(
    keyBackground = Color.White,
    keyAltBackground = Color(0xFFE6E6E6),
    keyActionBackground = Color(0xFFFFD600),
    keyboardBackground = Color(0xFFF2F2F2),
    spaceBarBackground = Color.White,
    iconColor = Color.Black,
    onActionColor = Color.Black,
    hintColor = Color(0xFF303030),
    popupBackground = Color.White,
    pressedOverlay = Color(0x40000000),
    keyShadow = Color.Black
)

val HighContrastDarkKeyboardColors = KeyboardColors(
    keyBackground = Color.Black,
    keyAltBackground = Color(0xFF202020),
    keyActionBackground = Color(0xFF005FCC),
    keyboardBackground = Color.Black,
    spaceBarBackground = Color(0xFF101010),
    iconColor = Color.White,
    onActionColor = Color.White,
    hintColor = Color(0xFFD0D0D0),
    popupBackground = Color(0xFF303030),
    pressedOverlay = Color(0x59FFFFFF),
    keyShadow = Color(0xFF8A8A8A)
)
