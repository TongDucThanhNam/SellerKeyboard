package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate

@Composable
fun SellerShortcutBar(
    templates: List<SellerReplyTemplate>,
    myColor: KeyboardColors,
    isLandscape: Boolean,
    onTemplate: (SellerReplyTemplate) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(KEYBOARD_STRIP_HEIGHT),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(templates, key = SellerReplyTemplate::id) { template ->
                Text(
                    text = "${template.shortcut} · ${template.title}",
                    color = myColor.iconColor,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(myColor.spaceBarBackground)
                        .clickable { onTemplate(template) }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }
        }
    }
}
