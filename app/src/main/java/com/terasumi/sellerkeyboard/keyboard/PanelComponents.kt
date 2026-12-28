package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terasumi.sellerkeyboard.settings.OneHandedSide

/** A small choice or shortcut inside a panel. */
@Composable
internal fun PanelChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    description: String? = null
) {
    val typing = LocalInImeTyping.current
    val colors = typing.style.colors
    Box(
        modifier = modifier
            .height(PANEL_CHIP_HEIGHT)
            .clip(RoundedCornerShape(18.dp))
            .background(if (isSelected) colors.keyActionBackground else colors.spaceBarBackground)
            .clickable(role = Role.Button) {
                typing.onKeyDown()
                onClick()
            }
            .semantics { if (description != null) contentDescription = description }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (isSelected) colors.onActionColor else colors.iconColor,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Keys of a panel, with the look and the touch behavior of the letters. */
@Composable
internal fun PanelKeys(
    rows: List<List<KeyboardKeyDefinition>>,
    rowPitch: Dp,
    onAction: (KeyboardAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val typing = LocalInImeTyping.current
    val currentRows by rememberUpdatedState(rows)
    val currentTyping by rememberUpdatedState(typing)
    val currentOnAction by rememberUpdatedState(onAction)
    val input = remember {
        object : KeyboardKeyInput {
            override fun beginCursorGesture(): Int = NO_CURSOR
            override fun onKeyDown() = currentTyping.onKeyDown()
            override fun onAction(action: KeyboardAction) = currentOnAction(action)
            override fun onToggleLanguage() = Unit
        }
    }
    Box(modifier) {
        KeyboardKeys(
            rows = { currentRows },
            isCapsLockOn = { false },
            style = typing.style.copy(rowPitch = rowPitch, oneHandedSide = OneHandedSide.OFF),
            spaceBar = SpaceBarLabel(),
            input = input
        )
    }
}

/** One line that gets smaller before it gets cut off, for amounts. */
@Composable
internal fun AmountText(
    text: String,
    color: Color,
    maxFontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.SemiBold
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = color, fontWeight = fontWeight),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = maxFontSize, stepSize = 1.sp)
    )
}

/** What a panel returns from [KeyboardKeyInput.beginCursorGesture]: it has no cursor to drag. */
internal const val NO_CURSOR = -1
internal val PANEL_CHIP_HEIGHT = 36.dp
