package com.terasumi.sellerkeyboard.keyboard

import android.view.KeyEvent

/**
 * Telex for a connected keyboard.
 *
 * Only the letters of a Vietnamese word pass through here. Every other key ends the word and then
 * goes to the app as usual, so that shortcuts, arrows and Enter keep their meaning.
 */
internal class PhysicalKeyboard(private val input: KeyboardInputController) {
    /** Keys whose release must not reach the app, because their press did not either. */
    private val handledKeys = HashSet<Int>()

    /** Returns true when the app must not see the key. */
    fun onKeyDown(event: KeyEvent): Boolean {
        if (event.isSystem || KeyEvent.isModifierKey(event.keyCode)) return false
        val isHandled = when {
            event.isCtrlPressed || event.isAltPressed || event.isMetaPressed -> false
            event.keyCode == KeyEvent.KEYCODE_DEL && input.composingText.isNotEmpty() -> {
                input.perform(KeyboardAction.Delete)
                true
            }
            else -> typeLetter(event.unicodeChar)
        }
        if (isHandled) handledKeys += event.keyCode else input.finishComposing()
        return isHandled
    }

    fun onKeyUp(event: KeyEvent): Boolean = handledKeys.remove(event.keyCode)

    private fun typeLetter(unicode: Int): Boolean {
        val letter = unicode.takeIf { it in 'a'.code..'z'.code || it in 'A'.code..'Z'.code } ?: return false
        if (!input.isTelexActive) return false
        input.perform(KeyboardAction.KeyPress(letter.toChar().toString()))
        return true
    }
}
