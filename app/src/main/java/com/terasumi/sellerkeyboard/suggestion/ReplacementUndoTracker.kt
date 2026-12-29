package com.terasumi.sellerkeyboard.suggestion

import com.terasumi.sellerkeyboard.ime.InputConnectionOps

/** Lets Backspace take back a replacement the keyboard has just made. */
class ReplacementUndoTracker {
    private var state: UndoState? = null

    fun record(sessionId: Long, original: String, replacement: String, trailingText: String) {
        state = UndoState(sessionId, original, replacement, trailingText)
    }

    fun undoIfAvailable(sessionId: Long, inputConnectionOps: InputConnectionOps): Boolean {
        val undo = state?.takeIf { it.sessionId == sessionId } ?: return false
        state = null
        val replacedSuffix = undo.replacement + undo.trailingText
        val currentSuffix = inputConnectionOps.getTextBeforeCursor(replacedSuffix.length)
            ?.toString()
            ?: return false
        if (currentSuffix != replacedSuffix) return false
        return inputConnectionOps.replaceBeforeCursor(
            beforeUtf16Length = replacedSuffix.length,
            replacement = undo.original
        )
    }

    fun clear() {
        state = null
    }

    private data class UndoState(
        val sessionId: Long,
        val original: String,
        val replacement: String,
        val trailingText: String
    )
}
