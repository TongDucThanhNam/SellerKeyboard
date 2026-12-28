package com.terasumi.sellerkeyboard.main

import SnippetsDao
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.terasumi.sellerkeyboard.MainScreen
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.database.DatabaseHelper
import com.terasumi.sellerkeyboard.database.SellerReplyTemplateDao
import com.terasumi.sellerkeyboard.database.Snippets
import com.terasumi.sellerkeyboard.profile.SharedPreferencesAppProfileStore
import com.terasumi.sellerkeyboard.seller.SharedPreferencesProductReplyStore
import com.terasumi.sellerkeyboard.settings.KeyboardLanguageMode
import com.terasumi.sellerkeyboard.settings.KeyboardSettingsRepository
import com.terasumi.sellerkeyboard.ui.theme.SellerKeyboardTheme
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
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()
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
    fun settings_areSavedAtOnce() {
        rule.setContent { KeyboardSettingsScreen(onBack = {}) }
        val settings = KeyboardSettingsRepository(context)
        assertFalse(settings.modernTonePlacement)

        tap(R.string.settings_modern_tone)
        tap(R.string.language_vietnamese)
        tap(R.string.settings_double_space)
        tap(R.string.settings_symbol_hints)
        tap(R.string.settings_clipboard_history)

        assertTrue(settings.modernTonePlacement)
        assertEquals(KeyboardLanguageMode.VIETNAMESE, settings.languageMode)
        assertFalse(settings.doubleSpacePeriod)
        assertFalse(settings.symbolHints)
        assertFalse(settings.clipboardHistoryEnabled)

        tap(R.string.settings_reset)
        rule.onNodeWithText(string(R.string.settings_reset_confirm)).performClick()
        rule.waitForIdle()
        assertFalse(settings.modernTonePlacement)
        assertTrue(settings.clipboardHistoryEnabled)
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
        assertFalse("products" in KeyboardSettingsRepository(context).toolbarOrder)
    }

    @Test
    fun product_isSavedWithThePriceAsWritten() {
        rule.setContent { ProductsScreen(onBack = {}) }
        rule.onNodeWithText(string(R.string.product_add)).performClick()
        rule.onNodeWithText(string(R.string.product_name)).performTextInput("Áo thun")
        rule.onNodeWithText(string(R.string.product_price)).performTextInput("350.00")
        rule.onNodeWithText(string(R.string.product_price_error)).assertIsDisplayed()
        scrollTo(hasText(string(R.string.save)))
        rule.onNodeWithText(string(R.string.save)).assertIsNotEnabled()
        scrollTo(hasText(string(R.string.product_price)))
        rule.onNodeWithText(string(R.string.product_price)).performTextInput("0")
        tap(R.string.save)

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
        tap(R.string.save)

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
        rule.onNodeWithText(string(R.string.template_title)).performTextInput("Báo ship")
        rule.onNodeWithText(string(R.string.template_body)).performTextInput("Ship {{phi}} ạ")
        scrollTo(hasText(string(R.string.template_tags)))
        // The comma and the space after it stay while typing.
        rule.onNodeWithText(string(R.string.template_tags)).performTextInput("ship, ")
        rule.onNodeWithText("ship, ").performTextInput("giao hàng")
        scrollTo(hasText(string(R.string.save)))
        rule.onNodeWithText(string(R.string.save)).assertIsEnabled().performClick()

        waitFor("Báo ship")
        val saved = SellerReplyTemplateDao(DatabaseHelper(context)).listActive().single()
        assertEquals("Ship {{phi}} ạ", saved.body)
        assertEquals(setOf("ship", "giao hàng"), saved.tags.toSet())
    }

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
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
    }

    private fun waitFor(text: String) = rule.waitUntil(5_000) {
        rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun addSnippet(title: String): Int = DatabaseHelper(context).use {
        SnippetsDao(it).insertSnippet(Snippets(0, title, "Dạ phí ship 30k ạ", emptyList())).toInt()
    }

    private fun storedSnippets(): List<Int> = fetchDataFromSQLite(context).map { it.id }

    private fun string(id: Int, vararg args: Any): String = context.getString(id, *args)
}
