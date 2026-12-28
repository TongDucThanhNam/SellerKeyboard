package com.terasumi.sellerkeyboard.ime

import android.view.KeyEvent

/**
 * A text field in another app: it applies edits at once but reports its selection later, in order,
 * the way the framework delivers onUpdateSelection.
 */
internal class FakeEditor(initial: String = "") : ImeConnection {
    data class Report(
        val oldStart: Int,
        val oldEnd: Int,
        val newStart: Int,
        val newEnd: Int,
        val hasComposingRegion: Boolean
    )

    private val content = StringBuilder(initial)
    var selectionStart = initial.length
        private set
    var selectionEnd = initial.length
        private set
    private var composingStart = -1
    private var composingEnd = -1
    private var reportedStart = selectionStart
    private var reportedEnd = selectionEnd
    private var batchDepth = 0
    val reports = ArrayDeque<Report>()
    var readCount = 0
        private set
    var performedAction: Int? = null
        private set

    val text: String get() = content.toString()
    val composing: String
        get() = if (composingStart < 0) "" else content.substring(composingStart, composingEnd)

    /** The user taps somewhere in the text. */
    fun moveCursor(position: Int) {
        selectionStart = position
        selectionEnd = position
        report()
    }

    /** The app replaces its text, as a chat app does after its own Send button. */
    fun replaceAll(text: String) {
        content.setLength(0)
        content.append(text)
        composingStart = -1
        composingEnd = -1
        selectionStart = text.length
        selectionEnd = text.length
        report()
    }

    override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
        replaceTarget(text)
        composingStart = -1
        composingEnd = -1
        report()
        return true
    }

    override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean {
        val start = replaceTarget(text)
        composingStart = if (text.isEmpty()) -1 else start
        composingEnd = if (text.isEmpty()) -1 else start + text.length
        report()
        return true
    }

    override fun setComposingRegion(start: Int, end: Int): Boolean {
        composingStart = start
        composingEnd = end
        return true
    }

    override fun finishComposingText(): Boolean {
        composingStart = -1
        composingEnd = -1
        return true
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        val start = (selectionStart - beforeLength).coerceAtLeast(0)
        content.delete(start, selectionStart)
        selectionEnd -= selectionStart - start
        selectionStart = start
        report()
        return true
    }

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean =
        deleteSurroundingText(
            selectionStart - content.offsetByCodePoints(selectionStart, -beforeLength),
            afterLength
        )

    override fun getSelectedText(flags: Int): CharSequence? {
        readCount++
        return if (selectionStart == selectionEnd) null else content.substring(selectionStart, selectionEnd)
    }

    override fun getTextBeforeCursor(length: Int, flags: Int): CharSequence {
        readCount++
        return content.substring((selectionStart - length).coerceAtLeast(0), selectionStart)
    }

    override fun getTextAfterCursor(length: Int, flags: Int): CharSequence {
        readCount++
        return content.substring(selectionEnd, (selectionEnd + length).coerceAtMost(content.length))
    }

    override fun setSelection(start: Int, end: Int): Boolean {
        selectionStart = start
        selectionEnd = end
        report()
        return true
    }

    override fun performEditorAction(actionCode: Int): Boolean {
        performedAction = actionCode
        return true
    }

    override fun sendKeyEvent(action: Int, keyCode: Int): Boolean {
        if (action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) commitText("\n", 1)
        return true
    }

    override fun beginBatchEdit(): Boolean {
        batchDepth++
        return true
    }

    override fun endBatchEdit(): Boolean {
        batchDepth--
        report()
        return true
    }

    private fun replaceTarget(text: CharSequence): Int {
        val start = if (composingStart >= 0) composingStart else minOf(selectionStart, selectionEnd)
        val end = if (composingStart >= 0) composingEnd else maxOf(selectionStart, selectionEnd)
        content.replace(start, end, text.toString())
        selectionStart = start + text.length
        selectionEnd = selectionStart
        return start
    }

    private fun report() {
        if (batchDepth > 0) return
        if (selectionStart == reportedStart && selectionEnd == reportedEnd) return
        reports += Report(reportedStart, reportedEnd, selectionStart, selectionEnd, composingStart >= 0)
        reportedStart = selectionStart
        reportedEnd = selectionEnd
    }
}
