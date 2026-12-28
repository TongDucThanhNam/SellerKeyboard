package com.terasumi.sellerkeyboard.service

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.ime.ActiveImeSurface
import com.terasumi.sellerkeyboard.profile.KeyboardProfile
import com.terasumi.sellerkeyboard.profile.SharedPreferencesAppProfileStore
import com.terasumi.sellerkeyboard.service.ImeHarness.Companion.hasDescriptionPrefix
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
    val rule = createAndroidComposeRule<ComponentActivity>()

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
    fun panels_typeIntoTheirOwnFieldNotIntoTheApp() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_TEXT)
        rule.runOnUiThread { ime.service.updateActiveSurface(ActiveImeSurface.REPLIES) }
        rule.waitForIdle()
        ime.tap("Search seller replies and commands")
        ime.type("giar")
        rule.onAllNodes(hasText("giả")).assertCountEquals(1)
        assertEquals("", ime.text)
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
}
