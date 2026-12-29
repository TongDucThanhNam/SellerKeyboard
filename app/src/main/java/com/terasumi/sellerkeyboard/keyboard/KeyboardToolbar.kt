package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardVoice
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.ime.ActiveImeSurface
import com.terasumi.sellerkeyboard.ime.EditorPrivacyPolicy
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors

internal enum class KeyboardPage(val surface: ActiveImeSurface) {
    Keyboard(ActiveImeSurface.KEYBOARD),
    Snippets(ActiveImeSurface.REPLIES),
    Calculator(ActiveImeSurface.CALCULATOR),
    Emoji(ActiveImeSurface.EMOJI),
    Translate(ActiveImeSurface.TRANSLATE),
    Products(ActiveImeSurface.PRODUCTS),
    Clipboard(ActiveImeSurface.CLIPBOARD);

    companion object {
        fun of(surface: ActiveImeSurface): KeyboardPage = entries.first { it.surface == surface }
    }
}

internal data class KeyboardPageItem(
    val page: KeyboardPage?,
    val toolId: String,
    val icon: ImageVector,
    val label: String
)

internal fun toolbarItemsForPrivacy(
    pageItems: List<KeyboardPageItem>,
    privacy: EditorPrivacyPolicy
): List<KeyboardPageItem> = if (privacy.isSensitive) {
    pageItems.filter { it.toolId == "keyboard" || it.toolId == "settings" }
} else {
    pageItems.filter { it.toolId != "translate" || privacy.canUseTranslation }
}

/**
 * The first place is for the settings on the letters, and for the way back to them on a panel.
 * Above suggestions, it is the way back to those.
 * So every other tool stays where it is when a panel opens.
 */
internal fun toolbarItemsOn(page: KeyboardPage, items: List<KeyboardPageItem>): List<KeyboardPageItem> {
    val (first, tools) = items.partition { it.toolId == "keyboard" || it.toolId == "settings" }
    val wanted = if (page == KeyboardPage.Keyboard) "settings" else "keyboard"
    return listOfNotNull(first.firstOrNull { it.toolId == wanted } ?: first.firstOrNull()) + tools
}

/** The tools in the order the user chose. */
@Composable
internal fun rememberToolbarItems(order: List<String>): List<KeyboardPageItem> {
    val items = listOf(
        KeyboardPageItem(KeyboardPage.Keyboard, "keyboard", Icons.Outlined.Keyboard, stringResource(R.string.keyboard)),
        KeyboardPageItem(
            KeyboardPage.Snippets,
            "replies",
            Icons.AutoMirrored.Outlined.TextSnippet,
            stringResource(R.string.snippet_list)
        ),
        KeyboardPageItem(
            KeyboardPage.Calculator,
            "calculator",
            Icons.Outlined.Calculate,
            stringResource(R.string.calculator)
        ),
        KeyboardPageItem(KeyboardPage.Emoji, "emoji", Icons.Outlined.EmojiEmotions, stringResource(R.string.emoji)),
        KeyboardPageItem(
            KeyboardPage.Translate,
            "translate",
            Icons.Outlined.Translate,
            stringResource(R.string.translate)
        ),
        KeyboardPageItem(
            KeyboardPage.Products,
            "products",
            Icons.Outlined.ShoppingBag,
            stringResource(R.string.products)
        ),
        KeyboardPageItem(
            KeyboardPage.Clipboard,
            "clipboard",
            Icons.Outlined.ContentPaste,
            stringResource(R.string.clipboard)
        ),
        KeyboardPageItem(null, "voice", Icons.Outlined.KeyboardVoice, stringResource(R.string.voice)),
        KeyboardPageItem(null, "settings", Icons.Outlined.Settings, stringResource(R.string.settings))
    )
    return remember(order, items) {
        items.filter { it.toolId == "keyboard" || it.toolId in order }
            .sortedBy { if (it.toolId == "keyboard") -1 else order.indexOf(it.toolId) }
    }
}

@Composable
internal fun KeyboardToolbar(
    myColor: KeyboardColors,
    pageItems: List<KeyboardPageItem>,
    currentPage: KeyboardPage,
    voiceCancelLabel: String,
    isLandscape: Boolean,
    isPasswordField: Boolean,
    canUseVoiceInput: Boolean,
    isVoiceActive: Boolean,
    activeProfileName: String,
    onSelectPage: (KeyboardPage) -> Unit,
    onOpenSettings: () -> Unit,
    onVoiceInput: () -> Unit,
    /** Set when the tools were opened on top of the suggestions. */
    onShowSuggestions: (() -> Unit)? = null
) {
    val shownItems = toolbarItemsOn(currentPage, pageItems)
    val isCrowded = shownItems.size > MAX_EVEN_ITEMS && !isLandscape
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(KEYBOARD_STRIP_HEIGHT)
            .then(if (isCrowded) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val share = if (isCrowded) Modifier.widthIn(min = 48.dp) else evenShare(shownItems.size)
        if (onShowSuggestions != null) {
            ToolbarButton(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                description = stringResource(R.string.show_suggestions),
                colors = myColor,
                onClick = onShowSuggestions,
                modifier = share
            )
        }
        shownItems.drop(if (onShowSuggestions != null) 1 else 0).forEach { item ->
            val isVoice = item.toolId == "voice"
            val isActive = if (isVoice) isVoiceActive else item.page == currentPage
            ToolbarButton(
                icon = if (isVoice && isVoiceActive) Icons.Default.Stop else item.icon,
                description = if (isVoice && isVoiceActive) voiceCancelLabel else item.label,
                isSelected = isActive,
                isEnabled = when {
                    isVoice -> !isPasswordField && canUseVoiceInput
                    item.toolId == "settings" -> true
                    else -> !isPasswordField || item.page == KeyboardPage.Keyboard
                },
                colors = myColor,
                modifier = share,
                onClick = {
                    when {
                        isVoice -> onVoiceInput()
                        item.page != null -> onSelectPage(item.page)
                        else -> onOpenSettings()
                    }
                }
            )
        }
        if (activeProfileName != "Global") {
            Text(
                text = activeProfileName,
                color = myColor.hintColor,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 88.dp)
                    .padding(horizontal = 6.dp)
                    .semantics { contentDescription = "Active profile $activeProfileName" }
            )
        }
    }
}

/** Two or three tools stay together at the start instead of drifting apart. */
private fun RowScope.evenShare(count: Int): Modifier =
    if (count >= 4) Modifier.weight(1f) else Modifier.widthIn(min = 56.dp)

@Composable
internal fun ToolbarButton(
    icon: ImageVector,
    description: String,
    colors: KeyboardColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isEnabled: Boolean = true
) {
    // Read while drawing only, so its animation composes nothing again.
    val selection = animateFloatAsState(if (isSelected) 1f else 0f, tween(SELECT_MILLIS), label = "selected")
    val restTint = if (isEnabled) colors.iconColor.copy(alpha = 0.8f) else colors.hintColor.copy(alpha = 0.4f)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .drawBehind { drawRect(colors.keyActionBackground, alpha = selection.value) },
            contentAlignment = Alignment.Center
        ) {
            // The Icon of Material 3 that takes a changing tint keeps showing the icon before.
            val painter = rememberVectorPainter(icon)
            Spacer(
                Modifier.size(22.dp).drawBehind {
                    val tint = lerp(restTint, colors.onActionColor, selection.value)
                    with(painter) { draw(size, colorFilter = ColorFilter.tint(tint)) }
                }
            )
        }
    }
}

private const val MAX_EVEN_ITEMS = 8
private const val SELECT_MILLIS = 130
