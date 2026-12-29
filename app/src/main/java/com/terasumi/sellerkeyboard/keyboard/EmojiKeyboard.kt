package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.util.Consumer
import androidx.emoji2.emojipicker.EmojiPickerView
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.emoji.EmojiSearchIndex
import com.terasumi.sellerkeyboard.emoji.LocalRecentEmojiProvider

@Composable
fun EmojiKeyboard(
    isLandscape: Boolean,
    onEmoji: (String) -> Unit,
    modifier: Modifier = Modifier,
    remembersRecents: Boolean = true
) {
    var query by remember { mutableStateOf("") }
    var queryEditing by remember { mutableStateOf(false) }
    var pickerGeneration by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val recentProvider = remember(context, remembersRecents) {
        LocalRecentEmojiProvider(context, mayRecord = remembersRecents)
    }
    val searchResults = remember(query) { EmojiSearchIndex.search(query) }

    fun pick(emoji: String) {
        recentProvider.recordSelection(emoji)
        onEmoji(emoji)
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (queryEditing) {
            if (!isLandscape) EmojiRow(searchResults, ::pick, Modifier.height(44.dp))
            InImeTextEntry(
                label = stringResource(R.string.emoji_search),
                value = { query },
                onValueChange = { query = it },
                onDone = { queryEditing = false },
                showsNumberRow = false
            )
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InImeTextField(
                value = query,
                label = stringResource(R.string.emoji_search),
                accessibilityLabel = stringResource(R.string.emoji_search),
                onClick = { queryEditing = true },
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Search
            )
            TextButton(onClick = {
                recentProvider.clear()
                pickerGeneration += 1
            }) {
                Text(stringResource(R.string.emoji_clear_recents))
            }
        }

        if (query.isNotBlank()) {
            EmojiRow(searchResults, ::pick, Modifier.weight(1f))
        } else {
            key(pickerGeneration) {
                AndroidView(
                    factory = { context ->
                        EmojiPickerView(context).apply {
                            emojiGridColumns = if (isLandscape) 14 else 9
                            emojiGridRows = if (isLandscape) 2.5f else 3.5f
                            setRecentEmojiProvider(recentProvider)
                            setOnEmojiPickedListener(Consumer { item -> onEmoji(item.emoji) })
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

@Composable
private fun EmojiRow(emojis: List<String>, onPick: (String) -> Unit, modifier: Modifier) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(emojis, key = { it }) { emoji ->
            Text(
                text = emoji,
                fontSize = 28.sp,
                modifier = Modifier
                    .semantics { contentDescription = "$emoji emoji" }
                    .clickable { onPick(emoji) }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}
