package com.esmohamed609.personalfinance.core.domain.income

import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import java.math.BigDecimal

/** Result of reading an income amount typed by the user. */
sealed interface AmountParseResult {
    data class Valid(val minorUnits: Long) : AmountParseResult
    data class Invalid(val error: IncomeValidationError) : AmountParseResult
}

/** Strict validation for income amounts: a positive number with at most the currency's decimals. */
object IncomeAmount {
    /** Largest single income, in major units. Keeps every account sum far from Long overflow. */
    val MaxMajorUnits: BigDecimal = BigDecimal("1000000000")

    fun parse(text: String, currencyCode: String): AmountParseResult {
        val cleaned = text.trim().replace(",", "").replace(" ", "")
        if (cleaned.isEmpty()) return AmountParseResult.Invalid(IncomeValidationError.AMOUNT_BLANK)
        val number = cleaned.toBigDecimalOrNull()
            ?.takeIf { cleaned.matches(Regex("""-?\d*\.?\d*""")) }
            ?: return AmountParseResult.Invalid(IncomeValidationError.AMOUNT_INVALID)
        if (number.signum() <= 0) return AmountParseResult.Invalid(IncomeValidationError.AMOUNT_NOT_POSITIVE)
        if (number > MaxMajorUnits) return AmountParseResult.Invalid(IncomeValidationError.AMOUNT_TOO_LARGE)
        if (number.stripTrailingZeros().scale() > SupportedCurrencies.fractionDigits(currencyCode)) {
            return AmountParseResult.Invalid(IncomeValidationError.AMOUNT_TOO_MANY_DECIMALS)
        }
        val minor = Money.parse(cleaned, currencyCode)
            ?: return AmountParseResult.Invalid(IncomeValidationError.AMOUNT_INVALID)
        return AmountParseResult.Valid(minor)
    }
}
