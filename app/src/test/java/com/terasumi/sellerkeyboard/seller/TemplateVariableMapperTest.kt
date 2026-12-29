package com.terasumi.sellerkeyboard.seller

import com.terasumi.sellerkeyboard.clipboard.ClipboardEntityType
import com.terasumi.sellerkeyboard.clipboard.ParsedClipboardEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TemplateVariableMapperTest {
    @Test
    fun commercialFragments_mapOnlyToExplicitCompatibleVariables() {
        fun entity(type: ClipboardEntityType) = ParsedClipboardEntity(type, "x", 0, 1)
        assertEquals("order_id", TemplateVariableMapper.suggestedVariable(entity(ClipboardEntityType.ORDER_ID)))
        assertEquals("tracking_code", TemplateVariableMapper.suggestedVariable(entity(ClipboardEntityType.TRACKING_CODE)))
        assertEquals("price", TemplateVariableMapper.suggestedVariable(entity(ClipboardEntityType.PRICE)))
        assertEquals("product_url", TemplateVariableMapper.suggestedVariable(entity(ClipboardEntityType.PRODUCT_LINK)))
        assertNull(TemplateVariableMapper.suggestedVariable(entity(ClipboardEntityType.PHONE)))
    }

    @Test
    fun blanks_areUnderstoodInEitherLanguage() {
        listOf("price", "giá", "gia", "Giá").forEach {
            assertEquals(it, "price", TemplateVariableMapper.variableOf(it))
        }
        assertEquals("order_id", TemplateVariableMapper.variableOf("mã đơn"))
        assertEquals("tracking_code", TemplateVariableMapper.variableOf("tracking_code"))
        assertEquals("tracking_code", TemplateVariableMapper.variableOf("mã vận đơn"))
        assertNull(TemplateVariableMapper.variableOf("màu"))
    }
}
