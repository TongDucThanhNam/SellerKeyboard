package com.terasumi.sellerkeyboard.ime

import android.os.SystemClock
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import android.view.inputmethod.CorrectionInfo

/**
 * Narrow adapter around InputConnection so keyboard action dispatch can be tested
 * without depending on Android framework implementations.
 */
interface ImeConnection {
    fun commitText(text: CharSequence, newCursorPosition: Int): Boolean
    fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean
    fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean = false
    fun getSelectedText(flags: Int): CharSequence? = null
    fun getTextBeforeCursor(length: Int, flags: Int): CharSequence? = null
    fun getTextAfterCursor(length: Int, flags: Int): CharSequence? = null
    fun setSelection(start: Int, end: Int): Boolean = false
    fun setComposingRegion(start: Int, end: Int): Boolean = false
    fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean
    fun finishComposingText(): Boolean
    fun performEditorAction(actionCode: Int): Boolean = false
    fun commitCorrection(offset: Int, oldText: CharSequence, newText: CharSequence): Boolean = false
    fun getCursorCapsMode(reqModes: Int): Int = 0
    fun sendKeyEvent(action: Int, keyCode: Int): Boolean
    fun beginBatchEdit(): Boolean
    fun endBatchEdit(): Boolean
}

internal class AndroidImeConnection(
    private val inputConnection: InputConnection
) : ImeConnection {
    private var keyDownTime = 0L

    override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
        return inputConnection.commitText(text, newCursorPosition)
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        return inputConnection.deleteSurroundingText(beforeLength, afterLength)
    }

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean {
        return inputConnection.deleteSurroundingTextInCodePoints(beforeLength, afterLength)
    }

    override fun getSelectedText(flags: Int): CharSequence? {
        return inputConnection.getSelectedText(flags)
    }

    override fun getTextBeforeCursor(length: Int, flags: Int): CharSequence? {
        return inputConnection.getTextBeforeCursor(length, flags)
    }

    override fun getTextAfterCursor(length: Int, flags: Int): CharSequence? {
        return inputConnection.getTextAfterCursor(length, flags)
    }

    override fun setComposingRegion(start: Int, end: Int): Boolean {
        return inputConnection.setComposingRegion(start, end)
    }

    override fun setSelection(start: Int, end: Int): Boolean {
        return inputConnection.setSelection(start, end)
    }

    override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean {
        return inputConnection.setComposingText(text, newCursorPosition)
    }

    override fun finishComposingText(): Boolean {
        return inputConnection.finishComposingText()
    }

    override fun performEditorAction(actionCode: Int): Boolean {
        return inputConnection.performEditorAction(actionCode)
    }

    override fun commitCorrection(
        offset: Int,
        oldText: CharSequence,
        newText: CharSequence
    ): Boolean = inputConnection.commitCorrection(CorrectionInfo(offset, oldText, newText))

    override fun getCursorCapsMode(reqModes: Int): Int {
        return inputConnection.getCursorCapsMode(reqModes)
    }

    override fun sendKeyEvent(action: Int, keyCode: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        if (action == KeyEvent.ACTION_DOWN) keyDownTime = now
        return inputConnection.sendKeyEvent(
            KeyEvent(
                keyDownTime,
                now,
                action,
                keyCode,
                0,
                0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                // Without these the app takes it for a real keyboard and leaves touch mode, which
                // can move the focus away from the text field.
                KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
            )
        )
    }

    override fun beginBatchEdit(): Boolean {
        return inputConnection.beginBatchEdit()
    }

    override fun endBatchEdit(): Boolean {
        return inputConnection.endBatchEdit()
    }
}
