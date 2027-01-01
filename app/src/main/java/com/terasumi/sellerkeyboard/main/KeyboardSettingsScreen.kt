package com.terasumi.sellerkeyboard.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.feedback.FeedbackKind
import com.terasumi.sellerkeyboard.feedback.KeyFeedback
import com.terasumi.sellerkeyboard.settings.KeyboardHeightPreset
import com.terasumi.sellerkeyboard.settings.KeyboardLanguageMode
import com.terasumi.sellerkeyboard.settings.KeyboardPreferences
import com.terasumi.sellerkeyboard.settings.KeyboardSettingsRepository
import com.terasumi.sellerkeyboard.settings.KeyboardThemeMode
import com.terasumi.sellerkeyboard.settings.OneHandedSide
import com.terasumi.sellerkeyboard.suggestion.SharedPreferencesPersonalDictionary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Everything that changes how the keyboard looks and types. An open keyboard follows at once. */
@Composable
fun KeyboardSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember(context) { KeyboardSettingsRepository(context) }
    var preferences by remember { mutableStateOf(repository.snapshot()) }
    var isClipboardOn by remember { mutableStateOf(repository.clipboardHistoryEnabled) }
    var clipboardDays by remember { mutableStateOf(repository.clipboardAutoDeleteDays) }
    var isConfirmingReset by remember { mutableStateOf(false) }
    var sample by rememberSaveable { mutableStateOf("") }

    fun change(updated: KeyboardPreferences) {
        preferences = updated
        repository.save(updated)
    }

    if (isConfirmingReset) {
        ConfirmDialog(
            title = stringResource(R.string.settings_reset_title),
            message = stringResource(R.string.settings_reset_message),
            confirmLabel = stringResource(R.string.settings_reset_confirm),
            onConfirm = {
                repository.resetToDefaults()
                preferences = repository.snapshot()
                isClipboardOn = repository.clipboardHistoryEnabled
                clipboardDays = repository.clipboardAutoDeleteDays
            },
            onDismiss = { isConfirmingReset = false }
        )
    }

    AppScreen(title = stringResource(R.string.tool_settings), onBack = onBack) {
        item("sample") {
            Group {
                FormField(label = stringResource(R.string.settings_try), value = sample, onChange = { sample = it })
            }
        }
        item("typing") { TypingSettings(preferences, ::change) }
        item("look") { LookSettings(preferences, ::change) }
        item("feedback") { FeedbackSettings(preferences, ::change) }
        item("suggestions") { SuggestionSettings(preferences, ::change) }
        item("clipboard") {
            Group(title = stringResource(R.string.clipboard)) {
                SwitchRow(
                    title = stringResource(R.string.settings_clipboard_history),
                    summary = stringResource(R.string.settings_clipboard_history_summary),
                    isOn = isClipboardOn,
                    onChange = {
                        isClipboardOn = it
                        repository.clipboardHistoryEnabled = it
                    }
                )
                if (isClipboardOn) {
                    ChoiceRow(
                        title = stringResource(R.string.settings_clipboard_delete),
                        choices = CLIPBOARD_DAYS.map { days ->
                            days to if (days == 0) {
                                stringResource(R.string.settings_never)
                            } else {
                                pluralStringResource(R.plurals.settings_days, days, days)
                            }
                        },
                        selected = clipboardDays,
                        onSelect = {
                            clipboardDays = it
                            repository.clipboardAutoDeleteDays = it
                        }
                    )
                }
            }
        }
        item("toolbar") {
            Group(title = stringResource(R.string.settings_toolbar)) {
                ToolbarOrder(preferences.toolbarOrder) { change(preferences.copy(toolbarOrder = it)) }
            }
        }
        item("privacy") { PrivacyPolicyLink() }
        item("reset") {
            TextButton(onClick = { isConfirmingReset = true }) {
                Text(stringResource(R.string.settings_reset))
            }
        }
    }
}

@Composable
private fun TypingSettings(preferences: KeyboardPreferences, onChange: (KeyboardPreferences) -> Unit) {
    Group(title = stringResource(R.string.settings_typing)) {
        ChoiceRow(
            title = stringResource(R.string.settings_language),
            choices = languageChoices(),
            selected = preferences.languageMode,
            onSelect = { onChange(preferences.copy(languageMode = it)) }
        )
        SwitchRow(
            title = stringResource(R.string.settings_modern_tone),
            summary = stringResource(R.string.settings_modern_tone_summary),
            isOn = preferences.modernTonePlacement,
            onChange = { onChange(preferences.copy(modernTonePlacement = it)) }
        )
        SwitchRow(
            title = stringResource(R.string.settings_double_space),
            summary = stringResource(R.string.settings_double_space_summary),
            isOn = preferences.doubleSpacePeriod,
            onChange = { onChange(preferences.copy(doubleSpacePeriod = it)) }
        )
        SliderRow(
            title = stringResource(R.string.settings_hold),
            value = preferences.holdMillis.toFloat(),
            range = KeyboardPreferences.HOLD_MILLIS.run { first.toFloat()..last.toFloat() },
            valueLabel = { "${roundedHold(it)} ms" },
            onChange = { onChange(preferences.copy(holdMillis = roundedHold(it))) }
        )
    }
}

@Composable
private fun LookSettings(preferences: KeyboardPreferences, onChange: (KeyboardPreferences) -> Unit) {
    Group(title = stringResource(R.string.settings_look)) {
        ChoiceRow(
            title = stringResource(R.string.settings_theme),
            choices = themeChoices(),
            selected = preferences.themeMode,
            onSelect = { onChange(preferences.copy(themeMode = it)) }
        )
        ChoiceRow(
            title = stringResource(R.string.settings_height),
            choices = heightChoices(),
            selected = preferences.heightPreset,
            onSelect = { onChange(preferences.copy(heightPreset = it)) }
        )
        ChoiceRow(
            title = stringResource(R.string.settings_one_handed),
            choices = listOf(
                OneHandedSide.OFF to stringResource(R.string.one_handed_off),
                OneHandedSide.LEFT to stringResource(R.string.one_handed_left),
                OneHandedSide.RIGHT to stringResource(R.string.one_handed_right)
            ),
            selected = preferences.oneHandedSide,
            onSelect = { onChange(preferences.copy(oneHandedSide = it)) }
        )
        SwitchRow(stringResource(R.string.settings_number_row), preferences.numberRow, {
            onChange(preferences.copy(numberRow = it))
        })
        SwitchRow(
            title = stringResource(R.string.settings_symbol_hints),
            summary = stringResource(R.string.settings_symbol_hints_summary),
            isOn = preferences.symbolHints,
            onChange = { onChange(preferences.copy(symbolHints = it)) }
        )
        SwitchRow(stringResource(R.string.settings_key_borders), preferences.keyBorders, {
            onChange(preferences.copy(keyBorders = it))
        })
        SwitchRow(stringResource(R.string.settings_high_contrast), preferences.highContrast, {
            onChange(preferences.copy(highContrast = it))
        })
    }
}

/** Finer steps cannot be felt. */
private fun roundedHold(millis: Float): Int = (millis / 10f).roundToInt() * 10

/** Every change is played at once, so that the right strength is found without leaving the page. */
@Composable
private fun FeedbackSettings(preferences: KeyboardPreferences, onChange: (KeyboardPreferences) -> Unit) {
    val context = LocalContext.current
    val feedback = remember(context) { KeyFeedback(context) }
    DisposableEffect(feedback) { onDispose(feedback::close) }
    fun changeAndPlay(updated: KeyboardPreferences) {
        onChange(updated)
        feedback.play(FeedbackKind.KEY, updated)
    }

    Group(title = stringResource(R.string.settings_feedback)) {
        SwitchRow(stringResource(R.string.settings_popup), preferences.popupPreview, {
            onChange(preferences.copy(popupPreview = it))
        })
        SwitchRow(stringResource(R.string.settings_haptic), preferences.hapticEnabled, {
            changeAndPlay(preferences.copy(hapticEnabled = it))
        })
        if (preferences.hapticEnabled) {
            SliderRow(
                title = stringResource(R.string.settings_haptic_strength),
                value = preferences.hapticStrength.toFloat(),
                range = 1f..255f,
                valueLabel = { percent(it / 255f) },
                onChange = { changeAndPlay(preferences.copy(hapticStrength = it.toInt())) }
            )
        }
        SwitchRow(stringResource(R.string.settings_sound), preferences.soundEnabled, {
            changeAndPlay(preferences.copy(soundEnabled = it))
        })
        if (preferences.soundEnabled) {
            SliderRow(
                title = stringResource(R.string.settings_sound_volume),
                value = preferences.soundVolume,
                range = 0f..1f,
                valueLabel = ::percent,
                onChange = { changeAndPlay(preferences.copy(soundVolume = it)) }
            )
        }
    }
}

private fun percent(share: Float): String = "${(share * 100).roundToInt()}%"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionSettings(preferences: KeyboardPreferences, onChange: (KeyboardPreferences) -> Unit) {
    val context = LocalContext.current
    val dictionary = remember(context) { SharedPreferencesPersonalDictionary(context) }
    var words by remember { mutableStateOf(dictionary.words()) }
    var newWord by rememberSaveable { mutableStateOf("") }
    var isConfirmingClear by remember { mutableStateOf(false) }
    var isShowingSource by rememberSaveable { mutableStateOf(false) }

    if (isShowingSource) WordSourceDialog(onDismiss = { isShowingSource = false })
    if (isConfirmingClear) {
        ConfirmDialog(
            title = stringResource(R.string.settings_words_clear_title),
            message = stringResource(R.string.settings_words_clear_message),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                dictionary.clear()
                words = emptySet()
            },
            onDismiss = { isConfirmingClear = false }
        )
    }

    Group(title = stringResource(R.string.settings_suggestions)) {
        SwitchRow(
            title = stringResource(R.string.settings_learning),
            summary = stringResource(R.string.settings_learning_summary),
            isOn = preferences.learningEnabled,
            onChange = { onChange(preferences.copy(learningEnabled = it)) }
        )
        FieldDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FormField(
                label = stringResource(R.string.settings_words_add),
                value = newWord,
                onChange = { newWord = it },
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                enabled = newWord.isNotBlank(),
                onClick = {
                    if (dictionary.add(newWord)) words = dictionary.words()
                    newWord = ""
                }
            ) { Text(stringResource(R.string.add)) }
        }
        if (words.isNotEmpty()) {
            GroupContent {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    words.sorted().forEach { word ->
                        val removeLabel = stringResource(R.string.settings_words_remove, word)
                        InputChip(
                            selected = false,
                            onClick = {
                                dictionary.remove(word)
                                words = dictionary.words()
                            },
                            label = { Text(word) },
                            trailingIcon = {
                                Icon(Icons.Default.Close, null, Modifier.size(InputChipDefaults.AvatarSize))
                            },
                            modifier = Modifier.semantics { contentDescription = removeLabel }
                        )
                    }
                }
                TextButton(onClick = { isConfirmingClear = true }) {
                    Text(stringResource(R.string.settings_words_clear))
                }
            }
        }
        FieldDivider()
        LinkRow(
            title = stringResource(R.string.settings_word_source),
            summary = stringResource(R.string.settings_word_source_summary),
            onClick = { isShowingSource = true }
        )
    }
}

/** Google Play asks for the privacy policy inside the app as well as in the store. */
@Composable
private fun PrivacyPolicyLink() {
    val uriHandler = LocalUriHandler.current
    Group {
        LinkRow(
            title = stringResource(R.string.settings_privacy_policy),
            summary = stringResource(R.string.settings_privacy_policy_summary),
            // A phone without a browser has nothing to open the page with.
            onClick = { runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) } }
        )
    }
}

/** The notices that the sources of the English words ask to pass on. */
@Composable
private fun WordSourceDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val notice by produceState("") {
        value = withContext(Dispatchers.IO) {
            context.assets.open(WORD_SOURCE_NOTICE).bufferedReader().use { it.readText() }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_word_source)) },
        text = {
            Text(
                text = notice,
                modifier = Modifier.verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodySmall
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

/** The tools of the keyboard toolbar: which ones are shown, and in which order. */
@Composable
internal fun ToolbarOrder(order: List<String>, onChange: (List<String>) -> Unit) {
    // The settings have a place of their own at the start of the toolbar.
    val tools = order - SETTINGS_TOOL
    val hidden = KeyboardPreferences.DEFAULT_TOOLBAR_ORDER - order.toSet() - SETTINGS_TOOL
    (tools + hidden + SETTINGS_TOOL).forEach { tool ->
        val isMovable = tool != SETTINGS_TOOL && tool in order
        val index = tools.indexOf(tool)
        val label = toolLabel(tool)
        fun moveTo(target: Int) = onChange(
            tools.toMutableList().apply { add(target, removeAt(index)) } + (order - tools.toSet())
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (isMovable) {
                IconButton(enabled = index > 0, onClick = { moveTo(index - 1) }) {
                    Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.settings_move_up, label))
                }
                IconButton(enabled = index < tools.lastIndex, onClick = { moveTo(index + 1) }) {
                    Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.settings_move_down, label))
                }
            }
            Switch(
                checked = tool in order,
                onCheckedChange = { onChange(if (it) order + tool else order - tool) },
                modifier = Modifier.semantics { contentDescription = label }
            )
        }
    }
}

@Composable
private fun toolLabel(tool: String): String = when (tool) {
    "replies" -> stringResource(R.string.snippet_list)
    "products" -> stringResource(R.string.products)
    "clipboard" -> stringResource(R.string.clipboard)
    "calculator" -> stringResource(R.string.calculator)
    "translate" -> stringResource(R.string.translate)
    "voice" -> stringResource(R.string.voice)
    "emoji" -> stringResource(R.string.emoji)
    "settings" -> stringResource(R.string.settings)
    else -> tool
}

@Composable
internal fun languageChoices() = listOf(
    KeyboardLanguageMode.VIETNAMESE_ENGLISH to stringResource(R.string.language_both),
    KeyboardLanguageMode.VIETNAMESE to stringResource(R.string.language_vietnamese),
    KeyboardLanguageMode.ENGLISH to stringResource(R.string.language_english)
)

@Composable
internal fun themeChoices() = listOf(
    KeyboardThemeMode.SYSTEM to stringResource(R.string.theme_system),
    KeyboardThemeMode.LIGHT to stringResource(R.string.theme_light),
    KeyboardThemeMode.DARK to stringResource(R.string.theme_dark)
)

@Composable
internal fun heightChoices() = listOf(
    KeyboardHeightPreset.COMPACT to stringResource(R.string.height_compact),
    KeyboardHeightPreset.STANDARD to stringResource(R.string.height_standard),
    KeyboardHeightPreset.TALL to stringResource(R.string.height_tall)
)

/** 0 keeps the history until it is full. */
private val CLIPBOARD_DAYS = listOf(1, 7, 30, 0)

internal const val PRIVACY_POLICY_URL =
    "https://github.com/TongDucThanhNam/SellerKeyboard/blob/main/docs/privacy-policy.md"

private const val SETTINGS_TOOL = "settings"
private const val WORD_SOURCE_NOTICE = "licenses/english_words.txt"
