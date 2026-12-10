package com.esmohamed609.personalfinance.core.domain.income

import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.income.CategoryShare
import com.esmohamed609.personalfinance.core.model.income.CurrencyAmount
import com.esmohamed609.personalfinance.core.model.income.DateRange
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import com.esmohamed609.personalfinance.core.model.income.IncomeSummary
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * Pure income math: filtering and summaries. Every sum is over Long minor units with overflow
 * checks, and division uses BigDecimal with explicit rounding, so results are exact.
 */
object IncomeCalculator {

    /** Incomes that match [filter], keeping the input order. */
    fun filter(items: List<IncomeDetails>, filter: IncomeFilter, today: LocalDate): List<IncomeDetails> {
        val range = filter.dateRange(today)
        val terms = filter.query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return items.filter { item ->
            item.income.date in range &&
                (filter.categoryIds.isEmpty() || item.income.categoryId in filter.categoryIds) &&
                (filter.accountIds.isEmpty() || item.income.accountId in filter.accountIds) &&
                terms.all { term -> item.searchText.contains(term) }
        }
    }

    private val IncomeDetails.searchText: String
        get() = listOf(income.description, income.notes, category.name, accountName)
            .joinToString("\n")
            .lowercase()

    /**
     * Totals per currency, in display order: the app's default currency first, then by number of
     * entries, then by code.
     */
    fun totalsByCurrency(items: List<IncomeDetails>): List<CurrencyAmount> =
        items.groupBy { it.income.currencyCode }
            .map { (code, list) -> Triple(code, list.size, sum(list.map { it.income.amount })) }
            .sortedWith(
                compareByDescending<Triple<String, Int, Long>> { it.first == SupportedCurrencies.DEFAULT }
                    .thenByDescending { it.second }
                    .thenBy { it.first },
            )
            .map { CurrencyAmount(it.first, it.third) }

    /** Exact sum that throws instead of wrapping around on overflow. */
    fun sum(amounts: List<Long>): Long = amounts.fold(0L) { acc, value -> Math.addExact(acc, value) }

    /** Average in minor units, rounded half up. Zero for no entries. */
    fun average(amounts: List<Long>): Long {
        if (amounts.isEmpty()) return 0L
        return BigDecimal.valueOf(sum(amounts))
            .divide(BigDecimal.valueOf(amounts.size.toLong()), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /** Whole-number percentage of [part] in [total], rounded half up. */
    fun percent(part: Long, total: Long): Int {
        if (total <= 0L) return 0
        return BigDecimal.valueOf(part).multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(total), 0, RoundingMode.HALF_UP)
            .toInt()
    }

    /**
     * Change from [previous] to [current] as a whole percentage, rounded half up (away from zero).
     * Null when there is nothing to compare against.
     */
    fun changePercent(current: Long, previous: Long): Int? {
        if (previous <= 0L) return null
        return BigDecimal.valueOf(current - previous).multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(previous), 0, RoundingMode.HALF_UP)
            .toInt()
    }

    /**
     * Summary of [filtered]. Month figures come from [all] so they stay meaningful while a filter is
     * applied, and use the same primary currency as the totals.
     */
    fun summarize(filtered: List<IncomeDetails>, all: List<IncomeDetails>, today: LocalDate): IncomeSummary {
        val totals = totalsByCurrency(filtered)
        val primary = totals.firstOrNull()?.currencyCode
            ?: totalsByCurrency(all).firstOrNull()?.currencyCode
        val primaryItems = filtered.filter { it.income.currencyCode == primary }
        val primaryTotal = sum(primaryItems.map { it.income.amount })
        val byCategory = primaryItems
            .groupBy { it.category.id }
            .map { (_, list) ->
                val amount = sum(list.map { it.income.amount })
                CategoryShare(
                    category = list.first().category,
                    amount = amount,
                    count = list.size,
                    percent = percent(amount, primaryTotal),
                )
            }
            .sortedWith(compareByDescending<CategoryShare> { it.amount }.thenBy { it.category.name })

        val month = YearMonth.from(today)
        fun monthTotal(target: YearMonth): Long {
            val range = DateRange.month(target)
            return sum(
                all.filter { it.income.currencyCode == primary && it.income.date in range }
                    .map { it.income.amount },
            )
        }
        return IncomeSummary(
            count = filtered.size,
            totals = totals,
            averageMinor = average(primaryItems.map { it.income.amount }),
            byCategory = byCategory,
            thisMonth = monthTotal(month),
            lastMonth = monthTotal(month.minusMonths(1)),
        )
    }
}
