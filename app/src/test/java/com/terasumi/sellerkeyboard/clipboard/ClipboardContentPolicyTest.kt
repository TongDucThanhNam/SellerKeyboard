package com.terasumi.sellerkeyboard.clipboard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardContentPolicyTest {
    private val policy = ClipboardContentPolicy()

    @Test
    fun orderMessages_areKept() {
        listOf(
            "Chị Lan 0901234567, 45 Nguyễn Trãi Q5, 2 áo size L 350.000đ",
            "Em chốt 2 cái, ship về 12/5 Lê Lợi, sđt 0912 345 678, ck 700000",
            "0901234567 - 0987654321",
            "STK 19034567890123 Techcombank",
            "Mã đơn SPXVN041234567890 giao 25/12/2026",
            "Đơn 1: 150.000 200.000 350.000 tổng 700.000",
            "Shop bán hotpot không ạ",
            "Cho em xin mã xác nhận đơn hàng"
        ).forEach { message -> assertTrue(message, policy.canStore(message)) }
    }

    @Test
    fun cardNumbers_areNotKept() {
        listOf(
            "4111 1111 1111 1111",
            "4111111111111111",
            "5555-5555-5555-4444",
            "thẻ của em 3782 822463 10005 nhé",
            "số thẻ: 4111 1111 1111 1111, hết hạn 12/28"
        ).forEach { message -> assertFalse(message, policy.canStore(message)) }
    }

    @Test
    fun secrets_areNotKept() {
        listOf(
            "Your OTP is 123456",
            "Mã OTP của quý khách là 998877",
            "Mật khẩu wifi: abc12345",
            "mat khau 1234",
            "Mã xác thực: 445566",
            "CVV 123"
        ).forEach { message -> assertFalse(message, policy.canStore(message)) }
    }
}
