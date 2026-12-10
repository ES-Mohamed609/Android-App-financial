package com.esmohamed609.personalfinance.core.model.account

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Currencies the user can pick for an account. EGP comes first because it is the default. */
object SupportedCurrencies {
    const val DEFAULT = "EGP"

    val codes: List<String> = listOf("EGP", "USD", "EUR", "GBP", "SAR", "AED", "KWD")

    fun isSupported(code: String): Boolean = code in codes

    fun fractionDigits(code: String): Int =
        Currency.getInstance(code).defaultFractionDigits.coerceAtLeast(0)
}

/** Conversion between minor units and text. */
object Money {
    /** Largest amount accepted from input, in major units, so minor units never overflow. */
    private val MaxMajorUnits = BigDecimal("1000000000000")

    /**
     * Parses user input such as "1,250.5" or "-20" into minor units of [currencyCode].
     *
     * Returns null for text that is not a number, has more decimals than the currency allows, or is
     * too large. Blank text is zero.
     */
    fun parse(text: String, currencyCode: String): Long? {
        val cleaned = text.trim().replace(",", "").replace(" ", "")
        if (cleaned.isEmpty()) return 0L
        if (!cleaned.matches(Regex("""-?\d*\.?\d*""")) || cleaned == "-" || cleaned == "." || cleaned == "-.") return null
        val value = cleaned.toBigDecimalOrNull() ?: return null
        val digits = SupportedCurrencies.fractionDigits(currencyCode)
        if (value.stripTrailingZeros().scale() > digits) return null
        if (value.abs() >= MaxMajorUnits) return null
        return value.movePointRight(digits).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
    }

    /** Plain number for an input field, without grouping or symbol: 125050 EGP -> "1250.50". */
    fun toInput(minorUnits: Long, currencyCode: String): String {
        if (minorUnits == 0L) return ""
        val digits = SupportedCurrencies.fractionDigits(currencyCode)
        return BigDecimal.valueOf(minorUnits, digits).toPlainString()
    }

    /** Localized amount with currency, e.g. "EGP 1,250.50" or "$10.00". */
    fun format(minorUnits: Long, currencyCode: String, locale: Locale = Locale.getDefault()): String {
        val currency = Currency.getInstance(currencyCode)
        val digits = SupportedCurrencies.fractionDigits(currencyCode)
        val format = NumberFormat.getCurrencyInstance(locale).apply {
            this.currency = currency
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
        return format.format(BigDecimal.valueOf(minorUnits, digits))
    }
}
