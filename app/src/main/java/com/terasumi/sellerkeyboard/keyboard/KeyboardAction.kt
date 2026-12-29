package com.terasumi.sellerkeyboard.keyboard

sealed class KeyboardAction {
    data class KeyPress(val key: String) : KeyboardAction()
    object Shift : KeyboardAction()
    object Delete : KeyboardAction()
    object Space : KeyboardAction()
    object Enter : KeyboardAction()
    data class MoveCursorTo(val position: Int) : KeyboardAction()
    data class PreviewDeleteBackward(
        val graphemeCount: Int,
        val cursorPosition: Int
    ) : KeyboardAction()
    data class RestoreCursor(val position: Int) : KeyboardAction()

    object DeleteWord : KeyboardAction()

    /** Leaves the keys for the emoji panel; the editor is not touched. */
    object OpenEmoji : KeyboardAction()

    /** The space-bar cursor drag ended; shift and suggestions should match the new position. */
    object FinishCursorMove : KeyboardAction()

    /**
     * Neither this nor [InsertTemplate] says how much to replace: what is on offer can be a letter
     * behind the text, so the word is looked up when it is replaced.
     */
    data class AcceptCandidate(
        val text: String,
        val completesWord: Boolean
    ) : KeyboardAction()
    data class ApplyAutoCorrection(
        val original: String,
        val corrected: String,
        val trailingText: String = " "
    ) : KeyboardAction()
    data class InsertTemplate(
        val text: String,
        val replacesShortcut: Boolean = false
    ) : KeyboardAction()
    data class ReplaceSelection(val text: String) : KeyboardAction()
    data class InsertTranslation(
        val text: String,
        val selectionEnd: Int
    ) : KeyboardAction()
    data class RestoreTranslation(
        val original: String,
        val translated: String
    ) : KeyboardAction()
    data class SwitchState(val newState: KeyboardState) : KeyboardAction()
}
