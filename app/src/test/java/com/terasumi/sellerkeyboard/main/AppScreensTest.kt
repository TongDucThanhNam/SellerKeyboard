package com.terasumi.sellerkeyboard.main

import SnippetsDao
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextRange
import com.terasumi.sellerkeyboard.MainScreen
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.database.DatabaseHelper
import com.terasumi.sellerkeyboard.database.SellerReplyTemplateDao
import com.terasumi.sellerkeyboard.database.SnippetImageStore
import com.terasumi.sellerkeyboard.database.Snippets
import com.terasumi.sellerkeyboard.profile.SharedPreferencesAppProfileStore
import com.terasumi.sellerkeyboard.seller.SharedPreferencesProductReplyStore
import com.terasumi.sellerkeyboard.settings.KeyboardLanguageMode
import com.terasumi.sellerkeyboard.settings.KeyboardSettingsRepository
import com.terasumi.sellerkeyboard.ui.theme.SellerKeyboardTheme
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class AppScreensTest {
    // Like the main dispatcher of a phone, this one resumes on the main thread after work elsewhere.
    @OptIn(ExperimentalTestApi::class)
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())
    private val context get() = rule.activity

    @Test
    fun home_leadsToEveryScreenAndBack() {
        open()
        listOf(
            R.string.tool_settings to R.string.settings_typing,
            R.string.products to R.string.product_empty_title,
            R.string.templates_title to R.string.template_empty_title,
            R.string.profiles_title to R.string.profile_empty_title,
            R.string.pack_title to R.string.pack_export
        ).forEach { (link, content) ->
            tap(link)
            waitFor(string(content))
            rule.onNodeWithContentDescription(string(R.string.back)).performClick()
            waitFor(string(R.string.home_try))
        }
    }

    @Test
    fun settingsRequest_opensTheSettingsOnce() {
        var handled = 0
        rule.setContent {
            SellerKeyboardTheme {
                MainScreen(isSellerKeyboardEnabled = true, opensSettings = handled == 0, onSettingsOpened = { handled++ })
            }
        }
        waitFor(string(R.string.settings_typing))
        assertEquals(1, handled)
        rule.onNodeWithContentDescription(string(R.string.back)).performClick()
        waitFor(string(R.string.home_try))
    }

    @Test
    fun deletedSnippet_comesBackWithUndo() {
        val id = addSnippet("Phí ship")
        open()
        swipeAway("Phí ship")
        rule.onNodeWithText(string(R.string.undo)).performClick()
        waitFor("Phí ship")
        assertEquals(listOf(id), storedSnippets())
    }

    @Test
    fun deletedSnippet_isGoneWhenTheMessageEnds() {
        addSnippet("Phí ship")
        open()
        swipeAway("Phí ship")
        rule.mainClock.advanceTimeBy(5_000)
        rule.waitUntil(5_000) { storedSnippets().isEmpty() }
    }

    @Test
    fun deletedSnippet_isGoneWhenTheScreenIsLeftAtOnce() {
        addSnippet("Phí ship")
        open()
        swipeAway("Phí ship")
        rule.onNodeWithContentDescription(string(R.string.tool_settings)).performClick()
        rule.waitUntil(5_000) { storedSnippets().isEmpty() }
    }

    @Test
    fun editedSnippet_keepsItsPictureFileUntilThePictureIsRemoved() {
        val path = SnippetImageStore(context).save(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
        addSnippet("Bảng size", listOf(path))
        open()

        openEditor("Bảng size")
        waitForImages(1)
        rule.onNodeWithText("Bảng size").performTextInput("Mới ")
        rule.onNodeWithText(string(R.string.save)).performClick()
        waitForHome()
        assertEquals(listOf(path), fetchDataFromSQLite(context).single().imageUrls)

        openEditor(fetchDataFromSQLite(context).single().title)
        waitForImages(1)
        rule.onNodeWithContentDescription(string(R.string.remove_image)).performScrollTo().performClick()
        waitForImages(0)
        rule.onNodeWithText(string(R.string.save)).performClick()
        waitForHome()
        assertEquals(emptyList<String>(), fetchDataFromSQLite(context).single().imageUrls)
    }

    @Test
    fun editedSnippet_keepsWhatWasTypedWhenThePhoneIsTurned() {
        val id = addSnippet("Bảng size")
        val tester = StateRestorationTester(rule)
        tester.setContent { SellerKeyboardTheme { SnippetFormScreen(snippetId = id, onBack = {}) } }
        waitFor("Bảng size")
        rule.onNodeWithText("Bảng size").performTextInput("Mới ")
        tester.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.onNodeWithText("Mới Bảng size").assertIsDisplayed()
    }

    @Test
    fun snippetWithTheSamePictureTwice_opens() {
        val path = SnippetImageStore(context).save(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
        addSnippet("Bảng size", listOf(path, path))
        open()
        openEditor("Bảng size")
        waitForImages(1)
    }

    @Test
    fun settings_areSavedAtOnce() {
        rule.setContent { KeyboardSettingsScreen(onBack = {}) }
        val settings = KeyboardSettingsRepository(context)
        assertFalse(settings.modernTonePlacement)

        tap(R.string.settings_modern_tone)
        tap(R.string.language_vietnamese)
        tap(R.string.settings_double_space)
        rule.onNodeWithContentDescription(string(R.string.settings_hold))
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(412f) }
        rule.waitForIdle()
        tap(R.string.settings_symbol_hints)
        tap(R.string.settings_clipboard_history)

        assertEquals(410, settings.holdMillis)
        assertTrue(settings.modernTonePlacement)
        assertEquals(KeyboardLanguageMode.VIETNAMESE, settings.languageMode)
        assertFalse(settings.doubleSpacePeriod)
        assertTrue(settings.symbolHints)
        assertFalse(settings.clipboardHistoryEnabled)

        tap(R.string.settings_reset)
        rule.onNodeWithText(string(R.string.settings_reset_confirm)).performClick()
        rule.waitForIdle()
        assertFalse(settings.modernTonePlacement)
        assertTrue(settings.clipboardHistoryEnabled)
    }

    @Test
    fun sourcesOfTheEnglishWords_canBeReadInTheApp() {
        rule.setContent { KeyboardSettingsScreen(onBack = {}) }
        tap(R.string.settings_word_source)
        val notice = hasText("Kevin Atkinson", substring = true) and hasText("Google Books", substring = true)
        rule.waitUntil(5_000) { rule.onAllNodes(notice).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(string(R.string.close)).performClick()
        rule.onNode(notice).assertDoesNotExist()
    }

    @Test
    fun privacyPolicy_opensFromTheSettings() {
        val opened = mutableListOf<String>()
        val browser = object : UriHandler {
            override fun openUri(uri: String) { opened += uri }
        }
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides browser) { KeyboardSettingsScreen(onBack = {}) }
        }
        tap(R.string.settings_privacy_policy)
        assertEquals(listOf(PRIVACY_POLICY_URL), opened)
    }

    @Test
    fun toolbar_toolsAreMovedAndHidden() {
        rule.setContent { KeyboardSettingsScreen(onBack = {}) }
        val products = string(R.string.products)
        val moveUp = string(R.string.settings_move_up, products)
        scrollTo(hasContentDescription(moveUp))
        rule.onNodeWithContentDescription(moveUp).performClick()
        assertEquals(listOf("products", "replies"), KeyboardSettingsRepository(context).toolbarOrder.take(2))
        rule.onNodeWithContentDescription(products).performClick()
        val order = KeyboardSettingsRepository(context).toolbarOrder
        assertFalse("products" in order)
        assertTrue("settings" in order)
    }

    @Test
    fun product_isSavedWithThePriceAsWritten() {
        rule.setContent { ProductsScreen(onBack = {}) }
        rule.onNodeWithText(string(R.string.product_add)).performClick()
        rule.onNodeWithText(string(R.string.product_name)).performTextInput("Áo thun")
        rule.onNodeWithText(string(R.string.product_price)).performTextInput("350.00")
        rule.onNodeWithText(string(R.string.product_price_error)).assertIsDisplayed()
        rule.onNodeWithText(string(R.string.save)).assertIsNotEnabled()
        rule.onNodeWithText(string(R.string.product_price)).performTextInput("0")
        save()

        waitFor("350.000₫")
        val product = SharedPreferencesProductReplyStore(context).list().single()
        assertEquals("Áo thun", product.name)
        assertEquals(350_000.toBigDecimal(), product.price)
    }

    @Test
    fun appProfile_isAddedForAKnownAppAndRemoved() {
        rule.setContent { AppProfilesScreen(onBack = {}) }
        rule.onNodeWithText(string(R.string.profile_add)).performClick()
        rule.onNodeWithText("Zalo").performClick()
        tap(R.string.profile_private)
        save()

        waitFor(string(R.string.profile_add))
        val store = SharedPreferencesAppProfileStore(context)
        assertEquals("com.zing.zalo", store.bindings().single().packageName)
        assertTrue(store.profiles().single().isPrivate)

        rule.onNodeWithContentDescription(string(R.string.delete_named, "Zalo")).performClick()
        rule.onNodeWithText(string(R.string.delete)).performClick()
        waitFor(string(R.string.profile_empty_title))
        assertTrue(store.bindings().isEmpty())
        assertTrue(store.profiles().isEmpty())
    }

    @Test
    fun reply_isWrittenEditedAndSaved() {
        rule.setContent { ReplyTemplatesScreen(onBack = {}) }
        waitFor(string(R.string.template_empty_title))
        rule.onNodeWithText(string(R.string.template_add)).performClick()
        rule.onNodeWithText(string(R.string.snippet_title)).performTextInput("Báo ship")
        rule.onNodeWithText(string(R.string.snippet_content)).performTextInput("Ship {{phi}} ạ")
        tap(R.string.template_more)
        scrollTo(hasText(string(R.string.template_tags)))
        // The comma and the space after it stay while typing.
        rule.onNodeWithText(string(R.string.template_tags)).performTextInput("ship, ")
        rule.onNodeWithText("ship, ").performTextInput("giao hàng")
        save()

        // The title is in the form as well, so only the list's own heading shows that it was saved.
        waitFor(string(R.string.templates_title))
        rule.onNodeWithText("Báo ship").assertIsDisplayed()
        val saved = SellerReplyTemplateDao(DatabaseHelper(context)).listActive().single()
        assertEquals("Ship {{phi}} ạ", saved.body)
        assertEquals(setOf("ship", "giao hàng"), saved.tags.toSet())
    }

    @Test
    fun blank_isPutWhereTheCursorIs() {
        open()
        rule.onNodeWithText(string(R.string.add_snippet)).performClick()
        rule.onNodeWithText(string(R.string.snippet_title)).performTextInput("Báo giá")
        rule.onNodeWithText(string(R.string.snippet_content)).performTextInput("Dạ  ạ")
        rule.onNodeWithText("Dạ  ạ").performTextInputSelection(TextRange(3))
        rule.onNodeWithText(string(R.string.blank_price)).performClick()
        rule.onNodeWithText("Dạ {{${string(R.string.blank_price)}}} ạ").performTextInput(" nhé")
        save()
        waitForHome()
        assertEquals(
            "Dạ {{${string(R.string.blank_price)}}} nhé ạ",
            fetchDataFromSQLite(context).single().content
        )
    }

    @Test
    fun leavingAForm_asksOnlyWhenSomethingWouldBeLost() {
        rule.setContent { ProductsScreen(onBack = {}) }
        val name = hasText(string(R.string.product_name))
        fun openForm() = rule.onNodeWithText(string(R.string.product_add)).performClick()
        fun goBack() = rule.onNodeWithContentDescription(string(R.string.back)).performClick()

        openForm()
        goBack()
        rule.onNode(name).assertDoesNotExist()

        openForm()
        rule.onNode(name).performTextInput("Áo thun")
        goBack()
        rule.onNodeWithText(string(R.string.cancel)).performClick()
        rule.onNodeWithText("Áo thun").assertIsDisplayed()
        goBack()
        rule.onNodeWithText(string(R.string.form_discard)).performClick()
        rule.onNodeWithText("Áo thun").assertDoesNotExist()
        rule.onNodeWithText(string(R.string.product_empty_title)).assertIsDisplayed()
    }

    @Test
    fun tappingBackTwice_staysInTheApp() {
        open()
        rule.onNodeWithContentDescription(string(R.string.tool_settings)).performClick()
        waitFor(string(R.string.settings_typing))
        rule.mainClock.autoAdvance = false
        val back = rule.onNodeWithContentDescription(string(R.string.back))
        back.performClick()
        rule.mainClock.advanceTimeByFrame()
        back.performClick()
        rule.mainClock.autoAdvance = true
        waitForHome()
        rule.onNodeWithText(string(R.string.add_snippet)).assertIsDisplayed()
    }

    private fun save() = rule.onNodeWithText(string(R.string.save)).assertIsEnabled().performClick()

    private fun open() {
        rule.setContent { SellerKeyboardTheme { MainScreen(isSellerKeyboardEnabled = true) } }
        waitFor(string(R.string.home_try))
    }

    private fun swipeAway(title: String) {
        rule.waitUntil(5_000) {
            runCatching { scrollTo(hasText(title)) }.isSuccess
        }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText(title).performTouchInput { swipeLeft() }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText(string(R.string.snippet_deleted)).assertIsDisplayed()
        rule.onNodeWithText(title).assertDoesNotExist()
        rule.mainClock.autoAdvance = true
    }

    private fun tap(label: Int) {
        scrollTo(hasText(string(label)))
        rule.onNodeWithText(string(label)).performClick()
        rule.waitForIdle()
    }

    private fun scrollTo(matcher: SemanticsMatcher) {
        // A form has a row of blanks that scrolls sideways as well.
        rule.onNode(hasScrollToNodeAction() and keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(matcher)
    }

    private fun waitFor(text: String) = rule.waitUntil(5_000) {
        rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    /** The list may still be scrolled down, so this looks at the top bar. */
    private fun waitForHome() = rule.waitUntil(5_000) {
        rule.onAllNodes(hasContentDescription(string(R.string.tool_settings))).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openEditor(title: String) {
        rule.waitUntil(5_000) { runCatching { scrollTo(hasText(title)) }.isSuccess }
        rule.onNodeWithText(title).performClick()
        waitFor(string(R.string.edit_snippet))
    }

    private fun waitForImages(count: Int) = rule.waitUntil(5_000) {
        rule.onAllNodes(hasContentDescription(string(R.string.remove_image))).fetchSemanticsNodes().size == count
    }

    private fun addSnippet(title: String, images: List<String> = emptyList()): Int = DatabaseHelper(context).use {
        SnippetsDao(it).insertSnippet(Snippets(0, title, "Dạ phí ship 30k ạ", images)).toInt()
    }

    private fun storedSnippets(): List<Int> = fetchDataFromSQLite(context).map { it.id }

    private fun string(id: Int, vararg args: Any): String = context.getString(id, *args)
}
