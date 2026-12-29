package com.terasumi.sellerkeyboard.suggestion

import android.content.res.AssetManager
import android.util.Log
import java.io.IOException

/** The one copy of the English words in this process; null until they are read from the app. */
internal object EnglishDictionary {
    @Volatile
    var words: EnglishWords? = null
        private set

    /** Takes a moment, so not for the main thread. Typing goes on without the words if it fails. */
    @Synchronized
    fun load(assets: AssetManager) {
        if (words != null) return
        try {
            words = EnglishWords(assets.open(FILE).use { it.readBytes() })
        } catch (error: IOException) {
            Log.e("EnglishDictionary", "Cannot read $FILE", error)
        }
    }

    private const val FILE = "english_words.txt"
}
