package com.terasumi.sellerkeyboard.keyboard

import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.ime.InputConnectionOps
import com.terasumi.sellerkeyboard.seller.SlashShortcutPolicy
import com.terasumi.sellerkeyboard.seller.TemplateInsertionUndoTracker
import com.terasumi.sellerkeyboard.suggestion.AutoCorrectionUndoTracker
import com.terasumi.sellerkeyboard.suggestion.TokenContextParser
import com.terasumi.sellerkeyboard.vietnamese.TelexProcessor

internal data class KeyboardDispatchResult(
    val keyboardState: KeyboardState,
    val lastShiftTapTime: Long
)

internal data class KeyboardRuntimeDispatchResult(
    val state: KeyboardRuntimeState,
    val lastShiftTapTime: Long
)

internal class KeyboardActionDispatcher(
    private val inputConnectionOps: InputConnectionOps,
    private val performHaptic: () -> Unit,
    private val telexProcessor: TelexProcessor? = null,
    private val isTelexEnabled: () -> Boolean = { false },
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val editorSessionProvider: () -> EditorSession = { EditorSession.Inactive },
    private val doubleTapTimeoutMillis: Long = DEFAULT_SHIFT_DOUBLE_TAP_TIMEOUT_MS,
    private val autoCorrectionUndoTracker: AutoCorrectionUndoTracker = AutoCorrectionUndoTracker(),
    private val templateInsertionUndoTracker: TemplateInsertionUndoTracker =
        TemplateInsertionUndoTracker(),
    private val cursorPosition: () -> Int = { UNKNOWN_CURSOR },
    private val isDoubleSpacePeriodEnabled: () -> Boolean = { false }
) {
    /** Uptime of the last Space that only inserted a space, for the double-space period. */
    private var lastSpaceTime = NEVER

    /** True right after a picked candidate brought its own trailing space. */
    private var hasAutomaticSpace = false

    /** Text in front of the cursor when a delete drag began. */
    private var deletePreviewText: CharSequence? = null

    fun dispatch(
        action: KeyboardAction,
        keyboardState: KeyboardState,
        lastShiftTapTime: Long
    ): KeyboardDispatchResult {
        val runtimeResult = dispatchRuntime(
            action = action,
            state = KeyboardRuntimeState.fromKeyboardState(keyboardState),
            lastShiftTapTime = lastShiftTapTime
        )
        return KeyboardDispatchResult(
            keyboardState = runtimeResult.state.toKeyboardState(),
            lastShiftTapTime = runtimeResult.lastShiftTapTime
        )
    }

    fun dispatchRuntime(
        action: KeyboardAction,
        state: KeyboardRuntimeState,
        lastShiftTapTime: Long
    ): KeyboardRuntimeDispatchResult {
        if (action !is KeyboardAction.MoveCursorTo &&
            action !is KeyboardAction.PreviewDeleteBackward &&
            action !is KeyboardAction.RestoreCursor) {
            performHaptic()
        }

        var nextState = state
        var nextLastShiftTapTime = lastShiftTapTime
        val followsAutomaticSpace = hasAutomaticSpace
        val previousSpaceTime = lastSpaceTime
        if (action.changesText()) {
            hasAutomaticSpace = false
            lastSpaceTime = NEVER
        }

        if (action !is KeyboardAction.PreviewDeleteBackward) deletePreviewText = null

        if (action !is KeyboardAction.Delete && action !is KeyboardAction.ApplyAutoCorrection) {
            autoCorrectionUndoTracker.clear()
        }
        if (action !is KeyboardAction.Delete && action !is KeyboardAction.InsertTemplate) {
            templateInsertionUndoTracker.clear()
        }

        when (action) {
            is KeyboardAction.KeyPress -> {
                if (handleTelexKeyPress(action.key)) {
                    if (state.shiftMode == ShiftMode.ONE_SHOT) {
                        nextState = state.copy(shiftMode = ShiftMode.LOWERCASE)
                    }
                    return KeyboardRuntimeDispatchResult(
                        state = nextState,
                        lastShiftTapTime = nextLastShiftTapTime
                    )
                }

                commitTelexComposingIfEnabled()
                if (followsAutomaticSpace && action.key in ATTACHES_TO_PREVIOUS_WORD) {
                    inputConnectionOps.replaceBeforeCursor(1, action.key)
                } else {
                    inputConnectionOps.commitText(action.key)
                }
                if (state.surface == KeyboardSurface.ALPHABET &&
                    state.shiftMode == ShiftMode.ONE_SHOT && action.key.any(Char::isLetter)) {
                    nextState = state.copy(shiftMode = ShiftMode.LOWERCASE)
                }
            }

            KeyboardAction.Delete -> {
                val sessionId = editorSessionProvider().id
                if (autoCorrectionUndoTracker.undoIfAvailable(sessionId, inputConnectionOps)) {
                    Unit
                } else if (templateInsertionUndoTracker.undoIfAvailable(sessionId, inputConnectionOps)) {
                    Unit
                } else if (!deleteTelexComposingIfEnabled()) {
                    inputConnectionOps.deleteBackward()
                }
            }

            KeyboardAction.Space -> {
                val committedWord = commitTelexComposingIfEnabled()
                when {
                    // The candidate already typed this space.
                    followsAutomaticSpace -> Unit
                    !committedWord && isDoubleSpace(previousSpaceTime) -> endSentence()
                    else -> {
                        inputConnectionOps.commitText(" ")
                        lastSpaceTime = nowMillis()
                    }
                }
                if (state.surface != KeyboardSurface.ALPHABET && endsWithSymbolAndSpace()) {
                    nextState = state.copy(surface = KeyboardSurface.ALPHABET)
                }
            }

            KeyboardAction.Enter -> {
                commitTelexComposingIfEnabled()
                val session = editorSessionProvider()
                inputConnectionOps.performEditorActionOrEnter(
                    actionId = session.actionId,
                    isMultiline = session.isMultiline,
                    noEnterAction = session.noEnterAction
                )
            }

            is KeyboardAction.MoveCursorTo -> {
                commitTelexComposingIfEnabled()
                inputConnectionOps.moveCursorTo(action.position)
            }

            is KeyboardAction.PreviewDeleteBackward -> {
                commitTelexComposingIfEnabled()
                // Growing the selection moves its start, so the text is only read once.
                val text = deletePreviewText ?: inputConnectionOps
                    .getTextBeforeCursor(DELETE_PREVIEW_LOOKBEHIND)
                    ?.also { deletePreviewText = it }
                inputConnectionOps.previewDeleteBackward(
                    graphemeCount = action.graphemeCount,
                    cursorPosition = action.cursorPosition,
                    textBeforeCursor = text
                )
            }

            is KeyboardAction.RestoreCursor -> {
                inputConnectionOps.restoreCursor(action.position)
            }

            KeyboardAction.DeleteWord -> {
                commitTelexComposingIfEnabled()
                inputConnectionOps.deleteWordBackward()
            }

            KeyboardAction.FinishCursorMove, KeyboardAction.OpenEmoji -> Unit

            is KeyboardAction.AcceptCandidate -> {
                val replacement = action.text + " "
                val word = wordAtCursor()
                val processor = telexProcessor?.takeIf { isTelexEnabled() && it.isComposing }
                hasAutomaticSpace = when {
                    // The word it belongs to has been finished in the meantime.
                    action.completesWord && word.isEmpty() -> false
                    processor?.composingText?.length == word.length ->
                        processor.replaceComposing(replacement)
                    else -> {
                        finishTelexAsShown()
                        inputConnectionOps.replaceBeforeCursor(word.length, replacement)
                    }
                }
            }

            is KeyboardAction.ApplyAutoCorrection -> {
                finishTelexAsShown()
                val wordStart = cursorPosition() - action.original.length
                val replacement = action.corrected + action.trailingText
                val applied = inputConnectionOps.replaceBeforeCursor(
                    beforeUtf16Length = action.original.length,
                    replacement = replacement
                )
                if (applied) {
                    inputConnectionOps.notifyCorrection(
                        offset = wordStart,
                        oldText = action.original,
                        newText = action.corrected
                    )
                    autoCorrectionUndoTracker.record(
                        sessionId = editorSessionProvider().id,
                        original = action.original,
                        corrected = action.corrected,
                        trailingText = action.trailingText
                    )
                }
            }

            is KeyboardAction.InsertTemplate -> {
                commitTelexComposingIfEnabled()
                val shortcut = wordAtCursor()
                    .takeIf { action.replacesShortcut && SlashShortcutPolicy.shouldQuery(it, isSensitive = false) }
                    .orEmpty()
                val inserted = inputConnectionOps.replaceBeforeCursor(shortcut.length, action.text)
                if (inserted) {
                    templateInsertionUndoTracker.record(
                        sessionId = editorSessionProvider().id,
                        insertedText = action.text
                    )
                }
            }

            is KeyboardAction.ReplaceSelection -> {
                commitTelexComposingIfEnabled()
                inputConnectionOps.commitText(action.text)
            }

            is KeyboardAction.InsertTranslation -> {
                commitTelexComposingIfEnabled()
                inputConnectionOps.insertAt(action.selectionEnd, action.text)
            }

            is KeyboardAction.RestoreTranslation -> {
                val currentSuffix = inputConnectionOps.getTextBeforeCursor(action.translated.length)
                    ?.toString()
                if (currentSuffix == action.translated) {
                    inputConnectionOps.replaceBeforeCursor(
                        beforeUtf16Length = action.translated.length,
                        replacement = action.original
                    )
                }
            }

            KeyboardAction.Shift -> {
                val now = nowMillis()
                nextState = state.copy(
                    shiftMode = resolveShiftMode(
                        current = state.shiftMode,
                        timeSinceLastShift = now - lastShiftTapTime,
                        doubleTapTimeoutMillis = doubleTapTimeoutMillis
                    )
                )
                nextLastShiftTapTime = now
            }

            is KeyboardAction.SwitchState -> {
                if (action.newState == KeyboardState.NUMBERS || action.newState == KeyboardState.SYMBOLS) {
                    commitTelexComposingIfEnabled()
                }
                nextState = state.copy(
                    surface = when (action.newState) {
                        KeyboardState.NUMBERS -> KeyboardSurface.NUMBERS
                        KeyboardState.SYMBOLS -> KeyboardSurface.SYMBOLS
                        else -> KeyboardSurface.ALPHABET
                    }
                )
            }
        }

        return KeyboardRuntimeDispatchResult(
            state = nextState,
            lastShiftTapTime = nextLastShiftTapTime
        )
    }

    private fun handleTelexKeyPress(key: String): Boolean {
        val processor = telexProcessor ?: return false
        if (!isTelexEnabled()) {
            return false
        }

        if (!TelexProcessor.isLatinLetterKey(key)) return false
        if (!processor.isComposing) resumeWordAtCursor(processor)
        return processor.inputLetter(key)
    }

    /** Lets Telex keys keep editing a finished word when the cursor is right behind it. */
    private fun resumeWordAtCursor(processor: TelexProcessor) {
        val cursor = cursorPosition()
        if (cursor <= 0) return
        val word = inputConnectionOps.getTextBeforeCursor(MAX_RESUMED_WORD + 1)
            ?.takeLastWhile(Char::isLetter)
            ?.toString()
            .orEmpty()
        if (word.isEmpty() || word.length > MAX_RESUMED_WORD) return
        if (inputConnectionOps.getTextAfterCursor(1)?.firstOrNull()?.isLetter() == true) return
        processor.resume(word, wordStart = cursor - word.length)
    }

    private fun isDoubleSpace(previousSpaceTime: Long): Boolean {
        if (previousSpaceTime == NEVER || !isDoubleSpacePeriodEnabled()) return false
        if (nowMillis() - previousSpaceTime !in 0..DOUBLE_SPACE_TIMEOUT_MS) return false
        val before = inputConnectionOps.getTextBeforeCursor(2) ?: return false
        return before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()
    }

    private fun endSentence() {
        if (!inputConnectionOps.replaceBeforeCursor(1, ". ")) return
        // An immediate Backspace gives the two spaces back.
        autoCorrectionUndoTracker.record(
            sessionId = editorSessionProvider().id,
            original = "  ",
            corrected = ".",
            trailingText = " "
        )
    }

    /** "ok! " goes back to letters, while "100 " stays for the next number. */
    private fun endsWithSymbolAndSpace(): Boolean {
        val before = inputConnectionOps.getTextBeforeCursor(2) ?: return false
        return before.length == 2 && before[1] == ' ' &&
            !before[0].isLetterOrDigit() && !before[0].isWhitespace()
    }

    private fun wordAtCursor(): String =
        TokenContextParser.parse(inputConnectionOps.getTextBeforeCursor()).currentToken

    /** Ends the composition with exactly the text on screen, whose length the caller relies on. */
    private fun finishTelexAsShown() {
        val processor = telexProcessor?.takeIf { it.isComposing } ?: return
        processor.resetComposing()
        inputConnectionOps.finishComposingText()
    }

    private fun KeyboardAction.changesText(): Boolean = when (this) {
        KeyboardAction.Shift, KeyboardAction.OpenEmoji, is KeyboardAction.SwitchState -> false
        else -> true
    }

    private fun commitTelexComposingIfEnabled(): Boolean {
        val processor = telexProcessor ?: return false
        if (!isTelexEnabled()) {
            return false
        }

        return processor.commitComposing()
    }

    private fun deleteTelexComposingIfEnabled(): Boolean {
        val processor = telexProcessor ?: return false
        if (!isTelexEnabled()) {
            return false
        }

        return processor.backspace()
    }

    private companion object {
        const val UNKNOWN_CURSOR = -1
        const val NEVER = -1L
        const val DOUBLE_SPACE_TIMEOUT_MS = 1_100L
        const val MAX_RESUMED_WORD = 10
        const val DELETE_PREVIEW_LOOKBEHIND = 256
        val ATTACHES_TO_PREVIOUS_WORD = setOf(".", ",", "!", "?", ":", ";", ")", "…")
    }
}
