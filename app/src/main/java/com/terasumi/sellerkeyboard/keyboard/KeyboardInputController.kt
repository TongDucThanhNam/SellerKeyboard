package com.terasumi.sellerkeyboard.keyboard

import android.text.TextUtils
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.terasumi.sellerkeyboard.ime.AutoCapitalization
import com.terasumi.sellerkeyboard.ime.CursorTrack
import com.terasumi.sellerkeyboard.ime.EditorCapsModeRequest
import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.ime.EditorTextTracker
import com.terasumi.sellerkeyboard.ime.InputConnectionOps
import com.terasumi.sellerkeyboard.ime.SelectionChange
import com.terasumi.sellerkeyboard.ime.policy
import com.terasumi.sellerkeyboard.settings.KeyboardLanguageMode
import com.terasumi.sellerkeyboard.suggestion.CandidateQuery
import com.terasumi.sellerkeyboard.suggestion.TokenContextParser
import com.terasumi.sellerkeyboard.vietnamese.KnownWords
import com.terasumi.sellerkeyboard.vietnamese.TelexEngine
import com.terasumi.sellerkeyboard.vietnamese.TelexProcessor
import com.terasumi.sellerkeyboard.vietnamese.TonePlacement

/** Typing options that may change while the keyboard is open. */
internal interface TypingOptions {
    /** The VI/EN switch on the space bar. */
    val isVietnameseOn: Boolean
    val tonePlacement: TonePlacement
    val isDoubleSpacePeriodOn: Boolean
}

/** Work that follows a key press but must never delay it. */
internal interface TypingObserver {
    fun onTextChanged(session: EditorSession, query: CandidateQuery)
}

/**
 * Everything a key press does to the editor.
 *
 * It belongs to the IME service rather than to a composable: a key handler captured by a
 * composition keeps whatever session, language and shift state it was created with, and typing
 * must not depend on when the UI last recomposed. Main thread only.
 */
internal class KeyboardInputController(
    private val inputConnectionOps: InputConnectionOps,
    private val textTracker: EditorTextTracker,
    private val runtime: KeyboardRuntimeCoordinator,
    private val sessionProvider: () -> EditorSession,
    private val options: TypingOptions,
    private val observer: TypingObserver,
    private val isKeyboardVisible: () -> Boolean = { true },
    englishWords: () -> KnownWords? = { null },
    nowMillis: () -> Long = System::currentTimeMillis,
    doubleTapTimeoutMillis: Long = DEFAULT_SHIFT_DOUBLE_TAP_TIMEOUT_MS
) {
    private val telex = TelexProcessor(inputConnectionOps, TelexEngine(englishWords) { options.tonePlacement })
    private val dispatcher = KeyboardActionDispatcher(
        inputConnectionOps = inputConnectionOps,
        // Feedback is given on touch-down by the key surface, not after the edit.
        performHaptic = {},
        telexProcessor = telex,
        isTelexEnabled = { isTelexActive },
        nowMillis = nowMillis,
        editorSessionProvider = sessionProvider,
        doubleTapTimeoutMillis = doubleTapTimeoutMillis,
        cursorPosition = { if (textTracker.isCursorCollapsed) textTracker.selectionEnd else -1 },
        isDoubleSpacePeriodEnabled = { options.isDoubleSpacePeriodOn }
    )
    private var lastShiftTapTime = 0L

    val composingText: String get() = telex.composingText

    val cursorPosition: Int
        get() = if (textTracker.isSelectionKnown) textTracker.selectionEnd else -1

    /** Counts what the user typed, for what should only last until then. */
    var editCount by mutableIntStateOf(0)
        private set

    /** Whether letters are turned into Vietnamese in this field. */
    val isTelexActive: Boolean
        get() {
            val session = sessionProvider()
            if (!session.policy().canUseTelex) return false
            return when (session.languageMode) {
                KeyboardLanguageMode.VIETNAMESE -> true
                KeyboardLanguageMode.ENGLISH -> false
                KeyboardLanguageMode.VIETNAMESE_ENGLISH -> options.isVietnameseOn
            }
        }

    /** Whether a held delete key has something left to take away. */
    val canDelete: Boolean get() = !textTracker.isCursorCollapsed || textTracker.selectionEnd > 0

    /** Ends the word being typed and returns where the cursor can be dragged to, if that is known. */
    fun beginCursorDrag(): CursorTrack? {
        finishComposing()
        if (!textTracker.isSelectionKnown) return null
        val before = inputConnectionOps.getTextBeforeCursor(DRAG_CONTEXT_UTF16)
        return CursorTrack.ofCharacters(
            before = if (textTracker.isCursorCollapsed) before else before?.let { "$it${selectedText()}" },
            after = inputConnectionOps.getTextAfterCursor(DRAG_CONTEXT_UTF16),
            cursor = maxOf(textTracker.selectionStart, textTracker.selectionEnd),
            reach = UNSEEN_TEXT_REACH
        )
    }

    /** The words that dragging the delete key can select, or null where it only deletes. */
    fun beginDeleteDrag(): CursorTrack? {
        finishComposing()
        if (!textTracker.isCursorCollapsed) return null
        return inputConnectionOps.getTextBeforeCursor(DRAG_CONTEXT_UTF16)
            ?.takeIf(CharSequence::isNotEmpty)
            ?.let { CursorTrack.ofWords(it, textTracker.selectionEnd) }
    }

    fun selectedText(): String = inputConnectionOps.getSelectedText()?.toString().orEmpty()

    fun startSession(keepSurface: Boolean) {
        telex.resetComposing()
        lastShiftTapTime = 0L
        val session = sessionProvider()
        val policy = session.policy()
        val current = runtime.state.value
        val surface = when {
            policy.isNumericField -> KeyboardSurface.NUMBERS
            keepSurface -> current.surface
            else -> KeyboardSurface.ALPHABET
        }
        val shift = when {
            keepSurface && current.shiftMode == ShiftMode.CAPS_LOCK -> ShiftMode.CAPS_LOCK
            policy.canAutoCapitalize && session.initialCapsMode != 0 -> ShiftMode.ONE_SHOT
            else -> ShiftMode.LOWERCASE
        }
        runtime.update(KeyboardRuntimeState(shiftMode = shift, surface = surface))
    }

    /** Brings Shift and the suggestions up to date with the text around the cursor. */
    fun refresh() {
        val session = sessionProvider()
        updateAfterEdit(runtime.state.value, session)
    }

    fun perform(action: KeyboardAction) {
        val session = sessionProvider()
        val result = dispatcher.dispatchRuntime(
            action = action,
            state = runtime.state.value,
            lastShiftTapTime = lastShiftTapTime
        )
        lastShiftTapTime = result.lastShiftTapTime
        if (!action.editsText()) {
            runtime.update(
                if (action == KeyboardAction.ReleaseShift) {
                    result.state.withAutomaticShift(session) { inputConnectionOps.getTextBeforeCursor() }
                } else {
                    result.state
                }
            )
            return
        }
        editCount += 1
        updateAfterEdit(result.state, session)
    }

    /** Shares a single getTextBeforeCursor() read across auto-caps and suggestion parsing. */
    private fun updateAfterEdit(nextState: KeyboardRuntimeState, session: EditorSession) {
        var loaded = false
        var cachedBefore: CharSequence? = null
        val textBefore: () -> CharSequence? = {
            if (!loaded) {
                cachedBefore = inputConnectionOps.getTextBeforeCursor()
                loaded = true
            }
            cachedBefore
        }
        runtime.update(nextState.withAutomaticShift(session, textBefore))
        requestSuggestions(session, textBefore)
    }

    /** Leaves the word being typed in the editor, before something other than a key edits it. */
    fun finishComposing() {
        if (!telex.isComposing) return
        telex.commitComposing()
    }

    fun onSelectionReported(
        oldStart: Int,
        oldEnd: Int,
        newStart: Int,
        newEnd: Int,
        hasComposingRegion: Boolean
    ) {
        val change = textTracker.onSelectionReported(oldStart, oldEnd, newStart, newEnd, hasComposingRegion)
        if (change == SelectionChange.OWN_EDIT) return
        if (telex.isComposing) {
            // The word is no longer where Telex thinks it is. Typing on would rewrite text the
            // user has moved away from, or bring back a message that was just sent.
            telex.resetComposing()
            if (hasComposingRegion) inputConnectionOps.finishComposingText()
        }
        // Both of these read the text around the cursor; nobody needs that while hidden.
        if (isKeyboardVisible()) refresh()
    }

    private fun KeyboardRuntimeState.withAutomaticShift(
        session: EditorSession,
        textBefore: () -> CharSequence?
    ): KeyboardRuntimeState {
        val policy = session.policy()
        if (shiftMode == ShiftMode.CAPS_LOCK || shiftMode == ShiftMode.HELD || !policy.canAutoCapitalize) return this
        val modes = EditorCapsModeRequest.fromInputType(session.inputType)
        val capitalize = when {
            modes == 0 -> false
            // Some editors keep reporting sentence caps until the first word is committed.
            telex.isComposing -> modes and TextUtils.CAP_MODE_CHARACTERS != 0
            else -> textBefore()
                ?.let { AutoCapitalization.shouldCapitalize(it, modes) }
                ?: (inputConnectionOps.getCursorCapsMode(modes) != 0)
        }
        return copy(shiftMode = if (capitalize) ShiftMode.ONE_SHOT else ShiftMode.LOWERCASE)
    }

    private fun requestSuggestions(session: EditorSession, textBefore: () -> CharSequence?) {
        // With a connected keyboard there is no strip to show them in.
        if (session.privacy.isSensitive || !isKeyboardVisible()) return
        val context = TokenContextParser.parse(textBefore())
        observer.onTextChanged(
            session,
            CandidateQuery(
                currentToken = context.currentToken,
                previousToken = context.previousToken,
                rawTelexToken = telex.rawSyllable.takeIf {
                    telex.isComposing && telex.composingText == context.currentToken
                },
                isEnglish = !isTelexActive
            )
        )
    }

    private fun KeyboardAction.editsText(): Boolean = when (this) {
        KeyboardAction.Shift,
        KeyboardAction.HoldShift,
        KeyboardAction.ReleaseShift,
        KeyboardAction.OpenEmoji,
        is KeyboardAction.SwitchState,
        is KeyboardAction.MoveCursorTo,
        is KeyboardAction.PreviewDelete,
        is KeyboardAction.RestoreCursor -> false
        else -> true
    }

    private companion object {
        /** More than a finger can cross, whatever the characters are. */
        const val DRAG_CONTEXT_UTF16 = 512

        /** How far the cursor can be dragged through text that the app does not show. */
        const val UNSEEN_TEXT_REACH = 128
    }
}
