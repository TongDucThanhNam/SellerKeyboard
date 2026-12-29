package com.terasumi.sellerkeyboard.seller

import com.terasumi.sellerkeyboard.clipboard.ClipboardEntityType
import com.terasumi.sellerkeyboard.clipboard.ParsedClipboardEntity

object TemplateVariableMapper {
    fun suggestedVariable(entity: ParsedClipboardEntity): String? = when (entity.type) {
        ClipboardEntityType.URL, ClipboardEntityType.PRODUCT_LINK -> "product_url"
        ClipboardEntityType.PRICE -> "price"
        ClipboardEntityType.ORDER_ID -> "order_id"
        ClipboardEntityType.TRACKING_CODE -> "tracking_code"
        ClipboardEntityType.DISCOUNT_CODE -> "discount_code"
        else -> null
    }

    /** What a blank stands for, whatever the seller calls it: {{giá}}, {{gia}} and {{price}} are the same. */
    fun variableOf(blank: String): String? = VARIABLES[SellerSearchNormalizer.normalize(blank.replace('_', ' '))]

    private val VARIABLES = listOf(
        "customer_name" to listOf("customer name", "customer", "ten khach", "ten khach hang", "khach"),
        "product_name" to listOf("product name", "product", "ten san pham", "san pham", "ten sp"),
        "price" to listOf("price", "gia", "gia ban"),
        "order_id" to listOf("order id", "order number", "ma don", "ma don hang"),
        "tracking_code" to listOf("tracking code", "ma van don"),
        "product_url" to listOf("product url", "product link", "link", "link san pham", "lien ket"),
        "discount_code" to listOf("discount code", "ma giam gia"),
        "shop_name" to listOf("shop name", "ten shop"),
        "shipping_date" to listOf("shipping date", "ngay giao")
    ).flatMap { (variable, names) -> names.map { it to variable } }.toMap()
}
