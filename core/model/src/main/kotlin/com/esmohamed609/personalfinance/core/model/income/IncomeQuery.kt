package com.esmohamed609.personalfinance.core.model.income

import java.time.LocalDate
import java.time.YearMonth

/** Inclusive range of days. Either end can be open. */
data class DateRange(val start: LocalDate?, val end: LocalDate?) {
    init {
        require(start == null || end == null || !start.isAfter(end)) { "start must not be after end" }
    }

    operator fun contains(date: LocalDate): Boolean =
        (start == null || !date.isBefore(start)) && (end == null || !date.isAfter(end))

    companion object {
        val ALL = DateRange(null, null)

        fun month(month: YearMonth) = DateRange(month.atDay(1), month.atEndOfMonth())
    }
}

/** Quick date choices offered in the filter bar. [CUSTOM] uses an explicit [DateRange]. */
enum class DatePreset {
    ALL_TIME,
    THIS_MONTH,
    LAST_MONTH,
    LAST_3_MONTHS,
    THIS_YEAR,
    CUSTOM,
    ;

    /** The range for [today]; null for [CUSTOM], which carries its own range. */
    fun rangeFor(today: LocalDate): DateRange? {
        val month = YearMonth.from(today)
        return when (this) {
            ALL_TIME -> DateRange.ALL
            THIS_MONTH -> DateRange.month(month)
            LAST_MONTH -> DateRange.month(month.minusMonths(1))
            LAST_3_MONTHS -> DateRange(month.minusMonths(2).atDay(1), month.atEndOfMonth())
            THIS_YEAR -> DateRange(today.withDayOfYear(1), today.withDayOfYear(today.lengthOfYear()))
            CUSTOM -> null
        }
    }
}

/**
 * What the income list shows. Empty sets mean "any".
 *
 * @property query matched case-insensitively against description, notes, category and account.
 */
data class IncomeFilter(
    val query: String = "",
    val datePreset: DatePreset = DatePreset.ALL_TIME,
    val customRange: DateRange = DateRange.ALL,
    val categoryIds: Set<Long> = emptySet(),
    val accountIds: Set<Long> = emptySet(),
) {
    fun dateRange(today: LocalDate): DateRange = datePreset.rangeFor(today) ?: customRange

    val isActive: Boolean
        get() = query.isNotBlank() || datePreset != DatePreset.ALL_TIME || categoryIds.isNotEmpty() || accountIds.isNotEmpty()
}

/** Sum of income in one currency. Currencies are never added together. */
data class CurrencyAmount(val currencyCode: String, val amount: Long)

/** Share of one category in the primary currency's total. */
data class CategoryShare(
    val category: IncomeCategory,
    val amount: Long,
    val count: Int,
    /** 0..100, rounded half up; the shares of one summary can sum to 99–101 because of rounding. */
    val percent: Int,
)

/**
 * Figures shown above the income list, computed from the filtered incomes.
 *
 * @property totals one entry per currency, the default currency (or the largest count) first.
 * @property averageMinor average entry of the primary currency, rounded half up to a minor unit.
 * @property thisMonth / lastMonth totals of the primary currency for the calendar months around
 * today, over every income regardless of the filter.
 */
data class IncomeSummary(
    val count: Int,
    val totals: List<CurrencyAmount>,
    val averageMinor: Long,
    val byCategory: List<CategoryShare>,
    val thisMonth: Long,
    val lastMonth: Long,
) {
    val primaryCurrency: String? get() = totals.firstOrNull()?.currencyCode
    val primaryTotal: Long get() = totals.firstOrNull()?.amount ?: 0L
}
