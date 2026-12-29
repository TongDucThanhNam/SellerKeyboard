package com.terasumi.sellerkeyboard.vietnamese

/** Words of another language that Telex should leave as they were typed. */
interface KnownWords {
    /** How common [word] is; 0 when it is unknown. Ten more is about four times as common. */
    fun frequencyOf(word: String): Int

    /** How common the most common word that starts with [prefix] is; 0 when there is none. */
    fun bestFrequencyStartingWith(prefix: String): Int
}
