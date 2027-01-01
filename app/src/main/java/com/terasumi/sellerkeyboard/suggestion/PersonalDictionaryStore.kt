package com.terasumi.sellerkeyboard.suggestion

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.Locale

interface PersonalDictionaryStore {
    fun words(): Set<String>
    fun add(word: String): Boolean
    fun remove(word: String): Boolean
    fun clear()
}

class SharedPreferencesPersonalDictionary(context: Context) : PersonalDictionaryStore {
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedWords: Set<String>? = null

    // Held strongly by this store instance (SharedPreferences holds listeners weakly).
    private val invalidator = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == KEY_WORDS) {
            cachedWords = null
        }
    }

    init {
        preferences.registerOnSharedPreferenceChangeListener(invalidator)
    }

    override fun words(): Set<String> {
        cachedWords?.let { return it }
        val loaded = preferences.getStringSet(KEY_WORDS, emptySet())
            ?.toSet()
            .orEmpty()
        cachedWords = loaded
        return loaded
    }

    override fun add(word: String): Boolean {
        val normalized = validatedWord(word) ?: return false
        val current = words()
        if (normalized in current) return false
        val updated = current + normalized
        preferences.edit { putStringSet(KEY_WORDS, updated) }
        cachedWords = updated
        return true
    }

    override fun remove(word: String): Boolean {
        val normalized = word.trim().lowercase(Locale.ROOT)
        val current = words()
        if (normalized !in current) return false
        val updated = current - normalized
        preferences.edit { putStringSet(KEY_WORDS, updated) }
        cachedWords = updated
        return true
    }

    override fun clear() {
        preferences.edit { remove(KEY_WORDS) }
        cachedWords = emptySet()
    }

    private fun validatedWord(word: String): String? {
        val normalized = word.trim().lowercase(Locale.ROOT)
        return normalized.takeIf {
            it.length in 2..64 && it.all { character ->
                character.isLetter() || character == '-' || character == '\''
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "personal_dictionary"
        private const val KEY_WORDS = "words"
    }
}
