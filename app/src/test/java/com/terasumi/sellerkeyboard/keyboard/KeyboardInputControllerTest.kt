package com.terasumi.sellerkeyboard.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.ime.EditorSessionRequest
import com.terasumi.sellerkeyboard.ime.EditorSessionResolver
import com.terasumi.sellerkeyboard.ime.EditorTextTracker
import com.terasumi.sellerkeyboard.ime.FakeEditor
import com.terasumi.sellerkeyboard.ime.InputConnectionOps
import com.terasumi.sellerkeyboard.ime.TrackedImeConnection
import com.terasumi.sellerkeyboard.settings.KeyboardLanguageMode
import com.terasumi.sellerkeyboard.suggestion.CandidateQuery
import com.terasumi.sellerkeyboard.vietnamese.TonePlacement
import com.terasumi.sellerkeyboard.suggestion.TestEnglishWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class KeyboardInputControllerTest {
    @Test
    fun typing_composesTelexAndCapitalizesOnlyTheFirstLetter() {
        val field = Field()
        field.start()

        assertEquals(ShiftMode.ONE_SHOT, field.shift)
        field.type("Xin chafo ddawjt hafng")

        assertEquals("Xin chào đặt hàng", field.text)
        assertEquals(ShiftMode.LOWERCASE, field.shift)
    }

    @Test
    fun sentenceEnd_armsShiftAgain() {
        val field = Field()
        field.start()

        field.type("Ok. ")

        assertEquals(ShiftMode.ONE_SHOT, field.shift)
        field.tap(KeyboardAction.Delete)
        assertEquals(ShiftMode.LOWERCASE, field.shift)
    }

    @Test
    fun capsLock_survivesTypingAndSpaces() {
        val field = Field()
        field.start()
        field.tap(KeyboardAction.Shift)
        field.tap(KeyboardAction.Shift)
        field.tap(KeyboardAction.Shift)

        assertEquals(ShiftMode.CAPS_LOCK, field.shift)
        field.type("SALE SOOCS")

        assertEquals("SALE SỐC", field.text)
        assertEquals(ShiftMode.CAPS_LOCK, field.shift)
    }

    @Test
    fun sendButtonInTheApp_doesNotBringTheOldWordBack() {
        val field = Field()
        field.start()
        field.type("Cos ship")

        field.editor.replaceAll("")
        field.deliverReports()
        field.type("a")

        assertEquals("a", field.text)
        assertEquals("a", field.controller.composingText)
    }

    @Test
    fun movingTheCursorAway_leavesTheWordWhereItWas() {
        val field = Field("hello ")
        field.start()
        field.type("vieejt")

        field.editor.moveCursor(0)
        field.deliverReports()
        field.type("x")

        assertEquals("xhello việt", field.text)
    }

    @Test
    fun returningBehindAWord_letsTelexKeysKeepEditingIt() {
        val field = Field("mua viet nam")
        field.start()

        field.editor.moveCursor("mua viet".length)
        field.deliverReports()
        field.type("ej")

        assertEquals("mua việt nam", field.text)
    }

    @Test
    fun cursorInsideAWord_insertsPlainLetters() {
        val field = Field("shoping")
        field.start()

        field.editor.moveCursor("shop".length)
        field.deliverReports()
        field.type("p")

        assertEquals("shopping", field.text)
    }

    @Test
    fun belatedReportsOfFastTyping_neverBreakTheWord() {
        val random = Random(7)
        repeat(300) { round ->
            val field = Field()
            field.start()
            val keys = "Shop owi casi nafy bao nhieeu tieefn vaayj, ship veef quaanj bayr nhes "
            keys.forEach { key ->
                field.typeWithoutReports(key)
                repeat(random.nextInt(3)) { field.deliverOneReport() }
            }
            field.deliverReports()
            assertEquals(
                "round $round",
                "Shop ơi cái này bao nhiêu tiền vậy, ship về quận bảy nhé ",
                field.text
            )
        }
    }

    @Test
    fun typing_rarelyReadsFromTheApp() {
        val field = Field()
        field.start()
        field.type("Xin")
        val readsBefore = field.editor.readCount

        field.type(" chafo shop, cho minhf hoir gias ")

        assertEquals(readsBefore, field.editor.readCount)
    }

    @Test
    fun doubleSpace_endsTheSentenceAndBackspaceTakesItBack() {
        val field = Field()
        field.start()

        field.type("Ok  ")
        assertEquals("Ok. ", field.text)
        assertEquals(ShiftMode.ONE_SHOT, field.shift)

        field.tap(KeyboardAction.Delete)
        assertEquals("Ok  ", field.text)
    }

    @Test
    fun slowSpaces_stayTwoSpaces() {
        val field = Field()
        field.start()
        field.type("Ok ")
        field.now += 2_000
        field.type(" ")

        assertEquals("Ok  ", field.text)
    }

    @Test
    fun acceptedCandidate_bringsASpaceThatMovesBehindPunctuation() {
        val field = Field()
        field.start()
        field.type("cam")

        field.tap(KeyboardAction.AcceptCandidate("cảm", completesWord = true))
        assertEquals("cảm ", field.text)
        field.type(",")
        assertEquals("cảm, ", field.text)

        // The Space that most people press anyway is not added to it.
        field.type(" b")
        assertEquals("cảm, b", field.text)
    }

    @Test
    fun punctuationAfterACandidate_canBeRepeatedAndStartsASentence() {
        val field = Field()
        field.start()
        field.type("cam")
        field.tap(KeyboardAction.AcceptCandidate("cảm", completesWord = true))
        field.type("!!")
        assertEquals("cảm!! ", field.text)
        assertEquals(ShiftMode.ONE_SHOT, field.shift)
    }

    @Test
    fun aSecondSpaceAfterACandidate_endsTheSentence() {
        val field = Field()
        field.start()
        field.type("cam")
        field.tap(KeyboardAction.AcceptCandidate("cảm", completesWord = true))
        field.type(" ")
        assertEquals("cảm ", field.text)
        field.type(" ")
        assertEquals("cảm. ", field.text)
    }

    @Test
    fun aHeldShift_writesCapitalsUntilItIsReleased() {
        val field = Field("ok ")
        field.start()
        field.tap(KeyboardAction.Shift)
        field.tap(KeyboardAction.HoldShift)
        field.type("SOOCS")
        assertEquals("ok SỐC", field.text)
        assertEquals(ShiftMode.HELD, field.shift)
        field.tap(KeyboardAction.ReleaseShift)
        assertEquals(ShiftMode.LOWERCASE, field.shift)
    }

    @Test
    fun aHeldShift_writesCapitalsWhereASentenceBegins() {
        val field = Field("")
        field.start()
        assertEquals(ShiftMode.ONE_SHOT, field.shift)
        field.tap(KeyboardAction.Shift)
        assertEquals(ShiftMode.LOWERCASE, field.shift)
        field.tap(KeyboardAction.HoldShift)
        assertEquals(ShiftMode.HELD, field.shift)
    }

    @Test
    fun aCursorDrag_knowsTheTextOnBothSides() {
        val field = Field("a👍b")
        field.start()
        field.tap(KeyboardAction.MoveCursorTo(3))
        val track = checkNotNull(field.controller.beginCursorDrag())
        assertEquals(listOf(0, 1, 3, 4), track.stops)
        assertEquals(3, track.start)
    }

    @Test
    fun aDeleteDrag_selectsTheWordsThatDeleteThenTakes() {
        val field = Field("áo này còn")
        field.start()
        val track = checkNotNull(field.controller.beginDeleteDrag())
        assertEquals(listOf(0, 3, 7, 10), track.stops)
        field.tap(KeyboardAction.PreviewDelete(3, 10))
        // What is selected is deleted by the key itself.
        assertEquals(null, field.controller.beginDeleteDrag())
        field.tap(KeyboardAction.Delete)
        assertEquals("áo ", field.text)
    }

    @Test
    fun atTheStartOfTheText_thereIsNothingToDelete() {
        val field = Field("a")
        field.start()
        assertEquals(true, field.controller.canDelete)
        field.tap(KeyboardAction.Delete)
        assertEquals("", field.text)
        assertEquals(false, field.controller.canDelete)
    }

    @Test
    fun aCandidateThatIsBehind_replacesTheWordAsItIsNow() {
        val field = Field()
        field.start()
        field.type("shop khon")
        field.tap(KeyboardAction.AcceptCandidate("không", completesWord = true))
        assertEquals("shop không ", field.text)

        // Offered as the next word, before "b" was typed.
        field.type("b")
        field.tap(KeyboardAction.AcceptCandidate("bạn", completesWord = false))
        assertEquals("shop không bạn ", field.text)

        // Its word is finished already.
        field.tap(KeyboardAction.AcceptCandidate("bán", completesWord = true))
        assertEquals("shop không bạn ", field.text)
    }

    @Test
    fun aReplyReplacesTheShortcutAtTheCursor_andNothingElse() {
        val field = Field()
        field.start()
        field.type("ok /ship")
        field.tap(KeyboardAction.InsertTemplate("Ship 20k", replacesShortcut = true))
        assertEquals("ok Ship 20k", field.text)

        // The shortcut is gone; whatever stands there now was not typed for the reply.
        field.type(" a")
        field.tap(KeyboardAction.InsertTemplate("Ship 20k", replacesShortcut = true))
        assertEquals("ok Ship 20k aShip 20k", field.text)
    }

    @Test
    fun acceptedCandidate_followedBySpaceKey_keepsOneSpace() {
        val field = Field()
        field.start()
        field.type("cam")
        field.tap(KeyboardAction.AcceptCandidate("cảm", completesWord = true))
        field.type(" own")

        assertEquals("cảm ơn", field.text)
    }

    @Test
    fun turningVietnameseOff_keepsTheWordAndTypesPlainLetters() {
        val field = Field()
        field.start()
        field.type("casi")

        field.controller.finishComposing()
        field.isVietnameseOn = false
        field.type(" boots")

        assertEquals("cái boots", field.text)
    }

    @Test
    fun enterOnASendField_commitsTheWordThenSends() {
        val field = Field(action = EditorInfo.IME_ACTION_SEND)
        field.start()
        field.type("Vaang")

        field.tap(KeyboardAction.Enter)

        assertEquals("Vâng", field.text)
        assertEquals("", field.editor.composing)
        assertEquals(EditorInfo.IME_ACTION_SEND, field.editor.performedAction)
    }

    @Test
    fun passwordField_isTypedLiterallyWithoutSuggestions() {
        val field = Field(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        field.start()
        field.type("aas")

        assertEquals("aas", field.text)
        assertTrue(field.queries.isEmpty())
    }

    @Test
    fun numberField_opensOnDigits() {
        val field = Field(inputType = InputType.TYPE_CLASS_NUMBER)
        field.start()

        assertEquals(KeyboardSurface.NUMBERS, field.runtime.state.value.surface)
    }

    @Test
    fun symbolThenSpace_returnsToLetters_butANumberDoesNot() {
        val field = Field("a")
        field.start()
        field.tap(KeyboardAction.SwitchState(KeyboardState.NUMBERS))
        field.type("5 ")
        assertEquals(KeyboardSurface.NUMBERS, field.runtime.state.value.surface)

        field.type("! ")
        assertEquals(KeyboardSurface.ALPHABET, field.runtime.state.value.surface)
    }

    @Test
    fun space_neverChangesAWord() {
        val field = Field()
        field.start()
        field.type("Shop shipipng reccommend hnag ")
        assertEquals("Shop shipipng reccommend hnag ", field.text)
    }

    @Test
    fun englishWords_keepTheirDoubleLettersWhileTypingVietnamese() {
        val field = Field()
        field.start()
        field.type("Mình cần coffee different, necessary office tomorrow nhé")
        assertEquals("Mình cần coffee different, necessary office tomorrow nhé", field.text)
    }

    @Test
    fun anEnglishWord_canBeCorrectedInTheMiddleOfTyping() {
        val field = Field()
        field.start()
        field.type("differe")
        assertEquals("differe", field.text)
        repeat(3) { field.tap(KeyboardAction.Delete) }
        assertEquals("diff", field.text)
        field.type("erent ")
        assertEquals("different ", field.text)
    }

    @Test
    fun suggestionQuery_tellsTheKeysOnlyForTheWordTheyMade() {
        val field = Field()
        field.start()
        field.type("Giais")
        assertEquals("Giais", field.queries.last().rawTelexToken)
        assertFalse(field.queries.last().isEnglish)

        field.type(" 2/car")
        assertEquals("2/cả", field.queries.last().currentToken)
        assertNull(field.queries.last().rawTelexToken)

        field.isVietnameseOn = false
        field.type(" men")
        assertTrue(field.queries.last().isEnglish)
    }

    @Test
    fun suggestionQuery_describesTheTextAroundTheCursor() {
        val field = Field()
        field.start()
        field.type("Cảm ow")

        assertEquals("ơ", field.queries.last().currentToken)
        assertEquals("Cảm", field.queries.last().previousToken)
    }

    /** One text field with the whole input path attached, minus the views. */
    private class Field(
        initial: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        action: Int = EditorInfo.IME_ACTION_NONE
    ) : TypingOptions, TypingObserver {
        val editor = FakeEditor(initial)
        val runtime = KeyboardRuntimeCoordinator()
        val queries = mutableListOf<CandidateQuery>()
        var now = 1_000L
        override var isVietnameseOn = true
        override val tonePlacement = TonePlacement.CLASSIC
        override val isDoubleSpacePeriodOn = true

        private val tracker = EditorTextTracker()
        private val connection = TrackedImeConnection(editor, tracker)
        private val session = EditorSessionResolver.resolve(
            EditorSessionRequest(
                id = 1,
                inputType = inputType,
                imeOptions = action,
                initialCapsMode = if (initial.isEmpty()) 1 else 0,
                languageMode = KeyboardLanguageMode.VIETNAMESE_ENGLISH
            )
        )
        val controller = KeyboardInputController(
            inputConnectionOps = InputConnectionOps { connection },
            textTracker = tracker,
            runtime = runtime,
            sessionProvider = { session },
            options = this,
            observer = this,
            englishWords = { TestEnglishWords.words },
            nowMillis = { now }
        )

        val text: String get() = editor.text
        val shift: ShiftMode get() = runtime.state.value.shiftMode

        fun start() {
            tracker.start(editor.selectionStart, editor.selectionEnd)
            controller.startSession(keepSurface = false)
        }

        fun tap(action: KeyboardAction) {
            now += 40
            controller.perform(action)
            deliverReports()
        }

        fun type(keys: String) = keys.forEach { key ->
            typeWithoutReports(key)
            deliverReports()
        }

        fun typeWithoutReports(key: Char) {
            now += 40
            controller.perform(
                if (key == ' ') KeyboardAction.Space else KeyboardAction.KeyPress(key.toString())
            )
        }

        fun deliverReports() {
            while (deliverOneReport()) Unit
        }

        fun deliverOneReport(): Boolean {
            val report = editor.reports.removeFirstOrNull() ?: return false
            controller.onSelectionReported(
                report.oldStart,
                report.oldEnd,
                report.newStart,
                report.newEnd,
                report.hasComposingRegion
            )
            return true
        }

        override fun onTextChanged(session: EditorSession, query: CandidateQuery) {
            queries += query
        }
    }
}
