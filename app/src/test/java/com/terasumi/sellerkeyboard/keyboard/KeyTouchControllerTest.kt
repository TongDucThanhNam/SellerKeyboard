package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.ui.geometry.Offset
import com.terasumi.sellerkeyboard.ime.EditorSessionRequest
import com.terasumi.sellerkeyboard.ime.EditorSessionResolver
import com.terasumi.sellerkeyboard.feedback.FeedbackKind
import com.terasumi.sellerkeyboard.ime.CursorTrack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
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
        assertEquals(emptyList<String>(), surface.popups())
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
        assertEquals(listOf("B"), surface.actions.filterIsInstance<KeyboardAction.KeyPress>().map { it.key })
        assertEquals(KeyboardAction.Shift, surface.actions.first())
    }

    @Test
    fun liftingShiftBeforeTheLetter_stillTypesACapital() {
        val surface = Surface()
        surface.down(1, "shift")
        surface.down(2, "b", state = KeyboardState.CAPS)
        surface.up(1, "shift")
        surface.up(2, "b")
        assertEquals(listOf("B"), surface.actions.filterIsInstance<KeyboardAction.KeyPress>().map { it.key })
    }

    @Test
    fun holdingShift_lastsForEveryLetterUntilItIsLifted() {
        val surface = Surface()
        surface.down(1, "shift")
        surface.tap(2, "a", state = KeyboardState.CAPS)
        surface.tap(2, "b", state = KeyboardState.CAPS)
        surface.up(1, "shift")
        assertEquals(
            listOf(
                KeyboardAction.Shift,
                KeyboardAction.HoldShift,
                KeyboardAction.KeyPress("A"),
                KeyboardAction.KeyPress("B"),
                KeyboardAction.ReleaseShift
            ),
            surface.actions
        )
    }

    @Test
    fun aHeldShiftThatIsTakenAway_isReleasedToo() {
        val surface = Surface()
        surface.down(1, "shift")
        surface.tap(2, "a", state = KeyboardState.CAPS)
        surface.touch.cancelAll()
        assertEquals(KeyboardAction.ReleaseShift, surface.actions.last())
    }

    @Test
    fun holdingTheSymbolsKey_returnsToLettersOnceItIsLifted() {
        val surface = Surface()
        surface.down(1, "?123")
        surface.tap(2, "5", state = KeyboardState.NUMBERS)
        surface.tap(2, "0", state = KeyboardState.NUMBERS)
        assertEquals("50", surface.typed())
        surface.touch.onUp(1, surface.center("?ABC"), surface.time)
        assertEquals(KeyboardAction.SwitchState(KeyboardState.NOCAPS), surface.actions.last())
    }

    @Test
    fun tappingTheSymbolsKeyInAHurry_staysOnTheSymbols() {
        val surface = Surface()
        surface.down(1, "?123")
        surface.down(2, "5", state = KeyboardState.NUMBERS)
        surface.touch.onUp(1, surface.center("?ABC"), surface.time)
        surface.up(2, "5")
        assertEquals(
            listOf(KeyboardAction.SwitchState(KeyboardState.NUMBERS), KeyboardAction.KeyPress("5")),
            surface.actions
        )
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
        surface.touch.onMove(1, center + Offset(-DRAG_START, 0f))
        surface.touch.onMove(1, center + Offset(-DRAG_START - 3 * STEP, 0f))
        surface.touch.onUp(1, center + Offset(-DRAG_START - 3 * STEP, 0f), surface.time)
        assertEquals(
            listOf(KeyboardAction.MoveCursorTo(9), KeyboardAction.MoveCursorTo(6), KeyboardAction.FinishCursorMove),
            surface.actions
        )
        assertEquals(listOf(FeedbackKind.SPACE, FeedbackKind.STEP, FeedbackKind.STEP), surface.feedback)
    }

    @Test
    fun aSloppyTapOnSpace_typesASpace() {
        val surface = Surface(cursor = 10)
        val center = surface.center(" ")
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center + Offset(DRAG_START - 1f, 0f))
        surface.touch.onUp(1, center + Offset(DRAG_START - 1f, 0f), surface.time)
        assertEquals(" ", surface.typed())
    }

    @Test
    fun draggingPastTheEndOfTheText_turnsAroundAtOnceAndTicksNoMore() {
        val surface = Surface(cursor = 1)
        val center = surface.center(" ")
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center + Offset(-DRAG_START, 0f))
        surface.touch.onMove(1, center + Offset(-DRAG_START - 6 * STEP, 0f))
        assertEquals(listOf<KeyboardAction>(KeyboardAction.MoveCursorTo(0)), surface.actions)
        assertEquals(1, surface.feedback.count { it == FeedbackKind.STEP })
        surface.touch.onMove(1, center + Offset(-DRAG_START - 5 * STEP, 0f))
        assertEquals(KeyboardAction.MoveCursorTo(1), surface.actions.last())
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
        assertEquals(listOf(FeedbackKind.SPACE, FeedbackKind.HOLD), surface.feedback)
    }

    @Test
    fun aSlowSpace_isStillASpaceWhereThereIsOneLanguage() {
        val surface = Surface()
        surface.offersLanguageSwitch = false
        surface.down(1, " ")
        surface.elapse(600)
        surface.up(1, " ")
        assertEquals(" ", surface.typed())
        assertEquals(listOf(FeedbackKind.SPACE), surface.feedback)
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
        // Every deletion can be felt.
        assertEquals(surface.actions.size, surface.feedback.count { it == FeedbackKind.REPEATED_DELETE })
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
        assertTrue(surface.touch.touchedKeys.isEmpty())
    }

    @Test
    fun swipingLeftOnDelete_selectsWordsThenDeletesOnReleaseOrRestoresWhenTakenBack() {
        val surface = Surface()
        surface.wordStops = listOf(0, 3, 7)
        val center = surface.center("delete")
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center - Offset(DELETE_STEP, 0f))
        assertEquals(KeyboardAction.PreviewDelete(3, 7), surface.actions.last())
        surface.touch.onMove(1, center - Offset(5 * DELETE_STEP, 0f))
        assertEquals(KeyboardAction.PreviewDelete(0, 7), surface.actions.last())
        surface.touch.onUp(1, center - Offset(5 * DELETE_STEP, 0f), surface.time)
        assertEquals(KeyboardAction.Delete, surface.actions.last())

        surface.actions.clear()
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center - Offset(DELETE_STEP, 0f))
        surface.touch.onMove(1, center)
        surface.touch.onUp(1, center, surface.time)
        assertEquals(KeyboardAction.RestoreCursor(7), surface.actions.last())
    }

    @Test
    fun aSloppyTapOnDelete_deletesOneLetter() {
        val surface = Surface()
        surface.wordStops = listOf(0, 3, 7)
        val center = surface.center("delete")
        surface.touch.onDown(1, center, surface.time)
        surface.touch.onMove(1, center - Offset(DELETE_STEP - 1f, 0f))
        surface.touch.onUp(1, center - Offset(DELETE_STEP - 1f, 0f), surface.time)
        assertEquals(listOf<KeyboardAction>(KeyboardAction.Delete), surface.actions)
    }

    @Test
    fun swipingOnDeleteWithoutWords_isAPlainPress() {
        val surface = Surface()
        surface.wordStops = null
        val center = surface.center("delete")
        surface.touch.onDown(1, center, surface.time)
        repeat(3) { surface.touch.onMove(1, center - Offset(DELETE_STEP * (it + 1), 0f)) }
        surface.touch.onUp(1, center - Offset(3 * DELETE_STEP, 0f), surface.time)
        assertEquals(listOf<KeyboardAction>(KeyboardAction.Delete), surface.actions)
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
        assertEquals(emptyList<String>(), surface.highlighted())
    }

    @Test
    fun popup_followsThePressAndDisappearsShortlyAfterRelease() {
        val surface = Surface()
        surface.down(1, "a")
        assertEquals(listOf("a"), surface.popups())
        assertEquals(listOf("a"), surface.highlighted())
        surface.up(1, "a")
        assertEquals(emptyList<String>(), surface.highlighted())
        assertEquals(listOf("a"), surface.popups())
        surface.elapse(200)
        assertTrue(surface.touch.touchedKeys.isEmpty())
    }

    @Test
    fun twoQuickLetters_eachShowTheirPopup() {
        val surface = Surface()
        surface.down(1, "a")
        surface.down(2, "b")
        assertEquals(listOf("a", "b"), surface.popups())
        assertEquals(listOf("b"), surface.highlighted())
        surface.up(1, "a")
        surface.up(2, "b")
        surface.elapse(200)
        assertTrue(surface.touch.touchedKeys.isEmpty())
    }

    @Test
    fun theSameLetterTwice_isShownOnce() {
        val surface = Surface()
        surface.tap(1, "l")
        surface.down(1, "l")
        assertEquals(listOf("l"), surface.popups())
        // The first press fades out without taking the second one along.
        surface.elapse(1_000)
        assertEquals(listOf("l"), surface.popups())
    }

    @Test
    fun alternatives_tickWhenTheyOpenAndWhenTheSelectionMoves_andCanBeLeft() {
        val surface = Surface()
        surface.alternatives = mapOf("a" to listOf("@", "á"))
        surface.down(1, "a")
        surface.elapse(300)
        surface.touch.onMove(1, surface.center("a") + Offset(surface.touch.panel!!.cellWidth, 0f))
        assertEquals(listOf(FeedbackKind.KEY, FeedbackKind.HOLD, FeedbackKind.STEP), surface.feedback)

        val farBelow = surface.center("a") + Offset(0f, 400f)
        surface.touch.onMove(1, farBelow)
        surface.touch.onUp(1, farBelow, surface.time)
        assertTrue(surface.actions.isEmpty())
        assertNull(surface.touch.panel)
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
                KeyboardDimensions.even(
                    width = WIDTH,
                    rowPitch = 160f,
                    horizontalGap = 15f,
                    verticalGap = 24f,
                    numberRowPitch = 140f
                )
            )

        val touch = KeyTouchController(
            scope = scope,
            config = KeyTouchConfig(
                cursorDragStart = DRAG_START,
                deleteDragStart = DELETE_STEP,
                cursorStep = STEP,
                deleteStep = DELETE_STEP,
                panelCellWidth = 120f,
                panelCellHeight = 140f,
                panelGap = 18f,
                headroom = 144f,
                spaceHoldMillis = 500,
                alternativesHoldMillis = 280
            ),
            target = this,
            fadeOut = { millis, onChange ->
                onChange(0.5f)
                delay(millis.toLong())
                onChange(0f)
            }
        )

        override fun alternatives(key: KeyboardKeyDefinition) = alternatives[key.label].orEmpty()
        val feedback = mutableListOf<FeedbackKind>()
        var wordStops: List<Int>? = listOf(0)
        override fun beginCursorDrag() = CursorTrack((0..20).toList(), origin = cursor)
        override fun beginDeleteDrag() = wordStops?.let { CursorTrack(it, origin = it.lastIndex) }
        override fun onFeedback(kind: FeedbackKind) {
            feedback += kind
        }
        override fun onAction(action: KeyboardAction) {
            actions += action
        }
        override var offersLanguageSwitch = true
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

        fun tap(finger: Long, name: String, state: KeyboardState = this.state) {
            down(finger, name, state)
            up(finger, name, state)
        }

        fun highlighted() = touch.touchedKeys.filter { it.isPressed }.map { it.bounds.key.label }

        fun popups() = touch.touchedKeys.filter { it.popup > 0f }.map { it.bounds.key.label }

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
        const val DRAG_START = 54f
        const val STEP = 33f
        const val DELETE_STEP = 72f
    }
}
