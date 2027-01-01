package com.terasumi.sellerkeyboard.seller

import android.content.Context
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

interface ProductReplyStore {
    fun list(): List<ProductReply>
    fun save(product: ProductReply)
    fun delete(id: String)
}

class SharedPreferencesProductReplyStore(context: Context) : ProductReplyStore {
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedProducts: Pair<String?, List<ProductReply>>? = null

    override fun list(): List<ProductReply> {
        val raw = preferences.getString(KEY_PRODUCTS, null)
        val cached = cachedProducts
        if (cached != null && (cached.first === raw || cached.first == raw)) {
            return cached.second
        }
        val decoded = ProductReplyPersistenceCodec.decode(raw)
        cachedProducts = raw to decoded
        return decoded
    }

    override fun save(product: ProductReply) {
        require(product.id.isNotBlank() && product.name.isNotBlank())
        val imageDecision = ProductImageSourcePolicy.evaluate(
            product.imageUrl,
            product.imageSourceAuthorized
        )
        require(imageDecision.issue == null) {
            "Product image source must be authorized and use an HTTPS URL"
        }
        val normalizedProduct = product.copy(
            imageUrl = imageDecision.normalizedUrl,
            imageSourceAuthorized = imageDecision.normalizedUrl != null
        )
        val updated = list().filterNot { it.id == product.id } + normalizedProduct
        val json = ProductReplyPersistenceCodec.encode(updated)
        preferences.edit { putString(KEY_PRODUCTS, json) }
        cachedProducts = json to updated
    }

    override fun delete(id: String) {
        val updated = list().filterNot { it.id == id }
        val json = ProductReplyPersistenceCodec.encode(updated)
        preferences.edit { putString(KEY_PRODUCTS, json) }
        cachedProducts = json to updated
    }

    companion object {
        private const val PREFS_NAME = "product_replies"
        private const val KEY_PRODUCTS = "products"
    }
}

internal object ProductReplyPersistenceCodec {
    private val gson = Gson()
    private val storedListType = object : TypeToken<List<StoredProductReply>>() {}.type

    fun decode(json: String?): List<ProductReply> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val stored = gson.fromJson<List<StoredProductReply>>(json, storedListType).orEmpty()
            stored.mapNotNull(StoredProductReply::toProductReply)
        }.getOrDefault(emptyList())
    }

    fun encode(products: List<ProductReply>): String = gson.toJson(products)
}

private data class StoredProductReply(
    val id: String?,
    val name: String?,
    val description: String?,
    val price: java.math.BigDecimal?,
    val productUrl: String?,
    val imageUrl: String?,
    val imageSourceAuthorized: Boolean?,
    val promotion: StoredPromotionBlock?,
    val updatedAtMillis: Long?
) {
    fun toProductReply(): ProductReply? {
        val requiredId = id ?: return null
        val requiredName = name ?: return null
        return ProductReply(
            id = requiredId,
            name = requiredName,
            description = description.orEmpty(),
            price = price,
            productUrl = productUrl,
            imageUrl = imageUrl,
            imageSourceAuthorized = imageSourceAuthorized ?: false,
            promotion = promotion?.toPromotionBlock(),
            updatedAtMillis = updatedAtMillis ?: 0L
        )
    }
}

private data class StoredPromotionBlock(
    val discountCode: String?,
    val validityNote: String?,
    val terms: String?
) {
    fun toPromotionBlock(): PromotionBlock = PromotionBlock(
        discountCode = discountCode.orEmpty(),
        validityNote = validityNote.orEmpty(),
        terms = terms.orEmpty()
    )
}
