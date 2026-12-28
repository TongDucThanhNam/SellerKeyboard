package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.seller.ProductImageSourceIssue
import com.terasumi.sellerkeyboard.seller.ProductReply
import com.terasumi.sellerkeyboard.seller.ProductReplyComposer
import com.terasumi.sellerkeyboard.seller.SellerSearchNormalizer
import com.terasumi.sellerkeyboard.seller.SharedPreferencesProductReplyStore

@Composable
fun ProductKeyboard(
    isLandscape: Boolean,
    canCommitImage: Boolean,
    onInsertText: (String) -> Unit,
    onCommitImageWithFallback: (imageUrl: String, fallbackText: String) -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { SharedPreferencesProductReplyStore(context) }
    val products = remember { store.list() }
    var query by remember { mutableStateOf("") }
    var queryEditing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ProductReply?>(null) }
    val visible = remember(products, query) {
        val needle = SellerSearchNormalizer.normalize(query)
        products.filter { needle.isEmpty() || needle in SellerSearchNormalizer.normalize(it.name) }
    }

    val product = selected
    if (product != null) {
        val draft = ProductReplyComposer.compose(product, System.currentTimeMillis())
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(product.name, fontWeight = FontWeight.SemiBold)
            if (draft?.isStale == true) Text(stringResource(R.string.products_stale))
            when (draft?.imageSourceIssue) {
                ProductImageSourceIssue.AUTHORIZATION_REQUIRED ->
                    Text(stringResource(R.string.products_image_unauthorized))
                ProductImageSourceIssue.HTTPS_REQUIRED,
                ProductImageSourceIssue.HOST_REQUIRED,
                ProductImageSourceIssue.EMBEDDED_CREDENTIALS_NOT_ALLOWED ->
                    Text(stringResource(R.string.products_image_not_https))
                null -> Unit
            }
            Text(draft?.textFallback.orEmpty(), maxLines = 6, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { selected = null }) { Text(stringResource(R.string.panel_back)) }
                Button(
                    enabled = draft != null,
                    onClick = { draft?.let { onInsertText(it.textFallback) } }
                ) { Text(stringResource(R.string.products_insert_text)) }
                if (draft?.imageUrl != null && canCommitImage) {
                    Button(
                        onClick = {
                            onCommitImageWithFallback(draft.imageUrl, draft.textFallback)
                        }
                    ) { Text(stringResource(R.string.products_insert_image)) }
                } else if (draft?.imageUrl != null) {
                    Text(stringResource(R.string.products_text_only))
                }
            }
        }
        return
    }

    if (queryEditing) {
        InImeTextEntry(
            label = stringResource(R.string.products_search),
            value = { query },
            onValueChange = { query = it },
            onDone = { queryEditing = false }
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        InImeTextField(
            value = query,
            label = stringResource(R.string.products_search),
            accessibilityLabel = stringResource(R.string.products_search),
            onClick = { queryEditing = true },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Default.Search
        )
        if (visible.isEmpty()) Text(stringResource(R.string.products_empty))
        LazyColumn {
            items(visible, key = ProductReply::id) { item ->
                Text(
                    text = item.name,
                    modifier = Modifier.fillMaxWidth().clickable { selected = item }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
