package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.ui.geometry.Offset
import com.terasumi.sellerkeyboard.ime.EditorSessionRequest
import com.terasumi.sellerkeyboard.ime.EditorSessionResolver
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KeyTouchControllerTest {
    @Test
    fun overlappingFingers_typeInTheOrderTheyLanded() {
        val surface = Surface()
        surface.down(1, "c")
        surface.down(2, "a")
        // The second finger is lifted first, which used to swap the letters.
        surface.up(2, "a")
        surface.up(1, "c")
        surface.down(1, "f")
        surface.down(2, "e")
        surface.up(1, "f")
        surface.up(2, "e")
        assertEquals("cafe", surface.typed())
    }

    @Test
    fun spaceAndLetterOverlap_keepsTheirOrder() {
        val surface = Surface()
        surface.down(1, "a")
        surface.down(2, " ")
        surface.down(3, "b")
        surface.up(1, "a")
        surface.up(3, "b")
        surface.up(2, " ")
        assertEquals("a b", surface.typed())
    }

    @Test
    fun smallDrift_neverDropsOrChangesTheLetter() {
        val surface = Surface()
        val center = surface.center("g")
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center + Offset(60f, 30f))
        surface.touch.onUp(1, center + Offset(70f, 40f), surface.time)
        assertEquals("g", surface.typed())
    }

    @Test
    fun slidingFarToAnotherLetter_typesThatLetter() {
        val surface = Surface()
        surface.down(1, "g")
        surface.touch.onMove(1, surface.center("k"))
        surface.up(1, "k")
        assertEquals("k", surface.typed())
    }

    @Test
    fun longPress_opensAlternativesWithTheHintFirstAndSlidesBetweenThem() {
        val surface = Surface()
        surface.alternatives = mapOf("a" to listOf("@", "á", "à"))
        surface.down(1, "a")
        surface.elapse(300)
        assertEquals("@", surface.touch.panel?.let { it.items[it.selectedIndex] })
        assertNull(surface.touch.previewKey)
        surface.touch.onMove(1, surface.center("a") + Offset(surface.touch.panel!!.cellWidth, 0f))
        surface.up(1, "a")
        assertEquals("á", surface.typed())
        assertNull(surface.touch.panel)
    }

    @Test
    fun alternativesNearTheRightEdge_growToTheLeftAndStayOnScreen() {
        val surface = Surface()
        surface.alternatives = mapOf("p" to listOf("0", "}", "x"))
        surface.down(1, "p")
        surface.elapse(300)
        val panel = checkNotNull(surface.touch.panel)
        assertEquals("0", panel.items[panel.selectedIndex])
        assertTrue(panel.bounds.right <= WIDTH && panel.bounds.left >= 0f)
        surface.touch.onMove(1, surface.center("p") - Offset(panel.cellWidth, 0f))
        surface.up(1, "p")
        assertEquals("}", surface.typed())
    }

    @Test
    fun aHeldLetterWithoutAlternatives_isStillTyped() {
        val surface = Surface()
        surface.down(1, "q")
        surface.elapse(2_000)
        surface.up(1, "q")
        assertEquals("q", surface.typed())
    }

    @Test
    fun shift_actsOnTouchDownAndAppliesToTheVeryNextTouch() {
        val surface = Surface()
        surface.down(1, "shift")
        // Shift is still held when the letter goes down.
        surface.down(2, "b", state = KeyboardState.CAPS)
        surface.up(2, "b", state = KeyboardState.CAPS)
        surface.up(1, "shift")
        assertEquals(listOf(KeyboardAction.Shift, KeyboardAction.KeyPress("B")), surface.actions)
    }

    @Test
    fun slidingFromSymbolsKey_typesOneSymbolAndReturnsToLetters() {
        val surface = Surface()
        surface.down(1, "?123")
        surface.state = KeyboardState.NUMBERS
        surface.up(1, "5")
        assertEquals(
            listOf(
                KeyboardAction.SwitchState(KeyboardState.NUMBERS),
                KeyboardAction.KeyPress("5"),
                KeyboardAction.SwitchState(KeyboardState.NOCAPS)
            ),
            surface.actions
        )
    }

    @Test
    fun spaceDrag_movesTheCursorAndTypesNoSpace() {
        val surface = Surface(cursor = 10)
        val center = surface.center(" ")
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center + Offset(-SLOP - 3 * STEP, 0f))
        surface.touch.onUp(1, center + Offset(-SLOP - 3 * STEP, 0f), surface.time)
        assertTrue(surface.actions.none { it == KeyboardAction.Space })
        val moved = surface.actions.filterIsInstance<KeyboardAction.MoveCursorTo>().last()
        assertTrue(moved.position in 6..7)
        assertEquals(KeyboardAction.FinishCursorMove, surface.actions.last())
    }

    @Test
    fun secondFingerDuringACursorDrag_putsTheCursorBack() {
        val surface = Surface(cursor = 3)
        val center = surface.center(" ")
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center + Offset(120f, 0f))
        surface.touch.onDown(2, center + Offset(120f, -30f), surface.time)
        surface.touch.onUp(2, center + Offset(120f, -30f), surface.time)
        surface.touch.onUp(1, center + Offset(120f, 0f), surface.time)
        assertEquals(KeyboardAction.RestoreCursor(3), surface.actions.last())
        assertEquals("", surface.typed())
    }

    @Test
    fun holdingSpace_switchesTheLanguageOnRelease() {
        val surface = Surface()
        surface.down(1, " ")
        surface.elapse(600)
        assertEquals(0, surface.languageToggles)
        surface.up(1, " ")
        assertEquals(1, surface.languageToggles)
        assertEquals("", surface.typed())
    }

    @Test
    fun tappingDelete_deletesOnceOnRelease() {
        val surface = Surface()
        surface.down(1, "delete")
        assertTrue(surface.actions.isEmpty())
        surface.up(1, "delete")
        assertEquals(listOf<KeyboardAction>(KeyboardAction.Delete), surface.actions)
    }

    @Test
    fun holdingDelete_repeatsThenSpeedsUpToWordsAndStopsOnRelease() {
        val surface = Surface()
        surface.down(1, "delete")
        surface.elapse(700)
        assertTrue(surface.actions.size in 5..8)
        assertTrue(surface.actions.all { it == KeyboardAction.Delete })
        surface.elapse(1_500)
        assertEquals(KeyboardAction.DeleteWord, surface.actions.last())
        surface.up(1, "delete")
        val count = surface.actions.size
        surface.elapse(2_000)
        assertEquals(count, surface.actions.size)
    }

    @Test
    fun closingTheKeyboard_stopsARepeatingDelete() {
        val surface = Surface()
        surface.down(1, "delete")
        surface.elapse(600)
        surface.touch.cancelAll()
        val count = surface.actions.size
        surface.elapse(2_000)
        assertEquals(count, surface.actions.size)
        assertTrue(surface.touch.pressedKeys.isEmpty())
    }

    @Test
    fun swipingLeftOnDelete_selectsThenDeletesOnReleaseOrRestoresWhenTakenBack() {
        val surface = Surface(cursor = 6)
        val center = surface.center("delete")
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center - Offset(SLOP + 2 * DELETE_STEP, 0f))
        val preview = surface.actions.last() as KeyboardAction.PreviewDeleteBackward
        assertEquals(6, preview.cursorPosition)
        surface.touch.onUp(1, center - Offset(SLOP + 2 * DELETE_STEP, 0f), surface.time)
        assertEquals(KeyboardAction.Delete, surface.actions.last())

        surface.actions.clear()
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center - Offset(SLOP + 2 * DELETE_STEP, 0f))
        surface.touch.onMove(1, center)
        surface.touch.onUp(1, center, surface.time)
        assertEquals(KeyboardAction.RestoreCursor(6), surface.actions.last())
    }

    @Test
    fun slidingOffEnter_doesNotSend() {
        val surface = Surface()
        surface.down(1, "enter")
        surface.up(1, "g")
        assertTrue(surface.actions.isEmpty())
        surface.down(1, "enter")
        surface.up(1, "enter")
        assertEquals(1, surface.actions.size)
    }

    @Test
    fun aCancelledTouch_typesNothing() {
        val surface = Surface()
        surface.down(1, "a")
        surface.touch.onCancel(1)
        assertTrue(surface.actions.isEmpty())
        assertTrue(surface.touch.pressedKeys.isEmpty())
    }

    @Test
    fun popup_followsThePressAndDisappearsShortlyAfterRelease() {
        val surface = Surface()
        surface.down(1, "a")
        assertEquals("a", surface.touch.previewKey?.key?.label)
        assertEquals(listOf("a"), surface.touch.pressedKeys.map { it.key.label })
        surface.up(1, "a")
        assertTrue(surface.touch.pressedKeys.isEmpty())
        surface.elapse(200)
        assertNull(surface.touch.previewKey)
    }

    @Test
    fun alternativesOpenedByAccessibility_stayUntilOneIsChosen() {
        val surface = Surface()
        surface.alternatives = mapOf("d" to listOf("₫", "đ"))
        surface.touch.openStickyAlternatives(surface.bounds("d"))
        surface.elapse(5_000)
        assertNotNull(surface.touch.panel)
        surface.touch.chooseAlternative(1)
        assertEquals("đ", surface.typed())
        assertNull(surface.touch.panel)
    }

    @Test
    fun aTapThatIsHandledLate_isStillATap() {
        val surface = Surface()
        surface.alternatives = mapOf("a" to listOf("@"))
        val landed = surface.time
        surface.down(1, "a")
        // The main thread was busy: the timer runs first, although the finger left after 40 ms.
        surface.elapse(900)
        surface.touch.onUp(1, surface.center("a"), landed + 40)
        assertEquals("a", surface.typed())
        assertNull(surface.touch.panel)

        surface.down(1, "a")
        surface.elapse(900)
        surface.up(1, "a")
        assertEquals("a@", surface.typed())
    }

    @Test
    fun holdingTheEmojiKey_switchesKeyboardsWhenThereAreOthers() {
        val surface = Surface()
        surface.offersKeyboardSwitch = true
        surface.down(1, "emoji")
        surface.elapse(600)
        surface.up(1, "emoji")
        assertEquals(1, surface.keyboardSwitches)
        assertTrue(surface.actions.isEmpty())

        surface.down(1, "emoji")
        surface.elapse(100)
        surface.up(1, "emoji")
        surface.elapse(600)
        assertEquals(listOf<KeyboardAction>(KeyboardAction.OpenEmoji), surface.actions)
        assertEquals(1, surface.keyboardSwitches)
    }

    @Test
    fun holdingTheEmojiKey_isAPlainPressWithoutOtherKeyboards() {
        val surface = Surface()
        surface.down(1, "emoji")
        surface.elapse(600)
        surface.up(1, "emoji")
        assertEquals(listOf<KeyboardAction>(KeyboardAction.OpenEmoji), surface.actions)
        assertEquals(0, surface.keyboardSwitches)
    }

    private class Surface(private val cursor: Int = 0) : KeyTouchTarget {
        private val scope = TestScope()
        private val session = EditorSessionResolver.resolve(
            EditorSessionRequest(id = 1, inputType = 1, imeOptions = 0)
        )
        var state = KeyboardState.NOCAPS
        var alternatives: Map<String, List<String>> = emptyMap()
        var languageToggles = 0
        val actions = mutableListOf<KeyboardAction>()
        val time: Long get() = scope.currentTime

        override val geometry: KeyboardGeometry
            get() = KeyboardGeometry.resolve(
                KeyboardLayoutResolver.resolve(session, state, includeNumberRow = true).rows,
                KeyboardDimensions(WIDTH, 160f, 140f, 15f, 24f)
            )

        val touch = KeyTouchController(
            scope = scope,
            config = KeyTouchConfig(
                touchSlop = SLOP,
                cursorStep = STEP,
                deleteStep = DELETE_STEP,
                panelCellWidth = 120f,
                panelCellHeight = 140f,
                panelGap = 18f,
                headroom = 144f,
                spaceHoldMillis = 500
            ),
            target = this
        )

        override fun alternatives(key: KeyboardKeyDefinition) = alternatives[key.label].orEmpty()
        override fun beginCursorGesture() = cursor
        override fun onKeyDown() = Unit
        override fun onAction(action: KeyboardAction) {
            actions += action
        }
        override fun onToggleLanguage() {
            languageToggles += 1
        }
        override var offersKeyboardSwitch = false
        var keyboardSwitches = 0
        override fun onSwitchKeyboard() {
            keyboardSwitches += 1
        }

        fun bounds(name: String): KeyBounds = geometry.keys.first { bounds ->
            when (name) {
                " " -> bounds.key.role == KeyboardKeyRole.SPACE
                "shift" -> bounds.key.role == KeyboardKeyRole.SHIFT
                "delete" -> bounds.key.role == KeyboardKeyRole.DELETE
                "enter" -> bounds.key.role == KeyboardKeyRole.ENTER
                "emoji" -> bounds.key.role == KeyboardKeyRole.EMOJI
                else -> bounds.key.label.equals(name, ignoreCase = true)
            }
        }

        fun center(name: String): Offset = bounds(name).visual.center

        fun down(finger: Long, name: String, state: KeyboardState = this.state) {
            this.state = state
            touch.onDown(finger, center(name), time)
        }

        fun up(finger: Long, name: String, state: KeyboardState = this.state) {
            this.state = state
            touch.onUp(finger, center(name), time)
        }

        fun elapse(millis: Long) {
            scope.advanceTimeBy(millis)
            scope.runCurrent()
        }

        fun typed(): String = actions.joinToString("") { action ->
            when (action) {
                is KeyboardAction.KeyPress -> action.key
                KeyboardAction.Space -> " "
                else -> ""
            }
        }
    }

    private companion object {
        const val WIDTH = 1080f
        const val SLOP = 24f
        const val STEP = 33f
        const val DELETE_STEP = 72f
    }
}
