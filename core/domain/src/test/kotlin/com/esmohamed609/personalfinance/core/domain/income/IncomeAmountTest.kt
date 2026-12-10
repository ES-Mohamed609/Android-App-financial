package com.esmohamed609.personalfinance.core.domain.income

import org.junit.Assert.assertEquals
import org.junit.Test

class IncomeAmountTest {

    private fun valid(text: String, currency: String = "EGP") =
        (IncomeAmount.parse(text, currency) as AmountParseResult.Valid).minorUnits

    private fun error(text: String, currency: String = "EGP") =
        (IncomeAmount.parse(text, currency) as AmountParseResult.Invalid).error

    @Test
    fun parsesIntoExactMinorUnits() {
        assertEquals(1_250_50L, valid("1250.5"))
        assertEquals(1_250_50L, valid("1,250.50"))
        assertEquals(1L, valid("0.01"))
        assertEquals(30L, valid("0.30"))
        assertEquals(1_234L, valid("1.234", "KWD"))
        assertEquals(1_000_000_000_00L, valid("1000000000"))
    }

    @Test
    fun rejectsBadAmounts() {
        assertEquals(IncomeValidationError.AMOUNT_BLANK, error("   "))
        assertEquals(IncomeValidationError.AMOUNT_INVALID, error("12a"))
        assertEquals(IncomeValidationError.AMOUNT_INVALID, error("1.2.3"))
        assertEquals(IncomeValidationError.AMOUNT_INVALID, error("."))
        assertEquals(IncomeValidationError.AMOUNT_NOT_POSITIVE, error("0"))
        assertEquals(IncomeValidationError.AMOUNT_NOT_POSITIVE, error("0.00"))
        assertEquals(IncomeValidationError.AMOUNT_NOT_POSITIVE, error("-5"))
        assertEquals(IncomeValidationError.AMOUNT_TOO_MANY_DECIMALS, error("1.234"))
        assertEquals(IncomeValidationError.AMOUNT_TOO_LARGE, error("1000000000.01"))
    }
}
