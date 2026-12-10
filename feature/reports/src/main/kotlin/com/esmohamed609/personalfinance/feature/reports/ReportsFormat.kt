package com.esmohamed609.personalfinance.feature.reports

import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.analytics.BucketSize
import com.esmohamed609.personalfinance.core.model.analytics.PeriodBucket
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriod
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Text formatting for the Reports screen. Pure functions so tests can check them. */
internal object ReportsFormat {

    fun money(minor: Long, currency: String, locale: Locale = Locale.getDefault()): String =
        Money.format(minor, currency, locale)

    /** Money with an explicit sign, e.g. "+EGP 120.00" or "-EGP 40.00". */
    fun signedMoney(minor: Long, currency: String, locale: Locale = Locale.getDefault()): String = when {
        minor > 0 -> "+" + money(minor, currency, locale)
        minor < 0 -> "-" + money(-minor, currency, locale)
        else -> money(0, currency, locale)
    }

    /** Short axis label in major units: 950, 12.5K, 3.2M. */
    fun compact(minor: Long, currency: String): String {
        val major = BigDecimal.valueOf(minor, SupportedCurrencies.fractionDigits(currency))
        val abs = major.abs()
        val sign = if (major.signum() < 0) "-" else ""
        return sign + when {
            abs >= BigDecimal(1_000_000_000) -> abs.divide(BigDecimal(1_000_000_000), 1, RoundingMode.HALF_UP).strip() + "B"
            abs >= BigDecimal(1_000_000) -> abs.divide(BigDecimal(1_000_000), 1, RoundingMode.HALF_UP).strip() + "M"
            abs >= BigDecimal(1_000) -> abs.divide(BigDecimal(1_000), 1, RoundingMode.HALF_UP).strip() + "K"
            else -> abs.setScale(0, RoundingMode.HALF_UP).toPlainString()
        }
    }

    private fun BigDecimal.strip(): String = stripTrailingZeros().toPlainString()

    /** "42.5%", or "–" when there is no value. */
    fun percent(value: BigDecimal?): String = value?.let { it.stripTrailingZeros().toPlainString().let { s -> "$s%" } } ?: "–"

    /** "+12.5%" style change label. */
    fun signedPercent(value: BigDecimal?): String = when {
        value == null -> "–"
        value.signum() > 0 -> "+" + percent(value)
        else -> percent(value)
    }

    /** Title of a period in the period navigator. */
    fun periodTitle(period: ReportPeriod, locale: Locale = Locale.getDefault()): String = when (period.type) {
        ReportPeriodType.MONTH -> DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(period.start)
        ReportPeriodType.QUARTER -> "Q${(period.start.monthValue - 1) / 3 + 1} ${period.start.year}"
        ReportPeriodType.YEAR -> period.start.year.toString()
        ReportPeriodType.WEEK, ReportPeriodType.CUSTOM -> range(period.start, period.end, locale)
    }

    /** "1 – 7 Dec 2026"-style range that only repeats the month or year when they differ. */
    fun range(start: LocalDate, end: LocalDate, locale: Locale = Locale.getDefault()): String {
        val full = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
        if (start == end) return full.format(start)
        val startPattern = when {
            start.year != end.year -> "d MMM yyyy"
            start.month != end.month -> "d MMM"
            else -> "d"
        }
        return DateTimeFormatter.ofPattern(startPattern, locale).format(start) + " – " + full.format(end)
    }

    /** Short label under a chart bar. */
    fun bucketLabel(bucket: PeriodBucket, locale: Locale = Locale.getDefault()): String = when (bucket.size) {
        BucketSize.DAY -> bucket.start.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        BucketSize.WEEK -> if (bucket.start == bucket.end) {
            bucket.start.dayOfMonth.toString()
        } else {
            "${bucket.start.dayOfMonth}–${bucket.end.dayOfMonth}"
        }
        BucketSize.MONTH -> bucket.start.month.getDisplayName(TextStyle.SHORT, locale)
        BucketSize.YEAR -> bucket.start.year.toString()
    }

    /** Full label of a bucket for the detail line under a chart. */
    fun bucketTitle(bucket: PeriodBucket, locale: Locale = Locale.getDefault()): String = when (bucket.size) {
        BucketSize.DAY -> DateTimeFormatter.ofPattern("EEEE d MMM yyyy", locale).format(bucket.start)
        BucketSize.MONTH -> if (bucket.start.dayOfMonth == 1 && bucket.end == YearMonth.from(bucket.end).atEndOfMonth()) {
            month(YearMonth.from(bucket.start), locale)
        } else {
            range(bucket.start, bucket.end, locale)
        }
        BucketSize.WEEK, BucketSize.YEAR -> range(bucket.start, bucket.end, locale)
    }

    fun month(month: YearMonth, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(month)

    fun shortMonth(month: YearMonth, locale: Locale = Locale.getDefault()): String =
        month.month.getDisplayName(TextStyle.SHORT, locale)
}
