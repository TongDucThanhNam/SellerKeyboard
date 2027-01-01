package com.terasumi.sellerkeyboard.keyboard

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.autofill.EditorCompletionState
import com.terasumi.sellerkeyboard.autofill.InlineAutofillState
import com.terasumi.sellerkeyboard.clipboard.ClipboardItem
import com.terasumi.sellerkeyboard.ime.ContextStripArbitrator
import com.terasumi.sellerkeyboard.ime.ContextStripAvailability
import com.terasumi.sellerkeyboard.ime.ContextStripSource
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.seller.SellerShortcutState
import com.terasumi.sellerkeyboard.seller.TemplateRenderer
import com.terasumi.sellerkeyboard.suggestion.CandidateState
import com.terasumi.sellerkeyboard.voice.VoiceTypingState
import kotlinx.coroutines.flow.StateFlow

internal val KEYBOARD_STRIP_HEIGHT = ContextStripArbitrator.STABLE_HEIGHT_DP.dp

/** How long a copied text stays offered above the keys. */
internal const val RECENT_CLIP_MILLIS = 3 * 60 * 1_000L

/**
 * The one row above the keys. It shows whatever helps right now, and the tools otherwise; the
 * leading button switches between the two.
 */
@Composable
internal fun KeyboardStrip(
    host: KeyboardHost,
    onFindReplies: (message: String) -> Unit,
    onFillReply: (ReplyToFill) -> Unit,
    colors: KeyboardColors,
    isLandscape: Boolean,
    page: KeyboardPage,
    toolbar: @Composable (onShowSuggestions: (() -> Unit)?) -> Unit,
    voiceActions: VoiceActions
) {
    val session = host.session
    val autofill by collect(host.autofill?.state, InlineAutofillState<View>())
    val completions by collect(host.completions?.state, EditorCompletionState())
    val voice by collect(host.voice?.state, VoiceTypingState.Idle)
    val shortcuts by collect(host.shortcuts?.state, SellerShortcutState())
    val candidates by collect(host.candidates?.state, CandidateState())
    val clips by host.clipboard.observeRecent().collectAsState()
    var dismissedClipId by remember { mutableStateOf<Long?>(null) }
    val recentClip = remember(clips, session.id, dismissedClipId) {
        recentClip(clips, System.currentTimeMillis())?.takeIf { it.id != dismissedClipId }
    }
    val hasCandidates = candidates.sessionId == session.id && candidates.candidates.isNotEmpty()

    val source = if (page != KeyboardPage.Keyboard) {
        ContextStripSource.NONE
    } else {
        ContextStripArbitrator.select(
            privacy = session.privacy,
            availability = ContextStripAvailability(
                hasInlineAutofill = host.isAutofillOn && autofill.hasSuggestions,
                hasEditorCompletions = completions.sessionId == session.id && completions.items.isNotEmpty(),
                hasExplicitVoice = voice !is VoiceTypingState.Idle,
                hasExplicitSellerWorkflow = shortcuts.sessionId == session.id &&
                    shortcuts.templates.isNotEmpty(),
                hasTextCandidates = hasCandidates,
                hasClipboardSuggestion = host.isClipboardHistoryOn && recentClip != null
            )
        )
    }
    LaunchedEffect(session.id, source) { host.reportStripSource(source) }

    // Typing closes the tools. Suggestions that arrive late, for what was typed before, do not.
    var toolsOpenedAt by remember(session.id) { mutableStateOf<Int?>(null) }
    val showsTools = toolsOpenedAt?.let { it == host.input.editCount } == true
    LaunchedEffect(source, showsTools) {
        val canWait = source == ContextStripSource.TEXT_CANDIDATE || source == ContextStripSource.CLIPBOARD
        if (!canWait || !showsTools) toolsOpenedAt = null
    }

    Box(modifier = Modifier.fillMaxWidth().height(KEYBOARD_STRIP_HEIGHT)) {
        if (source == ContextStripSource.NONE || showsTools) {
            val showSuggestions = { toolsOpenedAt = null }
            toolbar(showSuggestions.takeIf { source != ContextStripSource.NONE })
            return@Box
        }
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarButton(
                icon = Icons.Outlined.GridView,
                description = stringResource(R.string.show_tools),
                colors = colors,
                modifier = Modifier.width(44.dp),
                onClick = { toolsOpenedAt = host.input.editCount }
            )
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (source) {
                    ContextStripSource.INLINE_AUTOFILL -> InlineAutofillBar(
                        suggestions = autofill.suggestions,
                        myColor = colors,
                        isLandscape = isLandscape
                    )
                    ContextStripSource.EDITOR_COMPLETION -> EditorCompletionBar(
                        items = completions.items,
                        myColor = colors,
                        isLandscape = isLandscape,
                        onCompletion = { item ->
                            host.playKeyFeedback()
                            host.commitCompletion(item)
                        }
                    )
                    ContextStripSource.EXPLICIT_VOICE -> VoiceReviewBar(
                        state = voice,
                        myColor = colors,
                        onInsert = voiceActions.onInsert,
                        onRetry = voiceActions.onRetry,
                        onCancel = voiceActions.onCancel,
                        onDiscard = voiceActions.onDiscard
                    )
                    ContextStripSource.EXPLICIT_SELLER_WORKFLOW -> SellerShortcutBar(
                        templates = shortcuts.templates,
                        myColor = colors,
                        isLandscape = isLandscape,
                        onTemplate = { template ->
                            host.playKeyFeedback()
                            if (TemplateRenderer.variables(template.body).isEmpty()) {
                                host.input.perform(
                                    KeyboardAction.InsertTemplate(
                                        text = template.body,
                                        replacesShortcut = true
                                    )
                                )
                            } else {
                                onFillReply(ReplyToFill(template, replacesShortcut = true))
                            }
                        }
                    )
                    ContextStripSource.TEXT_CANDIDATE -> CandidateBar(
                        candidates = candidates.candidates,
                        myColor = colors,
                        isLandscape = isLandscape,
                        onDisplayed = {
                            candidates.displayTraceCookie?.let { host.candidates?.markCandidatesDisplayed(it) }
                        },
                        onCandidate = { candidate ->
                            host.playKeyFeedback()
                            host.input.perform(
                                KeyboardAction.AcceptCandidate(
                                    text = candidate.text,
                                    completesWord = candidate.replaceBeforeUtf16 > 0
                                )
                            )
                        }
                    )
                    ContextStripSource.CLIPBOARD -> recentClip?.let { clip ->
                        RecentClipBar(
                            clip = clip,
                            colors = colors,
                            onInsert = {
                                host.playKeyFeedback()
                                host.input.perform(KeyboardAction.KeyPress(clip.text))
                                dismissedClipId = clip.id
                                host.clipboard.post { markUsed(clip.id) }
                            },
                            onFindReplies = {
                                host.playKeyFeedback()
                                onFindReplies(clip.text)
                            },
                            onDismiss = { dismissedClipId = clip.id }
                        )
                    }
                    ContextStripSource.EXPLICIT_SOURCE_SELLER_TOPIC,
                    ContextStripSource.NONE -> Unit
                }
            }
        }
    }
}

internal class VoiceActions(
    val onInsert: (String) -> Unit,
    val onRetry: () -> Unit,
    val onCancel: () -> Unit,
    val onDiscard: () -> Unit
)

internal fun recentClip(clips: List<ClipboardItem>, nowMillis: Long): ClipboardItem? = clips
    .maxByOrNull(ClipboardItem::createdAtMillis)
    ?.takeIf { nowMillis - it.createdAtMillis in 0..RECENT_CLIP_MILLIS }

@Composable
private fun <T> collect(flow: StateFlow<T>?, fallback: T): State<T> =
    flow?.collectAsState() ?: remember { mutableStateOf(fallback) }
