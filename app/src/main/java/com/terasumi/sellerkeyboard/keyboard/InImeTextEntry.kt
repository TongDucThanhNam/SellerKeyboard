package com.terasumi.sellerkeyboard.keyboard

import android.os.SystemClock
import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.ime.GraphemeDeletion
import com.terasumi.sellerkeyboard.ime.InputFieldKind
import com.terasumi.sellerkeyboard.keyboard.theme.LightKeyboardColors
import com.terasumi.sellerkeyboard.settings.OneHandedSide
import com.terasumi.sellerkeyboard.vietnamese.TelexEngine
import com.terasumi.sellerkeyboard.vietnamese.TelexProcessor

/**
 * Text entry hosted by the IME cannot rely on another software keyboard. This
 * field and keypad keep editing local while the target editor connection stays
 * active, so reply search and template variables remain usable on touch devices.
 */
@Composable
internal fun InImeTextField(
    value: String,
    label: String,
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val emptyDescription = stringResource(R.string.entry_hint)
    Surface(
        modifier = modifier
            .height(48.dp)
            .semantics {
                contentDescription = accessibilityLabel
                stateDescription = value.ifBlank { emptyDescription }
            }
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.18f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value.ifBlank { emptyDescription },
                style = MaterialTheme.typography.bodyMedium,
                color = if (value.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** What the panels need to type into their own fields with the regular keys. */
internal class InImeTyping(
    val style: KeyboardKeyStyle,
    val isVietnameseOn: Boolean,
    val onKeyDown: () -> Unit
)

internal val LocalInImeTyping = staticCompositionLocalOf {
    InImeTyping(KeyboardKeyStyle(LightKeyboardColors, isLandscape = false), isVietnameseOn = true, onKeyDown = {})
}

/**
 * The regular keys, typing into [value] instead of the app. An input method cannot open a
 * keyboard for its own text fields, so the panels bring this one along. It fills the space left.
 * [value] is read per key, because several keys can arrive before the next composition.
 */
@Composable
internal fun CompactInImeTextKeypad(
    value: () -> String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    isNumeric: Boolean = false
) {
    val typing = LocalInImeTyping.current
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnDone by rememberUpdatedState(onDone)
    val currentTyping by rememberUpdatedState(typing)
    var runtime by remember { mutableStateOf(KeyboardRuntimeState()) }
    val session = remember(isNumeric) { if (isNumeric) NUMBER_ENTRY else TEXT_ENTRY }
    val rows = remember(session, runtime) {
        KeyboardLayoutResolver.resolve(session, runtime.toKeyboardState(), includeNumberRow = false).rows
            .map { row -> row.filterNot { it.role == KeyboardKeyRole.EMOJI } }
    }
    val input = remember {
        object : KeyboardKeyInput {
            private val telex = TelexEngine()
            private var lastShiftMillis = 0L

            override fun beginCursorGesture(): Int = NO_CURSOR
            override fun onToggleLanguage() = Unit

            override fun onKeyDown() = currentTyping.onKeyDown()

            override fun onAction(action: KeyboardAction) {
                val text = currentValue()
                when (action) {
                    is KeyboardAction.KeyPress -> {
                        currentOnValueChange(InImeText.type(text, action.key, telex.takeIf { currentTyping.isVietnameseOn }))
                        if (runtime.shiftMode == ShiftMode.ONE_SHOT) {
                            runtime = runtime.copy(shiftMode = ShiftMode.LOWERCASE)
                        }
                    }
                    KeyboardAction.Space -> currentOnValueChange("$text ")
                    KeyboardAction.Delete -> currentOnValueChange(InImeText.deleteCharacter(text))
                    KeyboardAction.DeleteWord -> currentOnValueChange(InImeText.deleteWord(text))
                    KeyboardAction.Shift -> {
                        val now = SystemClock.uptimeMillis()
                        runtime = runtime.copy(
                            shiftMode = resolveShiftMode(
                                runtime.shiftMode,
                                now - lastShiftMillis,
                                DEFAULT_SHIFT_DOUBLE_TAP_TIMEOUT_MS
                            )
                        )
                        lastShiftMillis = now
                    }
                    is KeyboardAction.SwitchState -> runtime = KeyboardRuntimeState.fromKeyboardState(action.newState)
                    KeyboardAction.Enter -> currentOnDone()
                    else -> Unit
                }
            }
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        KeyboardKeys(
            rows = { rows },
            isCapsLockOn = { runtime.shiftMode == ShiftMode.CAPS_LOCK },
            style = typing.style.copy(rowPitch = maxHeight / rows.size, oneHandedSide = OneHandedSide.OFF),
            spaceBar = SpaceBarLabel(),
            input = input
        )
    }
}

internal object InImeText {
    /** Adds [key] to the end of [text], as a Telex key when it continues a word. */
    fun type(text: String, key: String, telex: TelexEngine?): String {
        if (telex == null || !TelexProcessor.isLatinLetterKey(key)) return text + key
        val word = text.takeLastWhile(Char::isLetter)
        val raw = if (word.isEmpty()) "" else telex.decompose(word) ?: return text + key
        return text.dropLast(word.length) + telex.transform(raw + key)
    }

    fun deleteCharacter(text: String): String =
        text.dropLast(GraphemeDeletion.previousClusterUtf16Length(text))

    fun deleteWord(text: String): String = text.trimEnd().dropLastWhile { !it.isWhitespace() }
}

private const val NO_CURSOR = -1

private val TEXT_ENTRY = EditorSession.Inactive.copy(
    inputType = InputType.TYPE_CLASS_TEXT,
    fieldKind = InputFieldKind.TEXT,
    actionId = EditorInfo.IME_ACTION_DONE
)

private val NUMBER_ENTRY = EditorSession.Inactive.copy(
    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
    fieldKind = InputFieldKind.DECIMAL,
    actionId = EditorInfo.IME_ACTION_DONE
)
