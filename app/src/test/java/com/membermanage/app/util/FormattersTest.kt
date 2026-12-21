package com.membermanage.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormattersTest {

    @Test
    fun `parseYuanToCents accepts valid non-negative amounts up to 2 decimals`() {
        assertEquals(0L, Formatters.parseYuanToCents("0"))
        assertEquals(2000L, Formatters.parseYuanToCents("20"))
        assertEquals(1250L, Formatters.parseYuanToCents("12.5"))
        assertEquals(1255L, Formatters.parseYuanToCents(" 12.55 "))
    }

    @Test
    fun `parseYuanToCents rejects blank, negative, malformed, or over-precision inputs`() {
        assertNull(Formatters.parseYuanToCents(""))
        assertNull(Formatters.parseYuanToCents("   "))
        assertNull(Formatters.parseYuanToCents("abc"))
        assertNull(Formatters.parseYuanToCents("-10"))
        assertEquals(-1000L, Formatters.parseYuanToCents("-10", allowNegative = true))
        assertNull(Formatters.parseYuanToCents("10.999"))
    }
}
