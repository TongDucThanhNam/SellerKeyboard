package com.terasumi.sellerkeyboard.seller

import com.terasumi.sellerkeyboard.vietnamese.WordKey

enum class SellerTopic {
    CHECKOUT_PAYMENT, EDIT_CANCEL_ORDER, ORDER_STATUS_TRACKING, PRICE_DISCOUNT,
    PRODUCT_DETAILS_AVAILABILITY, RETURNS_WARRANTY, SHIPPING, STORE_INFO,
    WHOLESALE, GREETING_FOLLOW_UP
}

data class SellerTopicMatch(val topic: SellerTopic, val confidence: Double)

/**
 * What a customer message is about, from the words in it. Whole words are compared, so "giao" is
 * not "giá". Messages often come without marks ("gia bn"), which is fine, but marks that are
 * there must fit: "gia đình" is not a price.
 */
object SellerTopicClassifier {
    private val NOT_A_WORD = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    private val phrases: List<Phrase> = listOf(
        SellerTopic.CHECKOUT_PAYMENT to "thanh toán, chuyển khoản, ck, stk, số tài khoản, cod, cọc, đặt cọc, momo, " +
            "payment, pay, checkout, bank transfer",
        SellerTopic.EDIT_CANCEL_ORDER to "hủy, huỷ, hủy đơn, huỷ đơn, sửa đơn, đổi địa chỉ, sửa địa chỉ, " +
            "cancel, edit order, change order",
        SellerTopic.ORDER_STATUS_TRACKING to "mã vận đơn, vận đơn, đơn ở đâu, đơn đâu, đơn tới đâu, đơn đến đâu, " +
            "đơn đi chưa, gửi chưa, giao chưa, chưa nhận được, bao giờ nhận, bao giờ giao, khi nào nhận, " +
            "khi nào giao, kiểm tra đơn, tracking, order status",
        SellerTopic.PRICE_DISCOUNT to "giá, bao nhiêu, bn, bnh, nhiu, bao nhiu, nhiêu tiền, giảm, giảm giá, bớt, " +
            "sale, khuyến mãi, khuyến mại, price, discount, how much",
        SellerTopic.PRODUCT_DETAILS_AVAILABILITY to "còn hàng, còn không, còn k, còn ko, còn hông, còn size, còn màu, " +
            "hết hàng, size, sz, màu, mẫu, chất liệu, chất vải, available, in stock",
        SellerTopic.RETURNS_WARRANTY to "đổi trả, trả hàng, đổi hàng, đổi size, bảo hành, bị lỗi, bị rách, bị hỏng, " +
            "hoàn tiền, return, refund, warranty",
        SellerTopic.SHIPPING to "ship, phí ship, giao hàng, giao nhanh, vận chuyển, freeship, shipping, delivery",
        SellerTopic.STORE_INFO to "địa chỉ shop, shop ở đâu, cửa hàng, giờ mở cửa, mở cửa, chi nhánh, store, " +
            "opening hours",
        SellerTopic.WHOLESALE to "sỉ, giá sỉ, lấy sỉ, bỏ sỉ, mua buôn, số lượng lớn, wholesale",
        SellerTopic.GREETING_FOLLOW_UP to "xin chào, hello, cảm ơn, cám ơn, thank you, follow up"
    ).flatMap { (topic, list) -> list.split(',').map { Phrase(topic, keysOf(it)) } }

    /** Everyday phrases that contain a topic word but are not about it. */
    private val unrelated: List<List<WordKey>> =
        listOf("đánh giá", "gia đình", "chuyên gia", "tham gia", "quốc gia", "ship đồ ăn").map(::keysOf)

    fun classifyExplicitText(text: String): SellerTopicMatch? {
        val words = keysOf(text)
        val ignored = BooleanArray(words.size)
        unrelated.forEach { phrase ->
            words.positionsOf(phrase).forEach { start -> phrase.indices.forEach { ignored[start + it] = true } }
        }
        // A longer phrase says more than a single word: "phí ship bao nhiêu" is about shipping.
        val scores = phrases
            .filter { phrase ->
                words.positionsOf(phrase.words).any { start -> phrase.words.indices.none { ignored[start + it] } }
            }
            .groupBy(Phrase::topic) { it.words.size }
            .mapValues { (_, sizes) -> sizes.sum() }
        val best = scores.maxByOrNull { it.value } ?: return null
        return SellerTopicMatch(best.key, (0.55 + best.value * 0.1).coerceAtMost(0.95))
    }

    /** Puts the replies about the same thing as [message] first and keeps the order otherwise. */
    fun answersFirst(templates: List<SellerReplyTemplate>, message: String): List<SellerReplyTemplate> {
        val topic = classifyExplicitText(message)?.topic ?: return templates
        return templates.sortedByDescending { topicOf(it) == topic }
    }

    private fun topicOf(template: SellerReplyTemplate): SellerTopic? {
        val label = (listOf(template.title, template.category) + template.tags).joinToString(" . ")
        return (classifyExplicitText(label) ?: classifyExplicitText(template.body))?.topic
    }

    private class Phrase(val topic: SellerTopic, val words: List<WordKey>)

    private fun keysOf(text: String): List<WordKey> =
        text.split(NOT_A_WORD).filter(String::isNotEmpty).map(WordKey::of)

    private fun List<WordKey>.positionsOf(phrase: List<WordKey>): List<Int> =
        (0..size - phrase.size).filter { start ->
            phrase.indices.all { this[start + it].isTypedFormOf(phrase[it]) }
        }

    private fun WordKey.isTypedFormOf(word: WordKey): Boolean =
        letters.length == word.letters.length && isPrefixOf(word)
}
