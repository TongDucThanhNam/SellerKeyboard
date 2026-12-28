package com.terasumi.sellerkeyboard.seller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VndPriceTest {
    @Test
    fun pricesAsSellersWriteThem() {
        mapOf(
            "350000" to 350_000, "350.000" to 350_000, "350,000đ" to 350_000, "350.000 VNĐ" to 350_000,
            "1.250.000₫" to 1_250_000, "350k" to 350_000, "350 K" to 350_000, "99 nghìn" to 99_000,
            "1tr2" to 1_200_000, "1tr250" to 1_250_000, "1,5 triệu" to 1_500_000, "2 triệu đồng" to 2_000_000,
            "0" to 0
        ).forEach { (text, expected) ->
            assertEquals(text, expected.toBigDecimal(), VndPrice.parse(text))
        }
    }

    @Test
    fun otherText_isNoPrice() {
        listOf("", "đ", "abc", "350.00", "1.2345", "12a", "-5", "1,5tr2", "liên hệ").forEach { text ->
            assertNull(text, VndPrice.parse(text))
        }
    }
}
