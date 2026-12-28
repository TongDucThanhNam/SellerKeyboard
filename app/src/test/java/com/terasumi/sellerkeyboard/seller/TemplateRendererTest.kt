package com.terasumi.sellerkeyboard.seller

import org.junit.Assert.assertEquals
import org.junit.Test

class TemplateRendererTest {
    @Test
    fun resolvedTemplate_preservesUnicodePunctuationAndLines() {
        val template = "Chào {{customer_name}},\nĐơn {{order_id}}: {{price}}."
        val result = TemplateRenderer.render(
            template,
            mapOf("customer_name" to "Hà", "order_id" to "DH-01", "price" to "125.000₫")
        )
        assertEquals(
            TemplateRenderResult.Ready("Chào Hà,\nĐơn DH-01: 125.000₫."),
            result
        )
    }

    @Test
    fun unresolvedVariables_canNeverBeCommittedAsReady() {
        assertEquals(
            TemplateRenderResult.Unresolved(setOf("tracking_code")),
            TemplateRenderer.render("Mã {{tracking_code}}", emptyMap())
        )
        assertEquals(
            TemplateRenderResult.Unresolved(setOf("gia")),
            TemplateRenderer.render("{{ten}} giá {{gia}}", mapOf("ten" to "Áo", "gia" to " "))
        )
    }

    @Test
    fun blanks_canHaveAnyNameAndKeepTheirOrder() {
        val template = "Dạ {{tên khách}} ơi, {{ten}} giá {{gia_1}} ạ. {{}} {{ }} {ten}"
        assertEquals(listOf("tên khách", "ten", "gia_1"), TemplateRenderer.variables(template).toList())
        assertEquals(
            TemplateRenderResult.Ready("Dạ Lan ơi, áo giá 350.000 ạ. {{}} {{ }} {ten}"),
            TemplateRenderer.render(template, mapOf("tên khách" to "Lan", "ten" to "áo", "gia_1" to "350.000"))
        )
    }

    @Test
    fun insertedValues_areNotReadAsBlanks() {
        assertEquals(
            TemplateRenderResult.Ready("{{b}} x"),
            TemplateRenderer.render("{{a}} {{b}}", mapOf("a" to "{{b}}", "b" to "x"))
        )
    }

    @Test
    fun adjacentPlaceholdersAndWhitespace_useEscapedBraceBoundaries() {
        val result = TemplateRenderer.render(
            "{{ customer_name }}{{order_id}}",
            mapOf("customer_name" to "Lan", "order_id" to "DH-02")
        )

        assertEquals(TemplateRenderResult.Ready("LanDH-02"), result)
    }
}
