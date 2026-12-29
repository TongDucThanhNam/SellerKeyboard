package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolbarItemsTest {
    private fun items(vararg tools: String) =
        tools.map { KeyboardPageItem(null, it, Icons.Outlined.Keyboard, it) }

    private fun shown(page: KeyboardPage, vararg tools: String) =
        toolbarItemsOn(page, items(*tools)).map { it.toolId }

    @Test
    fun onlyTheFirstPlaceChangesBetweenLettersAndPanels() {
        val tools = arrayOf("keyboard", "replies", "settings", "calculator")
        assertEquals(listOf("settings", "replies", "calculator"), shown(KeyboardPage.Keyboard, *tools))
        assertEquals(listOf("keyboard", "replies", "calculator"), shown(KeyboardPage.Calculator, *tools))
    }

    @Test
    fun hiddenSettings_leaveTheirPlaceToTheLetters() {
        assertEquals(listOf("keyboard", "replies"), shown(KeyboardPage.Keyboard, "keyboard", "replies"))
    }

    @Test
    fun aSensitiveField_offersOnlyTheSettings() {
        assertEquals(listOf("settings"), shown(KeyboardPage.Keyboard, "keyboard", "settings"))
    }
}
