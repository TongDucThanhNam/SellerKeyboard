package com.terasumi.sellerkeyboard.seller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SellerTopicClassifierTest {
    @Test
    fun explicitTextMapsToTrustedTopic_orReturnsNoSpeculation() {
        assertEquals(
            SellerTopic.ORDER_STATUS_TRACKING,
            SellerTopicClassifier.classifyExplicitText("Cho mình xin mã vận đơn")?.topic
        )
        assertEquals(
            SellerTopic.PRICE_DISCOUNT,
            SellerTopicClassifier.classifyExplicitText("Sản phẩm này có giảm giá không?")?.topic
        )
        assertNull(SellerTopicClassifier.classifyExplicitText("Nội dung không rõ ràng"))
    }

    @Test
    fun messagesAsCustomersWriteThem_getTheRightTopic() {
        val expected = mapOf(
            "gia bn shop" to SellerTopic.PRICE_DISCOUNT,
            "Áo này bao nhiêu tiền ạ" to SellerTopic.PRICE_DISCOUNT,
            "ao nay con k" to SellerTopic.PRODUCT_DETAILS_AVAILABILITY,
            "còn size L màu đen không shop" to SellerTopic.PRODUCT_DETAILS_AVAILABILITY,
            "phí ship về Đà Nẵng bao nhiêu" to SellerTopic.SHIPPING,
            "shop có giao hàng tận nơi không" to SellerTopic.SHIPPING,
            "bao giờ giao vậy shop" to SellerTopic.ORDER_STATUS_TRACKING,
            "Đơn của em gửi chưa ạ" to SellerTopic.ORDER_STATUS_TRACKING,
            "cho e xin stk" to SellerTopic.CHECKOUT_PAYMENT,
            "huỷ đơn giúp mình nhé" to SellerTopic.EDIT_CANCEL_ORDER,
            "áo bị rách, đổi trả sao shop" to SellerTopic.RETURNS_WARRANTY,
            "lấy sỉ giá sao shop" to SellerTopic.WHOLESALE,
            "shop ở đâu vậy" to SellerTopic.STORE_INFO,
            "How much is this?" to SellerTopic.PRICE_DISCOUNT
        )
        expected.forEach { (message, topic) ->
            assertEquals(message, topic, SellerTopicClassifier.classifyExplicitText(message)?.topic)
        }
    }

    @Test
    fun wordsThatOnlyContainATopicWord_areNotThatTopic() {
        listOf(
            "Giao diện đẹp quá", "Gia đình mình khoẻ", "đánh giá 5 sao nhé", "bác sĩ dặn vậy",
            "relationship", "Chị ghé chơi nha", "Ok em"
        ).forEach { message ->
            assertNull(message, SellerTopicClassifier.classifyExplicitText(message))
        }
    }

    @Test
    fun repliesAboutTheSameTopic_comeFirstInTheirUsualOrder() {
        fun template(id: String, title: String, body: String = "...") = SellerReplyTemplate(id, title, body)
        val templates = listOf(
            template("1", "Chào khách"),
            template("2", "Phí ship nội thành"),
            template("3", "Bảng giá"),
            template("4", "Trả lời nhanh", body = "Dạ shop giao hàng toàn quốc ạ")
        )
        assertEquals(
            listOf("2", "4", "1", "3"),
            SellerTopicClassifier.answersFirst(templates, "ship về Huế nhiu ạ, phí ship sao").map { it.id }
        )
        assertEquals(templates, SellerTopicClassifier.answersFirst(templates, "ok"))
    }
}
