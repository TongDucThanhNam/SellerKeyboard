package com.terasumi.sellerkeyboard.performance

import android.content.Context
import android.text.InputType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.terasumi.sellerkeyboard.clipboard.ClipboardSource
import com.terasumi.sellerkeyboard.feedback.FeedbackKind
import com.terasumi.sellerkeyboard.ime.ContextStripSource
import com.terasumi.sellerkeyboard.ime.CursorTrack
import com.terasumi.sellerkeyboard.ime.EditorSessionRequest
import com.terasumi.sellerkeyboard.ime.EditorSessionResolver
import com.terasumi.sellerkeyboard.keyboard.KeyTouchConfig
import com.terasumi.sellerkeyboard.keyboard.KeyTouchController
import com.terasumi.sellerkeyboard.keyboard.KeyTouchTarget
import com.terasumi.sellerkeyboard.keyboard.KeyboardAction
import com.terasumi.sellerkeyboard.keyboard.KeyboardDimensions
import com.terasumi.sellerkeyboard.keyboard.KeyboardGeometry
import com.terasumi.sellerkeyboard.keyboard.KeyboardKeyDefinition
import com.terasumi.sellerkeyboard.keyboard.KeyboardLayoutResolver
import com.terasumi.sellerkeyboard.keyboard.KeyboardState
import com.terasumi.sellerkeyboard.profile.KeyboardProfile
import com.terasumi.sellerkeyboard.profile.SharedPreferencesAppProfileStore
import com.terasumi.sellerkeyboard.seller.ProductReply
import com.terasumi.sellerkeyboard.seller.SellerSearchNormalizer
import com.terasumi.sellerkeyboard.seller.SharedPreferencesProductReplyStore
import com.terasumi.sellerkeyboard.service.ImeHarness
import com.terasumi.sellerkeyboard.service.imeComposeRule
import com.terasumi.sellerkeyboard.settings.KeyboardSettingsRepository
import com.terasumi.sellerkeyboard.suggestion.ProtectedTokenClassifier
import com.terasumi.sellerkeyboard.suggestion.SharedPreferencesPersonalDictionary
import com.terasumi.sellerkeyboard.vietnamese.WordKey
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeyboardPerformanceRegressionTest {
    @get:Rule
    val rule = imeComposeRule()

    @Test
    fun disablingClipboardHistory_stopsReaderAndClearsInMemoryItemsImmediately() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        val settings = KeyboardSettingsRepository(ime.service)
        settings.clipboardHistoryEnabled = true
        val repo = ime.service.clipboardRepository()
        repo.saveText("Don hang 123", ClipboardSource.SystemClipboard)
        assertTrue("Clipboard history should contain saved item", repo.observeRecent().value.isNotEmpty())
        assertTrue("Clipboard reader should be running for normal field", ime.service.fieldScopedStateSnapshot().clipboardReaderStarted)

        settings.clipboardHistoryEnabled = false
        rule.waitForIdle()

        assertFalse(
            "Disabling clipboard history must stop reader immediately without waiting for next field",
            ime.service.fieldScopedStateSnapshot().clipboardReaderStarted
        )
        assertTrue(
            "Disabling clipboard history must clear in-memory items immediately",
            repo.observeRecent().value.isEmpty()
        )
    }

    @Test
    fun typingCandidates_reportStripSourceOutOfEditorSession() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.type("khoong")
        rule.waitUntil(2_000) { rule.onAllNodes(hasText("kh\u00F4ng")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(ContextStripSource.TEXT_CANDIDATE, ime.service.fieldScopedStateSnapshot().candidateSource)
    }

    @Test
    fun sharedPreferencesCaches_stayCoherentAcrossStoreInstances() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val profA = SharedPreferencesAppProfileStore(context)
        val profB = SharedPreferencesAppProfileStore(context)
        profA.saveProfile(KeyboardProfile.Global.copy(id = "p1", name = "Shop A"))
        assertEquals(listOf("Shop A"), profB.profiles().filter { it.id == "p1" }.map { it.name })
        profB.saveProfile(KeyboardProfile.Global.copy(id = "p1", name = "Shop B"))
        assertEquals(listOf("Shop B"), profA.profiles().filter { it.id == "p1" }.map { it.name })

        val dictA = SharedPreferencesPersonalDictionary(context)
        val dictB = SharedPreferencesPersonalDictionary(context)
        dictA.clear()
        assertTrue(dictA.add("shopee"))
        assertTrue("shopee" in dictB.words())
        assertTrue(dictB.add("lazada"))
        assertTrue("lazada" in dictA.words())
        assertTrue(dictA.remove("shopee"))
        assertFalse("shopee" in dictB.words())

        val prodA = SharedPreferencesProductReplyStore(context)
        val prodB = SharedPreferencesProductReplyStore(context)
        prodA.save(ProductReply(id = "sku1", name = "Ao thun", updatedAtMillis = 1L))
        assertTrue(prodB.list().any { it.id == "sku1" })
        prodB.delete("sku1")
        assertFalse(prodA.list().any { it.id == "sku1" })
    }

    @Test
    fun wordKeyAndNormalizer_matchExactNfdAcrossAllVietnameseCharacters() {
        val sampleWords = listOf(
            "kh\u00F4ng", "\u0111\u01B0\u1EE3c", "chuy\u1EC3n", "kho\u1EA3n", "ng\u01B0\u1EDDi",
            "mi\u1EC5n", "ph\u00ED", "gi\u1EA3m", "gi\u00E1", "S\u00E0i G\u00F2n", "\u0110\u00C0 N\u1EB4NG",
            "  Ph\u00ED   v\u1EADn\t chuy\u1EC3n  "
        )
        for (word in sampleWords) {
            val expectedNorm = Normalizer
                .normalize(word.lowercase(Locale.ROOT).replace('\u0111', 'd'), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            assertEquals("Mismatch for $word", expectedNorm, SellerSearchNormalizer.normalize(word))
        }
        // Verify WordKey prefix semantics for toned vs untoned Vietnamese words
        assertTrue(WordKey.of("gia").isPrefixOf(WordKey.of("gi\u00E1")))
        assertTrue(WordKey.of("gia").isPrefixOf(WordKey.of("giao")))
        assertFalse(WordKey.of("gi\u00E1").isPrefixOf(WordKey.of("giao")))
        assertTrue(WordKey.of("\u0111\u01B0\u1EE3").isPrefixOf(WordKey.of("\u0111\u01B0\u1EE3c")))
        assertTrue(WordKey.of("DUOC").isPrefixOf(WordKey.of("\u0111\u01B0\u1EE3c")))
    }

    @Test
    fun protectedTokenClassifier_preservesExactDetectionWithFastPath() {
        assertTrue(ProtectedTokenClassifier.isProtected("#sale"))
        assertTrue(ProtectedTokenClassifier.isProtected("@shop"))
        assertTrue(ProtectedTokenClassifier.isProtected("user@example.com"))
        assertTrue(ProtectedTokenClassifier.isProtected("https://shopee.vn/item"))
        assertTrue(ProtectedTokenClassifier.isProtected("www.example.com"))
        assertTrue(ProtectedTokenClassifier.isProtected("0912345678"))
        assertTrue(ProtectedTokenClassifier.isProtected("250k"))
        assertTrue(ProtectedTokenClassifier.isProtected("SKU-1234"))
        assertTrue(ProtectedTokenClassifier.isProtected("AB12"))
        assertTrue(ProtectedTokenClassifier.isProtected("PROMO-SALE"))
        assertTrue(ProtectedTokenClassifier.isProtected("dh-ab"))
        assertTrue(ProtectedTokenClassifier.isProtected("CODE:FREESHIP"))
        assertFalse(ProtectedTokenClassifier.isProtected("kh\u00F4ng"))
        assertFalse(ProtectedTokenClassifier.isProtected("shipping"))
        assertFalse(ProtectedTokenClassifier.isProtected("hello"))
        assertFalse(ProtectedTokenClassifier.isProtected("   "))
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun keyTouchController_avoidsAlternativesAllocationOnQuickTapAndCancelsStaleFade() {
        val scope = TestScope()
        val session = EditorSessionResolver.resolve(
            EditorSessionRequest(id = 1, inputType = InputType.TYPE_CLASS_TEXT, imeOptions = 0)
        )
        val geo = KeyboardGeometry.resolve(
            KeyboardLayoutResolver.resolve(session, KeyboardState.NOCAPS, true).rows,
            KeyboardDimensions.even(1080f, rowPitch = 160f, horizontalGap = 15f, verticalGap = 24f, numberRowPitch = 140f)
        )
        var alternativesCalls = 0
        var activeFades = 0
        val controller = KeyTouchController(
            scope = scope,
            config = KeyTouchConfig(
                cursorDragStart = 54f,
                deleteDragStart = 72f,
                cursorStep = 33f,
                deleteStep = 72f,
                panelCellWidth = 120f,
                panelCellHeight = 140f,
                panelGap = 18f,
                headroom = 144f,
                spaceHoldMillis = 500,
                alternativesHoldMillis = 280
            ),
            target = object : KeyTouchTarget {
                override val geometry: KeyboardGeometry = geo
                override fun hasAlternatives(key: KeyboardKeyDefinition): Boolean = key.label == "a"
                override fun alternatives(key: KeyboardKeyDefinition): List<String> {
                    alternativesCalls++
                    return if (key.label == "a") listOf("\u00E1", "\u00E0") else emptyList()
                }
                override fun beginCursorDrag(): CursorTrack? = null
                override fun beginDeleteDrag(): CursorTrack? = null
                override fun onFeedback(kind: FeedbackKind) = Unit
                override fun onAction(action: KeyboardAction) = Unit
                override val offersLanguageSwitch = false
                override fun onToggleLanguage() = Unit
                override val offersKeyboardSwitch = false
                override fun onSwitchKeyboard() = Unit
            },
            fadeOut = { millis, onChange ->
                activeFades++
                try {
                    delay(millis.toLong())
                    onChange(0f)
                } finally {
                    activeFades--
                }
            }
        )
        val aCenter: Offset = geo.keys.first { it.key.label == "a" }.visual.center
        // Quick tap should never invoke alternatives()
        controller.onDown(1L, aCenter, 0L)
        scope.advanceTimeBy(40L)
        controller.onUp(1L, aCenter, 40L)
        scope.runCurrent()
        assertEquals(0, alternativesCalls)

        // Rapid re-tap of the same key cancels the earlier fade coroutine
        controller.onDown(2L, aCenter, 50L)
        scope.runCurrent()
        assertEquals("Earlier fade job should be cancelled on re-tap", 0, activeFades)
        controller.onUp(2L, aCenter, 90L)
        scope.advanceTimeBy(500L)
        scope.runCurrent()
        assertEquals(0, activeFades)
    }

    @Test
    fun shiftAndCapsLock_updateTalkBackAndTypedCaseWithoutLayoutChange() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        assertTrue(rule.onAllNodes(hasContentDescription("a")).fetchSemanticsNodes().isNotEmpty())

        // Single Shift switches TalkBack description to uppercase and commits uppercase.
        rule.onNodeWithContentDescription("Shift off").performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodes(hasContentDescription("Shift on")).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodes(hasContentDescription("A")).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithContentDescription("A").performClick()
        rule.waitForIdle()
        assertEquals("A", ime.text)
        // Auto-releases Shift back to lowercase after one character.
        assertTrue(rule.onAllNodes(hasContentDescription("Shift off")).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodes(hasContentDescription("a")).fetchSemanticsNodes().isNotEmpty())

        // Double Shift enables Caps Lock and keeps uppercase for multiple taps.
        rule.onNodeWithContentDescription("Shift off").performClick()
        rule.onNodeWithContentDescription("Shift on").performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodes(hasContentDescription("Caps Lock on")).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithContentDescription("A").performClick()
        rule.onNodeWithContentDescription("B").performClick()
        rule.waitForIdle()
        assertEquals("AAB", ime.text)
    }
}