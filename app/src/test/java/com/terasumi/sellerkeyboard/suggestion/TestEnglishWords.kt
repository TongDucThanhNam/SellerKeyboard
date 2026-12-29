package com.terasumi.sellerkeyboard.suggestion

import java.io.File

/** The word list that is in the app. */
internal object TestEnglishWords {
    val file = File("src/main/assets/english_words.txt")
    val words: EnglishWords by lazy { EnglishWords(file.readBytes()) }
}
