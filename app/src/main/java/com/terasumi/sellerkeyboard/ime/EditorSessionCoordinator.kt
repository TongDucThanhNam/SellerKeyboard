package com.terasumi.sellerkeyboard.ime

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.terasumi.sellerkeyboard.settings.KeyboardLanguageMode

class EditorSessionCoordinator {
    val state: MutableState<EditorSession> = mutableStateOf(EditorSession.Inactive)

    fun start(session: EditorSession) {
        state.value = session
    }

    fun finish() {
        state.value = EditorSession.Inactive
    }

    fun updateSurface(surface: ActiveImeSurface) {
        updateActive { it.copy(activeSurface = surface) }
    }

    fun updateCandidateSource(source: ContextStripSource) {
        updateActive { it.copy(candidateSource = source) }
    }

    fun updateLanguageMode(mode: KeyboardLanguageMode) {
        updateActive { it.copy(languageMode = mode) }
    }

    private inline fun updateActive(transform: (EditorSession) -> EditorSession) {
        val current = state.value
        if (current.id != 0L) state.value = transform(current)
    }
}
