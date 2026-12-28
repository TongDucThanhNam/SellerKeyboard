package com.terasumi.sellerkeyboard.vietnamese

import com.terasumi.sellerkeyboard.ime.InputConnectionOps

/** Keeps the word being typed as a composing region in the editor. */
class TelexProcessor(
    private val inputConnectionOps: InputConnectionOps,
    private val engine: TelexEngine = TelexEngine()
) {
    var rawSyllable: String = ""
        private set

    var composingText: String = ""
        private set

    /**
     * Set when the visible text can no longer be expressed as Telex keys (for example "tes" left
     * over from an escaped "test"); further letters are then appended as they are.
     */
    private var isLiteral = false

    val isComposing: Boolean
        get() = composingText.isNotEmpty()

    fun inputLetter(key: String): Boolean {
        if (!key.isSingleLatinLetter()) {
            return false
        }

        val nextRaw = rawSyllable + key
        val nextText = if (isLiteral) composingText + key else engine.transform(nextRaw)
        if (!inputConnectionOps.setComposingText(nextText)) return false
        rawSyllable = nextRaw
        composingText = nextText
        return true
    }

    /**
     * Continues a word that is already in the editor, so "viet" + j typed after moving the cursor
     * back still gives "việt". Returns false, leaving the editor untouched, when that is not
     * possible.
     */
    fun resume(word: String, wordStart: Int): Boolean {
        if (isComposing || word.isEmpty()) return false
        val raw = engine.decompose(word) ?: return false
        if (!inputConnectionOps.setComposingRegion(wordStart, wordStart + word.length)) return false
        rawSyllable = raw
        composingText = word
        isLiteral = false
        return true
    }

    /** Removes the last visible character, not the last key: "đường" becomes "đườn". */
    fun backspace(): Boolean {
        if (!isComposing) {
            return false
        }

        val remaining = composingText.dropLast(1)
        if (remaining.isEmpty()) {
            resetComposing()
            return inputConnectionOps.clearComposingText()
        }
        val raw = engine.decompose(remaining)
        isLiteral = raw == null
        rawSyllable = raw ?: remaining
        composingText = raw?.let(engine::transform) ?: remaining
        return inputConnectionOps.setComposingText(composingText)
    }

    /** The text [commitComposing] would leave behind. */
    fun completedText(): String =
        if (isLiteral || !isComposing) composingText else engine.complete(rawSyllable)

    fun commitComposing(): Boolean {
        if (!isComposing) {
            return false
        }

        val shown = composingText
        val completed = completedText()
        resetComposing()
        return if (completed == shown) {
            inputConnectionOps.finishComposingText()
        } else {
            // commitText replaces the composing region.
            inputConnectionOps.commitText(completed)
        }
    }

    /** Commits [text] in place of the word being typed. */
    fun replaceComposing(text: String): Boolean {
        if (!isComposing) return false
        resetComposing()
        return inputConnectionOps.commitText(text)
    }

    /** Forgets the word without touching the editor, for when the editor changed underneath. */
    fun resetComposing() {
        rawSyllable = ""
        composingText = ""
        isLiteral = false
    }

    companion object {
        fun isLatinLetterKey(key: String): Boolean {
            return key.isSingleLatinLetter()
        }
    }
}

private fun String.isSingleLatinLetter(): Boolean {
    if (length != 1) {
        return false
    }

    val char = this[0]
    return char in 'a'..'z' || char in 'A'..'Z'
}
