package com.terasumi.sellerkeyboard.service

import android.content.Context
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.database.DatabaseHelper
import com.terasumi.sellerkeyboard.database.SellerReplyTemplateDao
import com.terasumi.sellerkeyboard.ime.ActiveImeSurface
import com.terasumi.sellerkeyboard.profile.KeyboardProfile
import com.terasumi.sellerkeyboard.profile.SharedPreferencesAppProfileStore
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate
import com.terasumi.sellerkeyboard.service.ImeHarness.Companion.hasDescriptionPrefix
import com.terasumi.sellerkeyboard.suggestion.EnglishDictionary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Types on the real keys of the real service into a real EditText. */
@RunWith(RobolectricTestRunner::class)
class SellerKeyboardServiceTest {
    @get:Rule
    val rule = imeComposeRule()

    @Test
    fun telex_writesVietnameseWithSentenceCase() {
        val ime = ImeHarness(rule)
        ime.tap("X")
        ime.type("in chaof, banj. ")
        ime.tap("S")
        ime.type("hop nghir ddeens thuws hai")
        assertEquals("Xin chào, bạn. Shop nghỉ đến thứ hai", ime.text)
    }

    @Test
    fun privateProfile_typesVietnameseWithoutSuggestions() {
        fun suggestionsFor(isPrivate: Boolean): Int {
            val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT, prepare = { service ->
                SharedPreferencesAppProfileStore(service).run {
                    saveProfile(KeyboardProfile.Global.copy(id = "chat", name = "Chat", isPrivate = isPrivate))
                    bind("com.example.chat", "chat")
                }
            })
            ime.type("tieengs vieetj khoong")
            assertEquals("tiếng việt không", ime.text)
            runCatching {
                rule.waitUntil(2_000) { rule.onAllNodes(hasText("không")).fetchSemanticsNodes().isNotEmpty() }
            }
            return rule.onAllNodes(hasText("không")).fetchSemanticsNodes().size
        }
        assertEquals(1, suggestionsFor(isPrivate = false))
        assertEquals(0, suggestionsFor(isPrivate = true))
    }

    @Test
    fun editorThatReportsItsSelectionLate_getsTheSameText() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        "dduowngf ".forEach { key ->
            val matcher = if (key == ' ') hasDescriptionPrefix("Space") else hasContentDescription("$key")
            ime.touch(matcher) { down(center); up() }
        }
        ime.deliverSelection()
        ime.type("phoos")
        assertEquals("đường phố", ime.text)
    }

    @Test
    fun overlappingFingers_keepTheirOrder() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        val toA = ime.centerOf("a") - ime.centerOf("c")
        ime.touch(hasContentDescription("c")) {
            down(1, center)
            down(2, center + toA)
            up(2)
            up(1)
        }
        ime.deliverSelection()
        assertEquals("ca", ime.text)
    }

    @Test
    fun aWordCanBeFinishedAfterMovingTheCursorBackToIt() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.type("viet nam")
        ime.moveCursor(4)
        ime.type("ej")
        assertEquals("việt nam", ime.text)
    }

    @Test
    fun textChangedByTheApp_isNotOverwritten() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.type("xin")
        // A chat app clears its box after sending and restarts the input.
        rule.runOnUiThread {
            ime.editor.setText("")
            ime.startInput(restarting = true)
        }
        ime.type("chaof")
        assertEquals("chào", ime.text)
    }

    @Test
    fun enter_breaksTheLineInAMultiLineChatBox() {
        val chat = ImeHarness(rule, action = EditorInfo.IME_ACTION_SEND)
        chat.tap("A")
        chat.tap("Enter")
        chat.tap("B")
        assertEquals("A\nB", chat.text)
        assertEquals(emptyList<Int>(), chat.performedActions)
    }

    @Test
    fun enter_performsTheActionOfASingleLineField() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT, action = EditorInfo.IME_ACTION_SEND)
        ime.type("ok")
        ime.tap("Send")
        assertEquals("ok", ime.text)
        assertEquals(listOf(EditorInfo.IME_ACTION_SEND), ime.performedActions)
    }

    @Test
    fun draggingTheSpaceBar_movesTheCursorWithoutTyping() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.type("abcdef")
        ime.touch(hasDescriptionPrefix("Space")) {
            down(center)
            repeat(4) { moveBy(Offset(-10.dp.toPx(), 0f)) }
            up()
        }
        ime.deliverSelection()
        assertEquals("abcdef", ime.text)
        assertTrue("Cursor at ${ime.editor.selectionStart}", ime.editor.selectionStart in 2..5)
    }

    @Test
    fun swipingLeftOnDelete_takesWholeWords() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.type("shop con size")
        ime.touch(hasContentDescription("Delete")) {
            down(center)
            repeat(5) { moveBy(Offset(-10.dp.toPx(), 0f)) }
        }
        ime.deliverSelection()
        assertEquals(5 to 13, ime.editor.selectionStart to ime.editor.selectionEnd)
        ime.touch(hasContentDescription("Delete")) { up() }
        ime.deliverSelection()
        assertEquals("shop ", ime.text)
    }

    @Test
    fun holdingShift_writesCapitals_alsoWhereTheyAreOnAlready() {
        val ime = ImeHarness(
            rule,
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        )
        val shift = ime.centerOf("Shift on")
        val toB = ime.centerOf("B") - shift
        val toH = ime.centerOf("H") - shift
        ime.touch(hasContentDescription("Shift on")) {
            down(1, center)
            listOf(toB, toH).forEach { key ->
                down(2, center + key)
                up(2)
            }
            up(1)
        }
        ime.deliverSelection()
        assertEquals("BH", ime.text)
        ime.type("b")
        assertEquals("BHb", ime.text)
    }

    @Test
    fun aTouchJustBelowTheSpaceBar_isASpace() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.type("a")
        ime.touch(hasDescriptionPrefix("Space")) {
            down(Offset(centerX, height - 1f))
            up()
        }
        ime.deliverSelection()
        assertEquals("a ", ime.text)
    }

    @Test
    fun panels_typeIntoTheirOwnFieldNotIntoTheApp() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.open(ActiveImeSurface.REPLIES)
        ime.tap("Search seller replies and commands")
        ime.type("giar")
        rule.onAllNodes(hasText("giả")).assertCountEquals(1)
        assertEquals("", ime.text)
    }

    @Test
    fun calculator_insertsItsResultIntoTheApp() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.open(ActiveImeSurface.CALCULATOR)
        ime.tapAll("3", "5", "0", "000", "×", "2", "−", "1", "0", "%", "Insert result")
        assertEquals("630.000", ime.text)
    }

    @Test
    fun calculator_writesPlainDigitsIntoANumberField() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_NUMBER)
        ime.open(ActiveImeSurface.CALCULATOR)
        ime.tapAll("5", "000", "×", "3", "Insert result")
        assertEquals("15000", ime.text)
    }

    @Test
    @Config(qualifiers = "land")
    fun sellerCalculator_insertsAPriceAndIsReadyForTheNext() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.open(ActiveImeSurface.CALCULATOR)
        ime.tap(hasText("Seller"))
        ime.tapAll("3", "5", "0", "000", "Next", "1", "0", "Insert result")
        assertEquals("315.000₫", ime.text)
        ime.tapAll("9", "0", "000")
        rule.onAllNodes(hasText("81.000₫")).assertCountEquals(1)
    }

    @Test
    fun calculators_keepDigitsThatArriveTogether() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.open(ActiveImeSurface.CALCULATOR)
        ime.tapTogether("4", "5", "6")
        ime.tap("Insert result")
        assertEquals("456", ime.text)

        ime.tap(hasText("Seller"))
        ime.tapTogether("9", "0", "00", "000")
        ime.tapTogether("Next", "5")
        ime.tapTogether("0", "Insert result")
        // Half of 9.000.000, right after the 456.
        assertEquals("4564.500.000₫", ime.text)
    }

    @Test
    fun replyWithOwnBlanks_isFilledAndInserted() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT, prepare = ::addPriceReply)
        ime.open(ActiveImeSurface.REPLIES)
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Báo giá")).fetchSemanticsNodes().isNotEmpty() }
        ime.tap(hasText("Báo giá"))
        ime.tap(hasText("Fill in: ten"))
        ime.type("aso thun")
        ime.tap("Done")
        ime.type("90k")
        ime.tap("Done")
        assertEquals("", ime.text)
        ime.tap(hasText("Insert reviewed reply"))
        assertEquals("Dạ áo thun giá 90k ạ", ime.text)
    }

    @Test
    fun anEnglishWordInABlank_isCompleteWhenTheBlankIsDone() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT, prepare = ::addPriceReply)
        ime.open(ActiveImeSurface.REPLIES)
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Báo giá")).fetchSemanticsNodes().isNotEmpty() }
        ime.tap(hasText("Báo giá"))
        ime.tap(hasText("Fill in: ten"))
        ime.type("coffee box")
        ime.tap("Done")
        ime.type("90k")
        ime.tap("Done")
        ime.tap(hasText("Insert reviewed reply"))
        assertEquals("Dạ coffee box giá 90k ạ", ime.text)
    }

    @Test
    fun typedShortcut_isReplacedByItsFilledReply() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT, prepare = ::addPriceReply)
        rule.runOnUiThread { ime.editor.setText("Chào bạn /") }
        ime.moveCursor("Chào bạn /".length)
        ime.type("gia")
        val shortcut = hasText("Báo giá", substring = true)
        rule.waitUntil(5_000) { rule.onAllNodes(shortcut).fetchSemanticsNodes().isNotEmpty() }
        ime.tap(shortcut)
        ime.tap(hasText("Fill in: ten"))
        ime.type("vays")
        ime.tap("Done")
        ime.type("200k")
        ime.tap("Done")
        ime.tap(hasText("Insert reviewed reply"))
        assertEquals("Chào bạn Dạ váy giá 200k ạ", ime.text)
    }

    @Test
    fun tools_keepTheirPlacesBehindTheSuggestionsAndOnAPanel() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        fun left(description: String) =
            ime.node(hasContentDescription(description)).fetchSemanticsNode().boundsInRoot.left
        val expected = left("Calculator")
        ime.type("shop ")
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasContentDescription("Show tools")).fetchSemanticsNodes().isNotEmpty()
        }
        val toggle = left("Show tools")
        ime.tap(hasContentDescription("Show tools"))
        assertEquals(expected, left("Calculator"), 1f)
        assertEquals(toggle, left("Show suggestions"), 9f)
        ime.tap(hasContentDescription("Calculator"))
        assertEquals(expected, left("Calculator"), 1f)
    }

    @Test
    fun tools_stayOpenWhenLateSuggestionsArrive_andCloseWithTheNextLetter() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.type("sho")
        val toggle = hasContentDescription("Show tools")
        rule.waitUntil(5_000) { rule.onAllNodes(toggle).fetchSemanticsNodes().isNotEmpty() }
        // The suggestions for "p" are still being looked up when the tools open.
        ime.clickInOneFrame(hasContentDescription("p"), toggle)
        Thread.sleep(300)
        rule.waitForIdle()
        ime.node(hasContentDescription("Calculator")).assertExists()

        ime.type("s")
        rule.waitUntil(5_000) { rule.onAllNodes(toggle).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Suggestions come from another thread, so a quick tap can hit those for the letter before. */
    @Test
    fun aSuggestionThatIsBehind_stillReplacesTheWholeWord() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.type("shop kho")
        val word = hasText("không")
        rule.waitUntil(5_000) { rule.onAllNodes(word).fetchSemanticsNodes().isNotEmpty() }
        ime.clickInOneFrame(hasContentDescription("n"), hasContentDescription("g"), word)
        assertEquals("shop không ", ime.text)
    }

    @Test
    fun aMisspeltEnglishWord_isReplacedByTheSuggestionOnlyWhenItIsTapped() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        rule.waitUntil(10_000) { EnglishDictionary.words != null }
        ime.type("shop reccommend ")
        assertEquals("shop reccommend ", ime.text)

        ime.type("reccommend")
        val word = hasText("recommend")
        rule.waitUntil(5_000) { rule.onAllNodes(word).fetchSemanticsNodes().isNotEmpty() }
        ime.tap(word)
        assertEquals("shop reccommend recommend ", ime.text)
    }

    @Test
    fun anEnglishWordTelexHasChanged_isOfferedAsItWasTyped() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        rule.waitUntil(10_000) { EnglishDictionary.words != null }
        ime.type("list")
        assertEquals("lít", ime.text)
        val word = hasText("list")
        rule.waitUntil(5_000) { rule.onAllNodes(word).fetchSemanticsNodes().isNotEmpty() }
        ime.tap(word)
        assertEquals("list ", ime.text)
    }

    @Test
    fun aShortcutThatIsBehind_isStillReplacedCompletely() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT, prepare = { context ->
            DatabaseHelper(context).use {
                SellerReplyTemplateDao(it).upsert(
                    SellerReplyTemplate(id = "ship", title = "Phí ship", body = "Ship 20k ạ", shortcut = "/ship")
                )
            }
        })
        rule.runOnUiThread { ime.editor.setText("Dạ /") }
        ime.moveCursor("Dạ /".length)
        ime.type("sh")
        val shortcut = hasText("Phí ship", substring = true)
        rule.waitUntil(5_000) { rule.onAllNodes(shortcut).fetchSemanticsNodes().isNotEmpty() }
        ime.clickInOneFrame(hasContentDescription("i"), hasContentDescription("p"), shortcut)
        assertEquals("Dạ Ship 20k ạ", ime.text)
    }

    @Test
    fun pinField_offersNoTools() {
        val ime = ImeHarness(
            rule,
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        )
        ime.type("1234")
        assertEquals("1234", ime.text)
        rule.onAllNodes(hasContentDescription("Clipboard")).assertCountEquals(0)
        rule.onAllNodes(hasContentDescription("Snippet List")).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "land")
    fun landscape_typesTheSame() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        rule.onAllNodes(hasContentDescription("1")).assertCountEquals(0)
        ime.type("tooi")
        assertEquals("tôi", ime.text)
    }

    @Test
    fun everyPanel_isAsTallAsTheLetters() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        val roomForTheApp = ime.editor.height
        ActiveImeSurface.entries.forEach { surface ->
            ime.open(surface)
            assertEquals("$surface", roomForTheApp, ime.editor.height)
        }
        ime.open(ActiveImeSurface.CALCULATOR)
        rule.onNode(hasText("Seller")).performClick()
        rule.onNode(hasText("Seller")).assertDoesNotExist()
        assertEquals("Seller formulas", roomForTheApp, ime.editor.height)
    }

    @Test
    fun theFirstKeyAfterAPanel_isTypedWhileTheLettersStillAppear() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.open(ActiveImeSurface.CALCULATOR)
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { ime.service.updateActiveSurface(ActiveImeSurface.KEYBOARD) }
        advanceFrames()
        // The panel is still there, so the letters have only begun to appear.
        rule.onAllNodes(hasContentDescription("Insert result")).assertCountEquals(1)
        ime.tap("a")
        rule.mainClock.autoAdvance = true
        assertEquals("a", ime.text)
    }

    @Test
    fun theFirstKeyOnAPanel_doesNotReachTheLettersBelow() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { ime.service.updateActiveSurface(ActiveImeSurface.CALCULATOR) }
        advanceFrames()
        ime.tap("7")
        advanceFrames()
        ime.tap("Insert result")
        rule.mainClock.autoAdvance = true
        assertEquals("7", ime.text)
    }

    @Test
    fun deletingEnds_whenAPanelCoversTheKeyUnderTheFinger() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        ime.type("abcdefgh")
        ime.touch(hasContentDescription("Delete")) { down(center) }
        ime.open(ActiveImeSurface.REPLIES)
        rule.mainClock.advanceTimeBy(2_000)
        assertEquals("abcdefgh", ime.text)
    }

    @Test
    fun changingPanels_neverChangesTheHeightOfTheKeyboard() {
        val ime = ImeHarness(rule)
        val height = ime.editor.height
        rule.mainClock.autoAdvance = false
        panels.flatMap { listOf(it, ActiveImeSurface.KEYBOARD) }.forEach { surface ->
            rule.runOnUiThread { ime.service.updateActiveSurface(surface) }
            repeat(16) { frame ->
                rule.mainClock.advanceTimeByFrame()
                rule.runOnUiThread { ime.editor.rootView.run { measureAgain() } }
                assertEquals("$surface, frame $frame", height, ime.editor.height)
            }
        }
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun tools_stayWhereTheyAreWhenAPanelOpens() {
        val ime = ImeHarness(rule)
        val tools = listOf(R.string.snippet_list, R.string.products, R.string.calculator, R.string.emoji)
            .map { ime.service.getString(it) }
        fun places() = tools.map { tool ->
            rule.onAllNodes(hasContentDescription(tool)).fetchSemanticsNodes()
                .minBy { it.boundsInRoot.top }.boundsInRoot.center
        }
        val onLetters = places()
        ime.open(ActiveImeSurface.CALCULATOR)
        assertEquals(onLetters, places())
    }

    /** Enough to compose what has changed, and less than any animation takes. */
    private fun advanceFrames() = repeat(3) {
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
    }

    private val panels = listOf(
        ActiveImeSurface.REPLIES,
        ActiveImeSurface.CALCULATOR,
        ActiveImeSurface.EMOJI,
        ActiveImeSurface.TRANSLATE,
        ActiveImeSurface.PRODUCTS,
        ActiveImeSurface.CLIPBOARD
    )

    /** What the next frame of the window would do. */
    private fun View.measureAgain() {
        measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        layout(left, top, right, bottom)
    }

    private fun ImeHarness.open(surface: ActiveImeSurface) {
        rule.runOnUiThread { service.updateActiveSurface(surface) }
        rule.waitForIdle()
    }

    private fun ImeHarness.tapAll(vararg descriptions: String) = descriptions.forEach { tap(it) }

    /** All in one frame, so that nothing is drawn again in between. */
    private fun ImeHarness.tapTogether(vararg descriptions: String) {
        val first = centerOf(descriptions.first())
        val offsets = descriptions.map { centerOf(it) - first }
        touch(hasContentDescription(descriptions.first())) {
            val start = center
            offsets.forEachIndexed { pointer, offset -> down(pointer, start + offset) }
            offsets.indices.forEach { up(it) }
        }
        deliverSelection()
    }

    private fun addPriceReply(context: Context) = DatabaseHelper(context).use {
        SellerReplyTemplateDao(it).upsert(
            SellerReplyTemplate(id = "price", title = "Báo giá", body = "Dạ {{ten}} giá {{gia}} ạ", shortcut = "/gia")
        )
    }
}
