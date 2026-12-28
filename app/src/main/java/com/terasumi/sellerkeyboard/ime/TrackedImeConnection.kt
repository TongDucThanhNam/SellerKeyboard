package com.terasumi.sellerkeyboard.ime

/** Reports every edit to [tracker] and answers reads from it, so typing rarely waits on the app. */
internal class TrackedImeConnection(
    private val delegate: ImeConnection,
    private val tracker: EditorTextTracker
) : ImeConnection {
    override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean =
        delegate.commitText(text, newCursorPosition).also { accepted ->
            if (accepted && newCursorPosition == 1) tracker.onCommit(text) else tracker.forget()
        }

    override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean =
        delegate.setComposingText(text, newCursorPosition).also { accepted ->
            if (accepted && newCursorPosition == 1) tracker.onCompose(text) else tracker.forget()
        }

    override fun setComposingRegion(start: Int, end: Int): Boolean =
        delegate.setComposingRegion(start, end).also { accepted ->
            if (accepted) tracker.onComposingRegion(start, end)
        }

    override fun finishComposingText(): Boolean =
        delegate.finishComposingText().also { tracker.onFinishComposing() }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean =
        delegate.deleteSurroundingText(beforeLength, afterLength).also { accepted ->
            if (accepted) tracker.onDeleteBefore(beforeLength) else tracker.forget()
        }

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean =
        delegate.deleteSurroundingTextInCodePoints(beforeLength, afterLength).also { accepted ->
            if (accepted) tracker.onDeleteCodePointsBefore(beforeLength)
        }

    override fun getSelectedText(flags: Int): CharSequence? =
        if (tracker.isCursorCollapsed) null else delegate.getSelectedText(flags)

    override fun getTextBeforeCursor(length: Int, flags: Int): CharSequence? {
        tracker.textBefore(length)?.let { return it }
        val requested = maxOf(length, MIN_READ)
        val text = delegate.getTextBeforeCursor(requested, flags) ?: return null
        tracker.learnText(text, requested)
        return text.subSequence((text.length - length).coerceAtLeast(0), text.length)
    }

    override fun getTextAfterCursor(length: Int, flags: Int): CharSequence? =
        delegate.getTextAfterCursor(length, flags)

    override fun setSelection(start: Int, end: Int): Boolean =
        delegate.setSelection(start, end).also { accepted ->
            if (accepted) tracker.onSelect(start, end) else tracker.forget()
        }

    override fun performEditorAction(actionCode: Int): Boolean =
        delegate.performEditorAction(actionCode).also { tracker.forget() }

    override fun commitCorrection(
        offset: Int,
        oldText: CharSequence,
        newText: CharSequence
    ): Boolean = delegate.commitCorrection(offset, oldText, newText)

    override fun getCursorCapsMode(reqModes: Int): Int = delegate.getCursorCapsMode(reqModes)

    override fun sendKeyEvent(action: Int, keyCode: Int): Boolean =
        delegate.sendKeyEvent(action, keyCode).also { tracker.forget() }

    override fun beginBatchEdit(): Boolean = delegate.beginBatchEdit()

    override fun endBatchEdit(): Boolean = delegate.endBatchEdit()

    private companion object {
        const val MIN_READ = 256
    }
}
