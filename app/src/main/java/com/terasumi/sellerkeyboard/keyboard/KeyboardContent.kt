package com.terasumi.sellerkeyboard.keyboard

import android.content.res.Configuration
import android.text.InputType
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.feedback.FeedbackKind
import com.terasumi.sellerkeyboard.ime.ActiveImeSurface
import com.terasumi.sellerkeyboard.ime.CursorTrack
import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.ime.InputFieldKind
import com.terasumi.sellerkeyboard.ime.acceptsPictures
import com.terasumi.sellerkeyboard.ime.policy
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardTheme
import com.terasumi.sellerkeyboard.keyboard.theme.keyboardColors
import com.terasumi.sellerkeyboard.keyboard.theme.usesDarkTheme
import com.terasumi.sellerkeyboard.performance.AndroidPerformanceTracer
import com.terasumi.sellerkeyboard.performance.trace
import com.terasumi.sellerkeyboard.settings.KeyboardLanguageMode
import com.terasumi.sellerkeyboard.settings.KeyboardPreferences
import com.terasumi.sellerkeyboard.voice.VoiceTypingState

private const val VIETNAMESE = "Tiếng Việt"
private const val ENGLISH = "English"

@Composable
internal fun KeyboardContent(host: KeyboardHost) {
    val preferences = host.preferences
    val isDark = usesDarkTheme(preferences, isSystemInDarkTheme())
    val colors = keyboardColors(isDark, preferences.highContrast)
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val page = KeyboardPage.of(host.session.activeSurface)
    var surfaceBeforeVoice by remember { mutableStateOf(ActiveImeSurface.KEYBOARD) }

    // The copied message that the replies were opened for.
    var customerMessage by remember(host.session.id) { mutableStateOf<String?>(null) }
    // The reply whose typed shortcut was tapped, while it still has blanks.
    var replyToFill by remember(host.session.id) { mutableStateOf<ReplyToFill?>(null) }
    // One per page: the strip must not show the field of a panel that is on its way out.
    val entry = remember(page) { InImeEntryState() }
    val replyLibrary = rememberReplyLibrary()

    fun startVoice() {
        host.input.finishComposing()
        surfaceBeforeVoice = host.session.activeSurface
        host.showSurface(ActiveImeSurface.KEYBOARD)
        host.voice?.start()
    }

    val navBarHeight = navigationBarHeight()
    val isFourRowMode by remember(host) {
        derivedStateOf {
            when (host.runtime.toKeyboardState()) {
                KeyboardState.NUMBERS, KeyboardState.SYMBOLS -> true
                else -> false
            }
        }
    }
    val fixedHeight = if (page != KeyboardPage.Calculator) {
        val bodyHeight = if (page == KeyboardPage.Keyboard) {
            val hasFiveRows = preferences.numberRow && !isLandscape &&
                !isPadField(host.session) && !isFourRowMode
            keyRowPitch(preferences.heightPreset, isLandscape) * 4 +
                if (hasFiveRows) numberRowPitch(preferences.heightPreset) else 0.dp
        } else {
            panelHeight(preferences, isLandscape)
        }
        KEYBOARD_STRIP_HEIGHT + bodyHeight + imeBottomPadding(navBarHeight)
    } else {
        null
    }
    KeyboardTheme(colors, isDark) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fixedHeight != null) Modifier.height(fixedHeight) else Modifier)
                .background(colors.keyboardBackground)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .padding(bottom = imeBottomPadding(navBarHeight) - keyTouchMargin(navBarHeight))
        ) {
            KeyboardStrip(
                host = host,
                onFindReplies = { message ->
                    customerMessage = message
                    replyToFill = null
                    host.showSurface(ActiveImeSurface.REPLIES)
                },
                onFillReply = { reply ->
                    customerMessage = null
                    replyToFill = reply
                    host.showSurface(ActiveImeSurface.REPLIES)
                },
                colors = colors,
                isLandscape = isLandscape,
                page = page,
                toolbar = { onShowSuggestions ->
                    entry.field?.let { field ->
                        InImeEntryBar(field, colors)
                        return@KeyboardStrip
                    }
                    Toolbar(
                        host = host,
                        colors = colors,
                        isLandscape = isLandscape,
                        page = page,
                        onSelectPage = { selected ->
                            customerMessage = null
                            replyToFill = null
                            host.showSurface(selected.surface)
                        },
                        onStartVoice = ::startVoice,
                        onStopVoice = {
                            host.voice?.cancel()
                            host.showSurface(surfaceBeforeVoice)
                        },
                        onShowSuggestions = onShowSuggestions
                    )
                },
                voiceActions = remember(host) {
                    VoiceActions(
                        onInsert = { transcript ->
                            host.input.perform(KeyboardAction.KeyPress(transcript))
                            host.voice?.discardResult()
                            host.showSurface(surfaceBeforeVoice)
                        },
                        onRetry = { host.voice?.start() },
                        onCancel = {
                            host.voice?.cancel()
                            host.showSurface(surfaceBeforeVoice)
                        },
                        onDiscard = {
                            host.voice?.discardResult()
                            host.showSurface(surfaceBeforeVoice)
                        }
                    )
                }
            )
            LettersOrPanel(
                shown = ShownPage(page, host.session.id, entry, customerMessage, replyToFill),
                letters = { isShown -> Keys(host, colors, isLandscape, isShown) }
            ) { shown ->
                val style = keyStyle(host.preferences, colors, isLandscape)
                val hasNumberRow = host.preferences.numberRow && !isLandscape
                val typing = remember(host, style, host.isVietnameseOn, hasNumberRow, shown.entry) {
                    InImeTyping(style, host.isVietnameseOn, hasNumberRow, { host.playKeyFeedback(it) }, shown.entry)
                }
                CompositionLocalProvider(LocalInImeTyping provides typing) {
                    Panel(host, replyLibrary, colors, isLandscape, shown, onStartVoice = ::startVoice)
                }
            }
        }
    }
}

@Composable
private fun Toolbar(
    host: KeyboardHost,
    colors: KeyboardColors,
    isLandscape: Boolean,
    page: KeyboardPage,
    onSelectPage: (KeyboardPage) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onShowSuggestions: (() -> Unit)?
) {
    val session = host.session
    val voiceState = host.voice?.state?.collectAsState()?.value
    val isVoiceActive = voiceState is VoiceTypingState.Listening || voiceState is VoiceTypingState.Processing
    val allItems = rememberToolbarItems(host.preferences.toolbarOrder)
    val items = remember(allItems, session.privacy) { toolbarItemsForPrivacy(allItems, session.privacy) }
    KeyboardToolbar(
        myColor = colors,
        pageItems = items,
        currentPage = page,
        voiceCancelLabel = stringResource(R.string.voice_cancel),
        isLandscape = isLandscape,
        isPasswordField = session.privacy.isSensitive,
        canUseVoiceInput = host.voice != null && host.isVoiceTypingOn && session.policy().canUseVoiceTyping,
        isVoiceActive = isVoiceActive,
        activeProfileName = session.activeProfileName,
        onSelectPage = { selected ->
            AndroidPerformanceTracer.trace("SellerKeyboard.surfaceSwitch") {
                host.playKeyFeedback()
                host.input.finishComposing()
                onSelectPage(selected)
            }
        },
        onOpenSettings = {
            host.playKeyFeedback()
            host.openSettings()
        },
        onVoiceInput = {
            host.playKeyFeedback()
            if (isVoiceActive) onStopVoice() else onStartVoice()
        },
        onShowSuggestions = onShowSuggestions
    )
}

@Composable
private fun Keys(host: KeyboardHost, colors: KeyboardColors, isLandscape: Boolean, isShown: () -> Boolean) {
    val layoutState = remember(host) {
        derivedStateOf {
            when (val state = host.runtime.toKeyboardState()) {
                KeyboardState.CAPS, KeyboardState.DOUBLECAPS -> KeyboardState.NOCAPS
                else -> state
            }
        }
    }
    val layoutRows = remember(host) {
        derivedStateOf {
            KeyboardLayoutResolver.resolve(
                session = host.session,
                state = layoutState.value,
                includeNumberRow = host.preferences.numberRow
            ).rows
        }
    }
    val rows = remember(host) {
        derivedStateOf {
            KeyboardLayoutResolver.resolve(
                session = host.session,
                state = host.runtime.toKeyboardState(),
                includeNumberRow = host.preferences.numberRow
            ).rows
        }
    }
    val preferences = host.preferences
    val input = remember(host) {
        object : KeyboardKeyInput {
            override fun beginCursorDrag(): CursorTrack? = host.input.beginCursorDrag()
            override fun beginDeleteDrag(): CursorTrack? = host.input.beginDeleteDrag()
            override fun onFeedback(kind: FeedbackKind) {
                if (kind != FeedbackKind.REPEATED_DELETE || host.input.canDelete) host.playKeyFeedback(kind)
            }
            override fun onToggleLanguage() = host.toggleVietnamese()
            override fun onSwitchKeyboard() = host.switchKeyboard()
            override fun onAction(action: KeyboardAction) {
                AndroidPerformanceTracer.trace("SellerKeyboard.keyDispatch") {
                    if (action == KeyboardAction.OpenEmoji) {
                        host.input.finishComposing()
                        host.showSurface(ActiveImeSurface.EMOJI)
                    } else {
                        host.input.perform(action)
                    }
                }
            }
        }
    }
    KeyboardKeys(
        rows = { rows.value },
        isCapsLockOn = { host.runtime.shiftMode == ShiftMode.CAPS_LOCK },
        style = keyStyle(preferences, colors, isLandscape)
            .copy(
                offersKeyboardSwitch = host.offersKeyboardSwitch,
                bottomMargin = keyTouchMargin(navigationBarHeight())
            ),
        spaceBar = spaceBarLabel(host.session, host.isVietnameseOn, stringResource(R.string.vietnamese_input)),
        input = input,
        isShown = isShown,
        isUppercase = { host.runtime.toKeyboardState().let { it == KeyboardState.CAPS || it == KeyboardState.DOUBLECAPS } },
        layoutRows = { layoutRows.value }
    )
}

private fun keyStyle(preferences: KeyboardPreferences, colors: KeyboardColors, isLandscape: Boolean) =
    KeyboardKeyStyle(
        colors = colors,
        isLandscape = isLandscape,
        showPopups = preferences.popupPreview,
        showBorders = preferences.keyBorders,
        showSymbolHints = preferences.symbolHints,
        heightPreset = preferences.heightPreset,
        oneHandedSide = preferences.oneHandedSide,
        holdMillis = preferences.holdMillis
    )

internal fun spaceBarLabel(
    session: EditorSession,
    isVietnameseOn: Boolean,
    toggleLabel: String
): SpaceBarLabel {
    if (!session.policy().canUseTelex) return SpaceBarLabel()
    return when (session.languageMode) {
        KeyboardLanguageMode.VIETNAMESE -> SpaceBarLabel(VIETNAMESE)
        KeyboardLanguageMode.ENGLISH -> SpaceBarLabel(ENGLISH)
        KeyboardLanguageMode.VIETNAMESE_ENGLISH -> SpaceBarLabel(
            text = if (isVietnameseOn) VIETNAMESE else ENGLISH,
            toggleDescription = "$toggleLabel ${if (isVietnameseOn) "VI" else "EN"}"
        )
    }
}

@Composable
private fun Panel(
    host: KeyboardHost,
    replyLibrary: ReplyLibrary,
    colors: KeyboardColors,
    isLandscape: Boolean,
    shown: ShownPage,
    onStartVoice: () -> Unit
) {
    // As tall as the letters, so switching back and forth does not move the app behind.
    val height = panelHeight(host.preferences, isLandscape)
    // The seller formulas need a little more when the letters are set very low.
    val isFixedHeight = shown.page != KeyboardPage.Calculator
    Box(modifier = if (isFixedHeight) Modifier.height(height) else Modifier.heightIn(min = height)) {
        when (shown.page) {
            KeyboardPage.Keyboard -> Unit
            KeyboardPage.Snippets -> SnippetsKeyboard(
                library = replyLibrary,
                myColor = colors,
                isLandscape = isLandscape,
                activeProfileId = host.session.activeProfileId,
                preferredReplyPackId = host.session.preferredReplyPackId,
                customerMessage = shown.customerMessage,
                replyToFill = shown.replyToFill,
                pictureTarget = PictureTarget(host.session.acceptsPictures(), host::commitStoredPicture),
                onAddReply = host::openApp,
                onOpenTool = { toolId ->
                    when (toolId) {
                        "products" -> host.showSurface(ActiveImeSurface.PRODUCTS)
                        "clipboard" -> host.showSurface(ActiveImeSurface.CLIPBOARD)
                        "calculator" -> host.showSurface(ActiveImeSurface.CALCULATOR)
                        "translate" -> host.showSurface(ActiveImeSurface.TRANSLATE)
                        "emoji" -> host.showSurface(ActiveImeSurface.EMOJI)
                        "voice" -> onStartVoice()
                        "settings" -> host.openSettings()
                    }
                },
                onAction = host.input::perform
            )
            KeyboardPage.Calculator -> CalculatorPanel(
                height = height,
                format = AmountFormat.of(host.session.fieldKind),
                onInsert = { host.input.perform(KeyboardAction.KeyPress(it)) }
            )
            KeyboardPage.Emoji -> EmojiKeyboard(
                isLandscape = isLandscape,
                remembersRecents = host.session.privacy.canLearn,
                onEmoji = { host.input.perform(KeyboardAction.KeyPress(it)) }
            )
            KeyboardPage.Translate -> host.translation?.let { translation ->
                val selectedText = remember { host.input.selectedText() }
                val cursor = remember { host.input.cursorPosition }
                TranslationKeyboard(
                    controller = translation,
                    selectedText = selectedText,
                    selectionEnd = cursor,
                    isSensitive = host.session.privacy.isSensitive,
                    onInsert = { text, position ->
                        host.input.perform(KeyboardAction.InsertTranslation(text, position))
                    },
                    onReplaceSelection = { host.input.perform(KeyboardAction.ReplaceSelection(it)) },
                    onRestoreOriginal = { original, translated ->
                        host.input.perform(KeyboardAction.RestoreTranslation(original, translated))
                    }
                )
            }
            KeyboardPage.Products -> ProductKeyboard(
                isLandscape = isLandscape,
                canCommitImage = host.session.acceptsPictures(),
                onInsertText = { host.input.perform(KeyboardAction.KeyPress(it)) },
                onCommitImageWithFallback = host::commitProductImage
            )
            KeyboardPage.Clipboard -> {
                val clips by host.clipboard.observeRecent().collectAsState()
                ClipboardPanel(
                    items = clips,
                    isHistoryOn = host.isClipboardHistoryOn,
                    colors = colors,
                    onInsert = { item, text ->
                        host.playKeyFeedback()
                        host.input.perform(KeyboardAction.KeyPress(text))
                        host.clipboard.post { markUsed(item.id) }
                    },
                    onTogglePin = { item -> host.clipboard.post { setPinned(item.id, !item.pinned) } },
                    onDelete = { item -> host.clipboard.post { delete(item.id) } },
                    onClear = { host.clipboard.post { clear() } }
                )
            }
        }
    }
}

private fun isPadField(session: EditorSession): Boolean = when (session.fieldKind) {
    InputFieldKind.PHONE,
    InputFieldKind.INTEGER,
    InputFieldKind.DECIMAL,
    InputFieldKind.SIGNED_NUMBER,
    InputFieldKind.SIGNED_DECIMAL,
    InputFieldKind.DATE_TIME -> true
    InputFieldKind.PASSWORD -> session.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER
    else -> false
}

internal fun panelHeight(preferences: KeyboardPreferences, isLandscape: Boolean): Dp {
    val pitch = keyRowPitch(preferences.heightPreset, isLandscape)
    val hasNumberRow = preferences.numberRow && !isLandscape
    return pitch * 4 + if (hasNumberRow) numberRowPitch(preferences.heightPreset) else 0.dp
}

@Composable
private fun navigationBarHeight(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * Room for the system bar below the keys. With gesture navigation the inset is about 24 dp, but the
 * bar with the hide and switch buttons that Android draws over a keyboard is 48 dp tall.
 */
internal fun imeBottomPadding(navigationBarHeight: Dp): Dp = when {
    navigationBarHeight <= 0.dp -> 6.dp
    navigationBarHeight < IME_BAR_HEIGHT -> IME_BAR_HEIGHT
    else -> navigationBarHeight
}

/**
 * The part of [imeBottomPadding] whose touches count for the row above it: a thumb lands low on the
 * space bar. The buttons of the system lie on top and take their own touches first.
 */
internal fun keyTouchMargin(navigationBarHeight: Dp): Dp =
    if (navigationBarHeight < IME_BAR_HEIGHT) minOf(8.dp, imeBottomPadding(navigationBarHeight)) else 0.dp

private val IME_BAR_HEIGHT = 48.dp

@Preview(showSystemUi = true)
@Composable
private fun KeyboardContentPreview() {
    val context = LocalContext.current
    KeyboardContent(remember { PreviewKeyboardHost(context) })
}

@Preview(showSystemUi = true, device = "spec:width=1280dp,height=800dp,dpi=480")
@Composable
private fun KeyboardContentLandscapePreview() {
    val context = LocalContext.current
    KeyboardContent(remember { PreviewKeyboardHost(context) })
}
