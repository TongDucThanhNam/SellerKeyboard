package com.terasumi.sellerkeyboard.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.seller.ProductImageSourceIssue
import com.terasumi.sellerkeyboard.seller.ProductImageSourcePolicy
import com.terasumi.sellerkeyboard.seller.ProductReply
import com.terasumi.sellerkeyboard.seller.PromotionBlock
import com.terasumi.sellerkeyboard.seller.SellerCalculatorEngine
import com.terasumi.sellerkeyboard.seller.SharedPreferencesProductReplyStore
import com.terasumi.sellerkeyboard.seller.VndPrice
import java.util.UUID

/** What the seller typed. It only becomes a product when every field makes sense. */
private data class ProductForm(
    val id: String,
    val isNew: Boolean,
    val name: String = "",
    val price: String = "",
    val description: String = "",
    val url: String = "",
    val imageUrl: String = "",
    val mayShareImage: Boolean = false,
    val promotionCode: String = "",
    val promotionValidity: String = "",
    val promotionTerms: String = ""
) {
    private val image get() = ProductImageSourcePolicy.evaluate(imageUrl, mayShareImage)
    val imageIssue get() = image.issue

    /** The whole amount, when it is written in another way: 350k is 350.000₫. */
    val priceReading get() = VndPrice.parse(price)?.let(SellerCalculatorEngine::formatVnd)
        ?.takeIf { it.trimEnd('₫', ' ') != price.trim() }
    val isPriceUnreadable get() = price.isNotBlank() && VndPrice.parse(price) == null

    fun toProduct(nowMillis: Long): ProductReply? {
        val amount = VndPrice.parse(price)
        if (name.isBlank() || amount == null || imageIssue != null) return null
        return ProductReply(
            id = id,
            name = name.trim(),
            description = description.trim(),
            price = amount,
            productUrl = url.trim().ifEmpty { null },
            imageUrl = image.normalizedUrl,
            imageSourceAuthorized = image.normalizedUrl != null,
            promotion = promotionCode.trim().ifEmpty { null }?.let { code ->
                PromotionBlock(code, promotionValidity.trim(), promotionTerms.trim())
            },
            updatedAtMillis = nowMillis
        )
    }

    companion object {
        fun empty() = ProductForm(id = UUID.randomUUID().toString(), isNew = true)

        fun of(product: ProductReply) = ProductForm(
            id = product.id,
            isNew = false,
            name = product.name,
            price = product.price?.let(SellerCalculatorEngine::formatVnd)?.removeSuffix("₫")?.trim().orEmpty(),
            description = product.description,
            url = product.productUrl.orEmpty(),
            imageUrl = product.imageUrl.orEmpty(),
            mayShareImage = product.imageSourceAuthorized,
            promotionCode = product.promotion?.discountCode.orEmpty(),
            promotionValidity = product.promotion?.validityNote.orEmpty(),
            promotionTerms = product.promotion?.terms.orEmpty()
        )
    }
}

@Composable
fun ProductsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { SharedPreferencesProductReplyStore(context) }
    var products by remember { mutableStateOf(store.list()) }
    var form by remember { mutableStateOf<ProductForm?>(null) }
    var deleting by remember { mutableStateOf<ProductReply?>(null) }

    deleting?.let { product ->
        ConfirmDialog(
            title = stringResource(R.string.product_delete_title),
            message = product.name,
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                store.delete(product.id)
                products = store.list()
            },
            onDismiss = { deleting = null }
        )
    }

    val listState = rememberLazyListState()
    FormSwitch(form) { editing ->
        if (editing != null) {
            ProductFormScreen(
                original = editing,
                onLeave = { form = null },
                onSave = { product ->
                    store.save(product)
                    products = store.list()
                    form = null
                }
            )
            return@FormSwitch
        }
        AppScreen(
            title = stringResource(R.string.products),
            onBack = onBack,
            listState = listState,
            floatingActionButton = {
                AddButton(label = stringResource(R.string.product_add), onClick = { form = ProductForm.empty() })
            }
        ) {
            if (products.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.Sell,
                        title = stringResource(R.string.product_empty_title),
                        message = stringResource(R.string.product_empty_message)
                    )
                }
            }
            items(products, key = ProductReply::id) { product ->
                ProductRow(
                    product = product,
                    onEdit = { form = ProductForm.of(product) },
                    onDelete = { deleting = product }
                )
            }
        }
    }
}

@Composable
private fun ProductFormScreen(original: ProductForm, onLeave: () -> Unit, onSave: (ProductReply) -> Unit) {
    var form by remember { mutableStateOf(original) }
    val leave = rememberFormExit(hasChanges = form != original, onLeave = onLeave)
    BackHandler(onBack = leave)
    AppScreen(
        title = stringResource(if (original.isNew) R.string.product_add else R.string.product_edit),
        onBack = leave,
        actions = {
            SaveAction(isEnabled = form.toProduct(0) != null) {
                form.toProduct(System.currentTimeMillis())?.let(onSave)
            }
        }
    ) { productForm(form, onChange = { form = it }) }
}

@Composable
private fun ProductRow(product: ProductReply, onEdit: () -> Unit, onDelete: () -> Unit) {
    Group {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.product_edit), onClick = onEdit)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(product.name, style = MaterialTheme.typography.titleMedium)
                product.price?.let {
                    Text(
                        SellerCalculatorEngine.formatVnd(it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (product.description.isNotBlank()) {
                    Text(
                        product.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, stringResource(R.string.delete_named, product.name))
            }
        }
    }
}

private fun LazyListScope.productForm(form: ProductForm, onChange: (ProductForm) -> Unit) {
    item("details") {
        Group {
            FormField(
                label = stringResource(R.string.product_name),
                value = form.name,
                onChange = { onChange(form.copy(name = it)) },
                textStyle = MaterialTheme.typography.titleLarge
            )
            FieldDivider()
            FormField(
                label = stringResource(R.string.product_price),
                value = form.price,
                onChange = { onChange(form.copy(price = it)) },
                placeholder = "350.000",
                help = form.priceReading,
                error = if (form.isPriceUnreadable) stringResource(R.string.product_price_error) else null
            )
            FieldDivider()
            FormField(
                label = stringResource(R.string.product_description),
                value = form.description,
                onChange = { onChange(form.copy(description = it)) },
                minLines = 3
            )
        }
    }
    item("links") {
        Group {
            FormField(
                label = stringResource(R.string.product_url),
                value = form.url,
                onChange = { onChange(form.copy(url = it)) },
                placeholder = "https://"
            )
            FieldDivider()
            FormField(
                label = stringResource(R.string.product_image_url),
                value = form.imageUrl,
                onChange = {
                    onChange(form.copy(imageUrl = it, mayShareImage = form.mayShareImage && it.isNotBlank()))
                },
                placeholder = "https://",
                error = form.imageIssue?.let { imageError(it) }
            )
            AnimatedVisibility(form.imageUrl.isNotBlank()) {
                SwitchRow(
                    title = stringResource(R.string.product_image_rights),
                    isOn = form.mayShareImage,
                    onChange = { onChange(form.copy(mayShareImage = it)) }
                )
            }
        }
    }
    item("promotion") {
        Group {
            FormField(
                label = stringResource(R.string.product_promotion_code),
                value = form.promotionCode,
                onChange = { onChange(form.copy(promotionCode = it)) }
            )
            AnimatedVisibility(form.promotionCode.isNotBlank()) {
                Column {
                    FieldDivider()
                    FormField(
                        label = stringResource(R.string.product_promotion_validity),
                        value = form.promotionValidity,
                        onChange = { onChange(form.copy(promotionValidity = it)) }
                    )
                    FieldDivider()
                    FormField(
                        label = stringResource(R.string.product_promotion_terms),
                        value = form.promotionTerms,
                        onChange = { onChange(form.copy(promotionTerms = it)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun imageError(issue: ProductImageSourceIssue): String? = when (issue) {
    ProductImageSourceIssue.HTTPS_REQUIRED -> stringResource(R.string.product_image_error_https)
    ProductImageSourceIssue.HOST_REQUIRED -> stringResource(R.string.product_image_error_host)
    ProductImageSourceIssue.EMBEDDED_CREDENTIALS_NOT_ALLOWED ->
        stringResource(R.string.product_image_error_credentials)
    // The switch below the field asks for this.
    ProductImageSourceIssue.AUTHORIZATION_REQUIRED -> null
}
