package com.esmohamed609.personalfinance.core.model.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class MoneyTest {

    @Test
    fun `parses whole and decimal amounts into minor units`() {
        assertEquals(125_050L, Money.parse("1250.50", "EGP"))
        assertEquals(125_050L, Money.parse("1,250.5", "EGP"))
        assertEquals(2_000L, Money.parse("20", "USD"))
        assertEquals(-2_000L, Money.parse("-20", "USD"))
        assertEquals(50L, Money.parse(".5", "USD"))
    }

    @Test
    fun `blank input is zero`() {
        assertEquals(0L, Money.parse("  ", "EGP"))
    }

    @Test
    fun `respects the currency's decimal places`() {
        assertEquals(1_234L, Money.parse("1.234", "KWD"))
        assertNull(Money.parse("1.234", "EGP"))
        assertEquals(100L, Money.parse("1.000", "EGP"))
    }

    @Test
    fun `rejects text that is not a number or is too large`() {
        assertNull(Money.parse("abc", "EGP"))
        assertNull(Money.parse("1.2.3", "EGP"))
        assertNull(Money.parse("-", "EGP"))
        assertNull(Money.parse("1-2", "EGP"))
        assertNull(Money.parse("1000000000000", "EGP"))
    }

    @Test
    fun `round trips through the input format`() {
        assertEquals("1250.50", Money.toInput(125_050, "EGP"))
        assertEquals("", Money.toInput(0, "EGP"))
        assertEquals(125_050L, Money.parse(Money.toInput(125_050, "EGP"), "EGP"))
    }

    @Test
    fun `formats with currency and grouping`() {
        assertEquals("$1,250.50", Money.format(125_050, "USD", Locale.US))
        assertEquals("-$5.00", Money.format(-500, "USD", Locale.US))
    }
}
