package com.terasumi.sellerkeyboard.ime

/** What happened to the editor when it reported a new selection. */
enum class SelectionChange {
    /** The report describes an edit this keyboard made itself, possibly several edits ago. */
    OWN_EDIT,

    /** The app or the user changed the text or moved the cursor. */
    EXTERNAL
}

/**
 * Predicts the editor's cursor and the text in front of it from the edits this keyboard sends.
 *
 * Reading them back with InputConnection is a blocking call into the other app, and the editor's
 * own reports arrive late. The prediction answers most reads locally and tells a late report of
 * our own edit apart from a real change, such as a chat app clearing the field after Send.
 *
 * Main thread only.
 */
class EditorTextTracker {
    var selectionStart: Int = UNKNOWN
        private set
    var selectionEnd: Int = UNKNOWN
        private set
    var composingLength: Int = 0
        private set

    private val before = StringBuilder()
    private var isTextKnown = false

    /** True when [before] reaches back to the very start of the text. */
    private var reachesStart = false

    val isSelectionKnown: Boolean get() = selectionStart >= 0 && selectionEnd >= 0
    val isCursorCollapsed: Boolean get() = isSelectionKnown && selectionStart == selectionEnd

    fun start(selectionStart: Int, selectionEnd: Int, textBeforeCursor: CharSequence? = null) {
        this.selectionStart = selectionStart
        this.selectionEnd = selectionEnd
        composingLength = 0
        forgetText()
        if (textBeforeCursor != null && isCursorCollapsed) {
            learnText(textBeforeCursor, requestedLength = Int.MAX_VALUE)
            reachesStart = textBeforeCursor.length >= selectionStart
        }
    }

    /** Local answer for [length] characters before the cursor, or null when the editor must be asked. */
    fun textBefore(length: Int): String? {
        if (!isTextKnown) return null
        if (before.length < length && !reachesStart) return null
        return before.substring((before.length - length).coerceAtLeast(0))
    }

    fun learnText(text: CharSequence, requestedLength: Int) {
        before.setLength(0)
        before.append(text)
        isTextKnown = true
        reachesStart = text.length < requestedLength
    }

    fun onCommit(text: CharSequence) = replaceComposing(text, nextComposingLength = 0)

    fun onCompose(text: CharSequence) = replaceComposing(text, nextComposingLength = text.length)

    fun onFinishComposing() {
        composingLength = 0
    }

    fun onComposingRegion(start: Int, end: Int) {
        composingLength = if (isCursorCollapsed && end == selectionEnd) end - start else 0
    }

    fun onDeleteBefore(utf16Length: Int) {
        if (composingLength > 0 || !isCursorCollapsed) {
            forget()
            return
        }
        val deleted = utf16Length.coerceAtMost(selectionStart)
        selectionStart -= deleted
        selectionEnd = selectionStart
        dropLast(deleted)
    }

    fun onDeleteCodePointsBefore(count: Int) {
        val known = textBefore(count * 2)
        if (known == null) {
            forget()
            return
        }
        var start = known.length
        repeat(count) { if (start > 0) start = known.offsetByCodePoints(start, -1) }
        onDeleteBefore(known.length - start)
    }

    fun onSelect(start: Int, end: Int) {
        val movedLeftBy = selectionStart - start
        if (isTextKnown && isCursorCollapsed && start == end && movedLeftBy >= 0 && movedLeftBy <= before.length) {
            dropLast(movedLeftBy)
        } else {
            forgetText()
        }
        selectionStart = start
        selectionEnd = end
    }

    /** An edit whose result cannot be predicted was sent; trust the next report. */
    fun forget() {
        selectionStart = UNKNOWN
        selectionEnd = UNKNOWN
        composingLength = 0
        forgetText()
    }

    fun onSelectionReported(
        oldStart: Int,
        oldEnd: Int,
        newStart: Int,
        newEnd: Int,
        hasComposingRegion: Boolean
    ): SelectionChange {
        if (!isSelectionKnown) {
            selectionStart = newStart
            selectionEnd = newEnd
            forgetText()
            // Without a prediction, a lost composing region is the only evidence of a change.
            return if (hasComposingRegion) SelectionChange.OWN_EDIT else SelectionChange.EXTERNAL
        }
        if (isOwnEdit(oldStart, oldEnd, newStart, newEnd)) return SelectionChange.OWN_EDIT
        selectionStart = newStart
        selectionEnd = newEnd
        composingLength = 0
        forgetText()
        return SelectionChange.EXTERNAL
    }

    private fun isOwnEdit(oldStart: Int, oldEnd: Int, newStart: Int, newEnd: Int): Boolean {
        if (newStart == selectionStart && newEnd == selectionEnd) return true
        val editorMovedAwayFromPrediction = oldStart == selectionStart && oldEnd == selectionEnd
        if (editorMovedAwayFromPrediction) return false
        // Reports lag behind fast typing. One that is still heading for the predicted position
        // describes an earlier edit of ours.
        return newStart == newEnd &&
            (newStart - oldStart).toLong() * (selectionStart - newStart) >= 0 &&
            (newEnd - oldEnd).toLong() * (selectionEnd - newEnd) >= 0
    }

    private fun replaceComposing(text: CharSequence, nextComposingLength: Int) {
        if (isSelectionKnown) {
            val replacedSelection = selectionStart != selectionEnd && composingLength == 0
            if (replacedSelection) {
                selectionStart = minOf(selectionStart, selectionEnd)
            }
            selectionStart = (selectionStart - composingLength).coerceAtLeast(0) + text.length
            selectionEnd = selectionStart
        }
        if (isTextKnown) {
            dropLast(composingLength)
            before.append(text)
            trim()
        }
        composingLength = nextComposingLength
    }

    private fun dropLast(length: Int) {
        if (!isTextKnown) return
        if (length > before.length) {
            forgetText()
        } else {
            before.setLength(before.length - length)
        }
    }

    private fun trim() {
        if (before.length <= MAX_TEXT) return
        before.delete(0, before.length - MAX_TEXT / 2)
        reachesStart = false
    }

    private fun forgetText() {
        before.setLength(0)
        isTextKnown = false
        reachesStart = false
    }

    private companion object {
        const val UNKNOWN = -1
        const val MAX_TEXT = 1_024
    }
}
