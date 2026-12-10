package com.esmohamed609.personalfinance.core.domain.transfer

import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import java.math.BigDecimal

/** Result of reading a transfer amount typed by the user. */
sealed interface TransferAmountResult {
    data class Valid(val minorUnits: Long) : TransferAmountResult
    data class Invalid(val error: TransferValidationError) : TransferAmountResult
}

/** Strict parsing of a typed amount: a positive number with at most the currency's decimals. */
object TransferAmount {
    /** Largest single transfer, in major units. Keeps every balance far from Long overflow. */
    val MaxMajorUnits: BigDecimal = BigDecimal("1000000000")

    /** [MaxMajorUnits] in minor units of [currencyCode]. */
    fun maxMinorUnits(currencyCode: String): Long =
        MaxMajorUnits.movePointRight(SupportedCurrencies.fractionDigits(currencyCode)).longValueExact()

    fun parse(text: String, currencyCode: String): TransferAmountResult {
        val cleaned = text.trim().replace(",", "").replace(" ", "")
        if (cleaned.isEmpty()) return TransferAmountResult.Invalid(TransferValidationError.AMOUNT_BLANK)
        val number = cleaned.toBigDecimalOrNull()
            ?.takeIf { cleaned.matches(Regex("""-?\d*\.?\d*""")) }
            ?: return TransferAmountResult.Invalid(TransferValidationError.AMOUNT_INVALID)
        if (number.signum() <= 0) return TransferAmountResult.Invalid(TransferValidationError.AMOUNT_NOT_POSITIVE)
        if (number > MaxMajorUnits) return TransferAmountResult.Invalid(TransferValidationError.AMOUNT_TOO_LARGE)
        if (number.stripTrailingZeros().scale() > SupportedCurrencies.fractionDigits(currencyCode)) {
            return TransferAmountResult.Invalid(TransferValidationError.AMOUNT_TOO_MANY_DECIMALS)
        }
        val minor = Money.parse(cleaned, currencyCode)
            ?: return TransferAmountResult.Invalid(TransferValidationError.AMOUNT_INVALID)
        return TransferAmountResult.Valid(minor)
    }
}
