package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.voice.VoiceTypingError
import com.terasumi.sellerkeyboard.voice.VoiceTypingState

@Composable
fun VoiceReviewBar(
    state: VoiceTypingState,
    myColor: KeyboardColors,
    onInsert: (String) -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDiscard: () -> Unit
) {
    val status = state.accessibleStatus()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(KEYBOARD_STRIP_HEIGHT)
            .padding(horizontal = 6.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                stateDescription = status
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (state is VoiceTypingState.Processing) {
            CircularProgressIndicator(modifier = Modifier.height(24.dp))
        }
        Text(
            text = status,
            color = myColor.iconColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        when (state) {
            VoiceTypingState.Idle -> Unit
            VoiceTypingState.RequestingPermission -> {
                TextButton(onClick = onDiscard) { Text(stringResource(R.string.panel_close)) }
            }
            is VoiceTypingState.Listening,
            is VoiceTypingState.Processing -> {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            }
            is VoiceTypingState.Result -> {
                TextButton(onClick = { onInsert(state.transcript) }) { Text(stringResource(R.string.panel_insert)) }
                TextButton(onClick = onDiscard) { Text(stringResource(R.string.panel_discard)) }
            }
            is VoiceTypingState.Error -> {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.panel_retry)) }
                TextButton(onClick = onDiscard) { Text(stringResource(R.string.panel_close)) }
            }
        }
    }
}

/** The words first: the strip has one line, and they are what the user is checking. */
@Composable
private fun VoiceTypingState.accessibleStatus(): String = when (this) {
    VoiceTypingState.Idle -> stringResource(R.string.voice_idle)
    VoiceTypingState.RequestingPermission -> stringResource(R.string.voice_permission)
    is VoiceTypingState.Listening -> partialTranscript?.takeIf(String::isNotBlank) ?: stringResource(
        if (usingOnDevice) R.string.voice_listening_device else R.string.voice_listening_provider
    )
    is VoiceTypingState.Processing -> stringResource(
        if (usingOnDevice) R.string.voice_processing_device else R.string.voice_processing_provider
    )
    is VoiceTypingState.Result -> transcript
    is VoiceTypingState.Error -> stringResource(
        when (error) {
            VoiceTypingError.Disabled -> R.string.voice_error_disabled
            VoiceTypingError.DisabledForField -> R.string.voice_error_field
            VoiceTypingError.PermissionDenied -> R.string.voice_error_permission
            VoiceTypingError.NoRecognitionService -> R.string.voice_error_no_service
            VoiceTypingError.Busy -> R.string.voice_error_busy
            VoiceTypingError.NoMatch -> R.string.voice_error_no_match
            VoiceTypingError.Network -> R.string.voice_error_network
            VoiceTypingError.Client -> R.string.voice_error_client
            VoiceTypingError.Unknown -> R.string.voice_error_unknown
        }
    )
}
