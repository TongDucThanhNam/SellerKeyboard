package com.terasumi.sellerkeyboard.keyboard

import android.os.SystemClock
import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.ime.GraphemeDeletion
import com.terasumi.sellerkeyboard.ime.InputFieldKind
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.keyboard.theme.LightKeyboardColors
import com.terasumi.sellerkeyboard.settings.OneHandedSide
import com.terasumi.sellerkeyboard.vietnamese.TelexEngine
import com.terasumi.sellerkeyboard.vietnamese.TelexProcessor

/** A field of a panel at rest. Tapping it brings up an [InImeTextEntry] for it. */
@Composable
internal fun InImeTextField(
    value: String,
    label: String,
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val colors = LocalInImeTyping.current.style.colors
    val emptyDescription = stringResource(R.string.entry_hint)
    Row(
        modifier = modifier
            .height(FIELD_HEIGHT)
            .clip(RoundedCornerShape(FIELD_HEIGHT / 2))
            .background(colors.spaceBarBackground)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = accessibilityLabel
                stateDescription = value.ifBlank { emptyDescription }
            }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), colors.hintColor)
        Text(
            text = value.ifBlank { label },
            color = if (value.isBlank()) colors.hintColor else colors.iconColor,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** What the panels need to type into their own fields with the regular keys. */
internal class InImeTyping(
    val style: KeyboardKeyStyle,
    val isVietnameseOn: Boolean,
    val hasNumberRow: Boolean,
    val onKeyDown: () -> Unit,
    val entry: InImeEntryState = InImeEntryState()
)

internal val LocalInImeTyping = staticCompositionLocalOf {
    InImeTyping(
        style = KeyboardKeyStyle(LightKeyboardColors, isLandscape = false),
        isVietnameseOn = true,
        hasNumberRow = false,
        onKeyDown = {}
    )
}

/** The field that the keys type into, if it is one of a panel. The strip above the keys shows it. */
@Stable
internal class InImeEntryState {
    var field by mutableStateOf<InImeEntryField?>(null)
}

internal class InImeEntryField(
    val label: String,
    val value: () -> String,
    val onValueChange: (String) -> Unit,
    val onDone: () -> Unit
)

/** Takes the place of the tools, so that the keys below it keep their full size. */
@Composable
internal fun InImeEntryBar(field: InImeEntryField, colors: KeyboardColors) {
    val value = field.value()
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        ToolbarButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            description = stringResource(R.string.panel_back),
            colors = colors,
            modifier = Modifier.width(44.dp),
            onClick = field.onDone
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .height(FIELD_HEIGHT)
                .clip(RoundedCornerShape(FIELD_HEIGHT / 2))
                .background(colors.spaceBarBackground)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (value.isNotEmpty()) {
                Text(
                    text = value,
                    color = colors.iconColor,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Box(Modifier.padding(horizontal = 1.dp).size(2.dp, 20.dp).background(colors.keyActionBackground))
            if (value.isEmpty()) {
                Text(
                    text = field.label,
                    color = colors.hintColor,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        ToolbarButton(
            icon = Icons.Default.Close,
            description = stringResource(R.string.entry_clear),
            colors = colors,
            modifier = Modifier.width(44.dp),
            isEnabled = value.isNotEmpty(),
            onClick = { field.onValueChange("") }
        )
    }
}

/**
 * The regular keys, typing into [value] instead of the app. An input method cannot open a
 * keyboard for its own text fields, so the panels bring this one along. It fills the space left,
 * and the text itself shows in the strip above.
 * [value] is read per key, because several keys can arrive before the next composition.
 */
@Composable
internal fun InImeTextEntry(
    label: String,
    value: () -> String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    /** Off where the panel shows something above the keys. */
    showsNumberRow: Boolean = LocalInImeTyping.current.hasNumberRow
) {
    val typing = LocalInImeTyping.current
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnDone by rememberUpdatedState(onDone)
    val currentTyping by rememberUpdatedState(typing)
    DisposableEffect(typing.entry, label) {
        val field = InImeEntryField(label, { currentValue() }, { currentOnValueChange(it) }, { currentOnDone() })
        typing.entry.field = field
        onDispose { if (typing.entry.field === field) typing.entry.field = null }
    }
    var runtime by remember { mutableStateOf(KeyboardRuntimeState()) }
    val rows = remember(runtime, showsNumberRow) {
        KeyboardLayoutResolver.resolve(TEXT_ENTRY, runtime.toKeyboardState(), showsNumberRow).rows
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
        val hasNumberRow = rows.size > 4
        val lettersHeight = if (hasNumberRow) maxHeight - numberRowPitch(typing.style.heightPreset) else maxHeight
        KeyboardKeys(
            rows = { rows },
            isCapsLockOn = { runtime.shiftMode == ShiftMode.CAPS_LOCK },
            style = typing.style.copy(rowPitch = lettersHeight / 4, oneHandedSide = OneHandedSide.OFF),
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

private val FIELD_HEIGHT = 40.dp

private val TEXT_ENTRY = EditorSession.Inactive.copy(
    inputType = InputType.TYPE_CLASS_TEXT,
    fieldKind = InputFieldKind.TEXT,
    actionId = EditorInfo.IME_ACTION_DONE
)
