package com.terasumi.sellerkeyboard.ime

import com.terasumi.sellerkeyboard.settings.KeyboardLanguageMode
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorSessionCoordinatorTest {
    @Test
    fun uiEvents_updateOneImmutableSessionModel() {
        val coordinator = EditorSessionCoordinator()
        coordinator.start(EditorSession.Inactive.copy(id = 41L))

        coordinator.updateSurface(ActiveImeSurface.REPLIES)
        coordinator.updateCandidateSource(ContextStripSource.EXPLICIT_SELLER_WORKFLOW)
        coordinator.updateLanguageMode(KeyboardLanguageMode.ENGLISH)

        assertEquals(41L, coordinator.state.value.id)
        assertEquals(ActiveImeSurface.REPLIES, coordinator.state.value.activeSurface)
        assertEquals(
            ContextStripSource.EXPLICIT_SELLER_WORKFLOW,
            coordinator.state.value.candidateSource
        )
        assertEquals(KeyboardLanguageMode.ENGLISH, coordinator.state.value.languageMode)

        coordinator.finish()
        assertEquals(EditorSession.Inactive, coordinator.state.value)
    }

    @Test
    fun inactiveSession_ignoresStaleUpdates() {
        val coordinator = EditorSessionCoordinator()

        coordinator.updateSurface(ActiveImeSurface.PRODUCTS)
        coordinator.updateLanguageMode(KeyboardLanguageMode.ENGLISH)

        assertEquals(EditorSession.Inactive, coordinator.state.value)
    }
}
