package com.terasumi.sellerkeyboard.service

import android.content.Context
import android.graphics.Bitmap
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import com.terasumi.sellerkeyboard.database.SellerReplyTemplateDao
import com.terasumi.sellerkeyboard.database.SnippetImageStore
import com.terasumi.sellerkeyboard.database.database
import com.terasumi.sellerkeyboard.ime.ActiveImeSurface
import com.terasumi.sellerkeyboard.ime.AndroidImeConnection
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** What an app may expect of any keyboard, beyond plain typing. */
@RunWith(RobolectricTestRunner::class)
class EditorContractTest {
    @get:Rule
    val rule = imeComposeRule()

    @Test
    fun aPictureThatArrivesLate_staysOutOfTheNextField() {
        val ime = ImeHarness(rule, takesPictures = true)
        insertBrokenPicture(ime)
        rule.runOnUiThread { ime.startInput(restarting = false) }
        waitForGlide()
        assertEquals("", ime.text)
    }

    @Test
    fun aPictureThatArrivesLate_stillReachesAFieldThatOnlyRestarted() {
        val ime = ImeHarness(rule, takesPictures = true)
        insertBrokenPicture(ime)
        rule.runOnUiThread { ime.startInput(restarting = true) }
        waitForGlide()
        assertEquals("caption", ime.text)
    }

    @Test
    fun picturesOfAReply_areInsertedOneByOne() {
        val ime = ImeHarness(rule, takesPictures = true, prepare = ::addReplyWithPicture)
        openReply(ime)
        ime.tap(hasText("Insert reviewed reply"))
        assertEquals("Size áo đây ạ", ime.text)
        assertTrue(ime.pictures.isEmpty())
        ime.tap(hasContentDescription("Insert picture 1"))
        assertEquals("com.terasumi.sellerkeyboard.fileprovider", ime.pictures.single().authority)
    }

    @Test
    fun picturesOfAReply_areExplainedWhereTheAppTakesNone() {
        val ime = ImeHarness(rule, prepare = ::addReplyWithPicture)
        openReply(ime)
        ime.node(hasText("takes none from a keyboard", substring = true)).assertExists()
        ime.node(hasContentDescription("Insert picture 1")).assertDoesNotExist()
    }

    @Test
    fun aConnectedKeyboard_typesTelexAndKeepsItsShortcuts() {
        val ime = ImeHarness(rule)
        ime.pressPhysicalKey(KeyEvent.KEYCODE_V, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON)
        listOf(KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_J)
            .forEach { assertFalse(ime.pressPhysicalKey(it)) }
        assertEquals("Việt", ime.text)
        assertFalse(ime.pressPhysicalKey(KeyEvent.KEYCODE_DEL))
        assertEquals("Việ", ime.text)

        val composed = ime.text
        assertTrue(ime.pressPhysicalKey(KeyEvent.KEYCODE_C, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON))
        assertTrue(ime.pressPhysicalKey(KeyEvent.KEYCODE_ENTER))
        assertTrue(ime.pressPhysicalKey(KeyEvent.KEYCODE_DEL))
        assertEquals(composed, ime.text)
        assertEquals(-1, BaseInputConnection.getComposingSpanStart(ime.editor.text))

        // The end of a word gives a loanword its own spelling back, whichever key ends it.
        listOf(KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_A)
            .forEach { ime.pressPhysicalKey(it) }
        assertTrue(ime.pressPhysicalKey(KeyEvent.KEYCODE_SPACE))
        assertTrue(ime.text, ime.text.endsWith("data"))
    }

    @Test
    fun aConnectedKeyboard_isLeftAloneWhereTelexIsOff() {
        val ime = ImeHarness(rule, inputType = InputType.TYPE_CLASS_NUMBER)
        assertTrue(ime.pressPhysicalKey(KeyEvent.KEYCODE_A))
        assertEquals("", ime.text)
    }

    @Test
    fun asciiField_getsTheLettersThatWereTyped() {
        val ime = ImeHarness(rule, InputType.TYPE_CLASS_TEXT, action = EditorInfo.IME_FLAG_FORCE_ASCII)
        ime.type("ddoo")
        assertEquals("ddoo", ime.text)
    }

    @Test
    fun incognitoField_doesNotRecordTheClipboard() {
        val normal = ImeHarness(rule)
        assertTrue(normal.service.fieldScopedStateSnapshot().clipboardReaderStarted)
        val incognito = ImeHarness(rule, action = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        assertFalse(incognito.service.fieldScopedStateSnapshot().clipboardReaderStarted)
    }

    @Test
    fun keyEvents_lookLikeTheyComeFromAKeyboardOnTheScreen() {
        val events = mutableListOf<KeyEvent>()
        val connection = AndroidImeConnection(
            object : BaseInputConnection(rule.activity.window.decorView, false) {
                override fun sendKeyEvent(event: KeyEvent): Boolean = events.add(event)
            }
        )
        connection.sendKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)
        connection.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL)
        val expected = KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
        assertTrue(events.all { it.flags and expected == expected && it.eventTime > 0 })
        assertEquals(events[0].downTime, events[1].downTime)
    }

    private fun insertBrokenPicture(ime: ImeHarness) {
        val broken = File(ime.service.cacheDir, "broken.jpg").apply { writeText("no picture") }
        rule.runOnUiThread { ime.service.doCommitTestContent("file://${broken.toURI().path}", "caption") }
    }

    /** Glide decodes on its own threads and answers on the main one. */
    private fun waitForGlide() = repeat(20) {
        Thread.sleep(25)
        rule.runOnUiThread { ShadowLooper.idleMainLooper() }
    }

    private fun addReplyWithPicture(context: Context) {
        val picture = SnippetImageStore(context).save(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
        SellerReplyTemplateDao(context.database).upsert(
            SellerReplyTemplate(id = "size", title = "Bảng size", body = "Size áo đây ạ", mediaUrls = listOf(picture))
        )
    }

    private fun openReply(ime: ImeHarness) {
        rule.runOnUiThread { ime.service.updateActiveSurface(ActiveImeSurface.REPLIES) }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Bảng size")).fetchSemanticsNodes().isNotEmpty() }
        ime.tap(hasText("Bảng size"))
    }
}
