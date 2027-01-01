package com.terasumi.sellerkeyboard.translation

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.keyboard.TranslationKeyboard
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class TranslationKeyboardTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun pendingAvailability_hidesMessagesDisablesActionsAndFailsClosed() {
        val gate = CompletableDeferred<Boolean>()
        val controller = MlKitTranslationController(
            deviceSupportCheck = { gate.await() },
            availabilityDispatcher = Dispatchers.Unconfined
        )
        val context = RuntimeEnvironment.getApplication()
        val unavailable = context.getString(R.string.translate_unavailable)
        val modelNote = context.getString(R.string.translate_model_note)
        val translateLabel = context.getString(R.string.translate)
        val deleteLabel = context.getString(R.string.translate_delete_model)

        rule.setContent {
            TranslationKeyboard(
                controller = controller,
                selectedText = "Xin chao",
                selectionEnd = 8,
                isSensitive = false,
                onInsert = { _, _ -> },
                onReplaceSelection = {},
                onRestoreOriginal = { _, _ -> }
            )
        }
        rule.waitForIdle()

        assertNull(controller.availability.value)
        assertTrue(rule.onAllNodes(hasText(unavailable)).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodes(hasText(modelNote)).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText(translateLabel).assertIsNotEnabled()
        rule.onNodeWithText(deleteLabel).assertIsNotEnabled()

        controller.translate("Xin chao", TranslationDirection.VI_TO_EN, isSensitive = false)
        assertTrue(controller.state.value is TranslationState.Error)

        // Transitioning to supported enables actions and shows the model note.
        gate.complete(true)
        rule.waitUntil(2_000) { controller.availability.value == true }
        rule.waitForIdle()

        assertEquals(true, controller.availability.value)
        assertTrue(rule.onAllNodes(hasText(modelNote)).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodes(hasText(unavailable)).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText(translateLabel).assertIsEnabled()
        rule.onNodeWithText(deleteLabel).assertIsEnabled()
    }

    @Test
    fun unsupportedAvailability_showsUnavailableDisablesActionsAndFailsClosed() {
        val controller = MlKitTranslationController(
            deviceSupportCheck = { false },
            availabilityDispatcher = Dispatchers.Unconfined
        )
        val context = RuntimeEnvironment.getApplication()
        val unavailable = context.getString(R.string.translate_unavailable)
        val modelNote = context.getString(R.string.translate_model_note)
        val translateLabel = context.getString(R.string.translate)
        val deleteLabel = context.getString(R.string.translate_delete_model)

        rule.setContent {
            TranslationKeyboard(
                controller = controller,
                selectedText = "Xin chao",
                selectionEnd = 8,
                isSensitive = false,
                onInsert = { _, _ -> },
                onReplaceSelection = {},
                onRestoreOriginal = { _, _ -> }
            )
        }
        rule.waitUntil(2_000) { controller.availability.value == false }
        rule.waitForIdle()

        assertEquals(false, controller.availability.value)
        assertTrue(rule.onAllNodes(hasText(unavailable)).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodes(hasText(modelNote)).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText(translateLabel).assertIsNotEnabled()
        rule.onNodeWithText(deleteLabel).assertIsNotEnabled()

        controller.translate("Xin chao", TranslationDirection.VI_TO_EN, isSensitive = false)
        assertTrue(controller.state.value is TranslationState.Error)
    }
}
