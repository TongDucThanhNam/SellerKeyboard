package com.terasumi.sellerkeyboard.ime

import android.text.TextUtils

/** Decides locally whether the next letter should be a capital. */
object AutoCapitalization {
    private const val SENTENCE_ENDS = ".!?…"
    private const val OPENING = "\"'([{“‘«¿¡"
    private const val CLOSING = "\"')]}”’»"

    fun shouldCapitalize(textBeforeCursor: CharSequence, requestedModes: Int): Boolean {
        if (requestedModes and TextUtils.CAP_MODE_CHARACTERS != 0) return true
        val wantsWords = requestedModes and TextUtils.CAP_MODE_WORDS != 0
        val wantsSentences = requestedModes and TextUtils.CAP_MODE_SENTENCES != 0
        if (!wantsWords && !wantsSentences) return false

        var end = textBeforeCursor.length
        while (end > 0 && textBeforeCursor[end - 1] in OPENING) end--
        if (end == 0) return true
        if (!textBeforeCursor[end - 1].isWhitespace()) return false
        if (wantsWords) return true

        while (end > 0 && textBeforeCursor[end - 1].isWhitespace()) {
            if (textBeforeCursor[end - 1] == '\n') return true
            end--
        }
        while (end > 0 && textBeforeCursor[end - 1] in CLOSING) end--
        return end == 0 || textBeforeCursor[end - 1] in SENTENCE_ENDS
    }
}
