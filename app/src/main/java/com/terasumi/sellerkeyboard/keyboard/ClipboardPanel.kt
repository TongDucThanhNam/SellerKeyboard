package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.clipboard.ClipboardEntityParser
import com.terasumi.sellerkeyboard.clipboard.ClipboardItem
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.seller.SellerTopicClassifier

/** Hides all but the end of phone numbers and tracking codes on screen. */
private fun ClipboardItem.displayText(): String =
    if (sensitive) "•••• " + text.takeLast(4) else text.replace('\n', ' ')

/** Offers the text that was copied a moment ago, and replies to it when it is a known question. */
@Composable
internal fun RecentClipBar(
    clip: ClipboardItem,
    colors: KeyboardColors,
    onInsert: () -> Unit,
    onFindReplies: () -> Unit,
    onDismiss: () -> Unit
) {
    val isKnownQuestion = remember(clip.id) { SellerTopicClassifier.classifyExplicitText(clip.text) != null }
    val pasteLabel = stringResource(R.string.clip_paste)
    Row(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .semantics(mergeDescendants = true) { contentDescription = pasteLabel }
                .clickable(onClick = onInsert)
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.spaceBarBackground)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Outlined.ContentPaste,
                contentDescription = null,
                tint = colors.hintColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = clip.displayText(),
                color = colors.iconColor,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isKnownQuestion) {
            ToolbarButton(
                icon = Icons.AutoMirrored.Outlined.TextSnippet,
                description = stringResource(R.string.clip_find_replies),
                colors = colors,
                modifier = Modifier.width(44.dp),
                onClick = onFindReplies
            )
        }
        ToolbarButton(
            icon = Icons.Default.Close,
            description = stringResource(R.string.clip_dismiss),
            colors = colors,
            modifier = Modifier.width(44.dp),
            onClick = onDismiss
        )
    }
}

@Composable
internal fun ClipboardPanel(
    items: List<ClipboardItem>,
    isHistoryOn: Boolean,
    colors: KeyboardColors,
    onInsert: (ClipboardItem, String) -> Unit,
    onTogglePin: (ClipboardItem) -> Unit,
    onDelete: (ClipboardItem) -> Unit,
    onClear: () -> Unit
) {
    if (!isHistoryOn || items.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(if (isHistoryOn) R.string.clipboard_empty else R.string.clipboard_off),
                color = colors.hintColor,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    val parser = remember { ClipboardEntityParser() }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(items, key = ClipboardItem::id) { item ->
            ClipboardCard(item, parser, colors, onInsert, onTogglePin, onDelete)
        }
        item(key = "clear") {
            TextButton(onClick = onClear) { Text(stringResource(R.string.clipboard_clear)) }
        }
    }
}

@Composable
private fun ClipboardCard(
    item: ClipboardItem,
    parser: ClipboardEntityParser,
    colors: KeyboardColors,
    onInsert: (ClipboardItem, String) -> Unit,
    onTogglePin: (ClipboardItem) -> Unit,
    onDelete: (ClipboardItem) -> Unit
) {
    // A message is often copied for one part of it: the phone number, the price, the link.
    val parts = remember(item.text) {
        parser.parse(item.text).map { it.value.trim() }.distinct().filter { it != item.text }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.spaceBarBackground)
            .clickable { onInsert(item, item.text) }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.displayText(),
                color = colors.iconColor,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 12.dp, top = 6.dp, bottom = 6.dp)
            )
            ToolbarButton(
                icon = if (item.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                description = stringResource(if (item.pinned) R.string.clip_unpin else R.string.clip_pin),
                colors = colors,
                modifier = Modifier.size(44.dp),
                onClick = { onTogglePin(item) }
            )
            ToolbarButton(
                icon = Icons.Outlined.Delete,
                description = stringResource(R.string.clip_delete),
                colors = colors,
                modifier = Modifier.size(44.dp),
                onClick = { onDelete(item) }
            )
        }
        if (parts.isNotEmpty() && !item.sensitive) {
            LazyRow(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(parts) { part ->
                    Text(
                        text = part,
                        color = colors.iconColor,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.keyBackground)
                            .clickable { onInsert(item, part) }
                            .height(32.dp)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
