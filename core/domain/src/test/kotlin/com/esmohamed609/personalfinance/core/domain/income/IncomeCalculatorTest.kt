package com.esmohamed609.personalfinance.core.domain.income

import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.DateRange
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class IncomeCalculatorTest {

    private val today = LocalDate.of(2026, 12, 10)
    private val salary = IncomeCategory(1, "Salary", DefaultIncomeCategory.SALARY)
    private val freelancing = IncomeCategory(2, "Freelancing", DefaultIncomeCategory.FREELANCING)
    private val tutoring = IncomeCategory(100, "Tutoring", null)

    private var nextId = 1L

    private fun item(
        amount: Long,
        date: LocalDate = today,
        category: IncomeCategory = salary,
        accountId: Long = 1,
        accountName: String = "CIB Payroll",
        currency: String = "EGP",
        description: String = "",
        notes: String = "",
    ) = IncomeDetails(
        income = Income(
            id = nextId++,
            amount = amount,
            currencyCode = currency,
            accountId = accountId,
            categoryId = category.id,
            date = date,
            description = description,
            notes = notes,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        ),
        category = category,
        accountName = accountName,
        accountIsActive = true,
    )

    @Test
    fun sumIsExactInMinorUnits() {
        // 0.10 + 0.20 is 0.30 exactly, unlike Double arithmetic.
        assertEquals(30L, IncomeCalculator.sum(listOf(10L, 20L)))
        assertEquals(0.30000000000000004, 0.1 + 0.2, 0.0)
        assertEquals(1_000_000_000_00L * 3, IncomeCalculator.sum(List(3) { 1_000_000_000_00L }))
    }

    @Test
    fun sumRefusesToOverflow() {
        assertThrows(ArithmeticException::class.java) {
            IncomeCalculator.sum(listOf(Long.MAX_VALUE, 1L))
        }
    }

    @Test
    fun averageRoundsHalfUpToTheMinorUnit() {
        assertEquals(0L, IncomeCalculator.average(emptyList()))
        assertEquals(2L, IncomeCalculator.average(listOf(1L, 2L))) // 1.5 -> 2
        assertEquals(33L, IncomeCalculator.average(listOf(100L, 0L, 0L))) // 33.33 -> 33
        assertEquals(67L, IncomeCalculator.average(listOf(100L, 100L, 0L))) // 66.67 -> 67
    }

    @Test
    fun percentRoundsHalfUpAndHandlesZeroTotal() {
        assertEquals(0, IncomeCalculator.percent(10, 0))
        assertEquals(33, IncomeCalculator.percent(1, 3))
        assertEquals(67, IncomeCalculator.percent(2, 3))
        assertEquals(50, IncomeCalculator.percent(1, 2))
        assertEquals(100, IncomeCalculator.percent(7, 7))
    }

    @Test
    fun changePercentComparesMonths() {
        assertEquals(null, IncomeCalculator.changePercent(100, 0))
        assertEquals(25, IncomeCalculator.changePercent(125, 100))
        assertEquals(-50, IncomeCalculator.changePercent(50, 100))
        assertEquals(0, IncomeCalculator.changePercent(100, 100))
        assertEquals(-100, IncomeCalculator.changePercent(0, 100))
        assertEquals(-33, IncomeCalculator.changePercent(2, 3)) // -33.3 -> -33
        assertEquals(17, IncomeCalculator.changePercent(7, 6)) // 16.67 -> 17
    }

    @Test
    fun totalsAreKeptPerCurrencyWithTheDefaultFirst() {
        val items = listOf(
            item(100_00, currency = "USD"),
            item(200_00, currency = "USD"),
            item(5_000_00, currency = "EGP"),
            item(1_500, currency = "KWD"),
        )

        val totals = IncomeCalculator.totalsByCurrency(items)

        assertEquals(listOf("EGP", "USD", "KWD"), totals.map { it.currencyCode })
        assertEquals(listOf(5_000_00L, 300_00L, 1_500L), totals.map { it.amount })
    }

    @Test
    fun filtersByDateRangeInclusive() {
        val items = listOf(
            item(1, date = LocalDate.of(2026, 11, 30)),
            item(2, date = LocalDate.of(2026, 12, 1)),
            item(3, date = LocalDate.of(2026, 12, 10)),
        )

        val thisMonth = IncomeCalculator.filter(items, IncomeFilter(datePreset = DatePreset.THIS_MONTH), today)
        val lastMonth = IncomeCalculator.filter(items, IncomeFilter(datePreset = DatePreset.LAST_MONTH), today)
        val custom = IncomeCalculator.filter(
            items,
            IncomeFilter(
                datePreset = DatePreset.CUSTOM,
                customRange = DateRange(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1)),
            ),
            today,
        )

        assertEquals(listOf(2L, 3L), thisMonth.map { it.income.amount })
        assertEquals(listOf(1L), lastMonth.map { it.income.amount })
        assertEquals(listOf(1L, 2L), custom.map { it.income.amount })
    }

    @Test
    fun filtersByCategoryAndAccount() {
        val items = listOf(
            item(1, category = salary, accountId = 1),
            item(2, category = freelancing, accountId = 2),
            item(3, category = tutoring, accountId = 2),
        )

        assertEquals(
            listOf(2L, 3L),
            IncomeCalculator.filter(items, IncomeFilter(categoryIds = setOf(2, 100)), today).map { it.income.amount },
        )
        assertEquals(
            listOf(3L),
            IncomeCalculator.filter(items, IncomeFilter(categoryIds = setOf(100), accountIds = setOf(2)), today)
                .map { it.income.amount },
        )
        assertEquals(
            emptyList<Long>(),
            IncomeCalculator.filter(items, IncomeFilter(categoryIds = setOf(1), accountIds = setOf(2)), today)
                .map { it.income.amount },
        )
    }

    @Test
    fun searchMatchesEveryWordAcrossFieldsIgnoringCase() {
        val items = listOf(
            item(1, description = "December payroll", accountName = "CIB"),
            item(2, category = freelancing, notes = "Logo for ACME", accountName = "InstaPay"),
            item(3, category = tutoring, description = "Math lessons", accountName = "Wallet"),
        )

        fun search(query: String) = IncomeCalculator.filter(items, IncomeFilter(query = query), today).map { it.income.amount }

        assertEquals(listOf(1L), search("payroll"))
        assertEquals(listOf(2L), search("acme"))
        assertEquals(listOf(2L), search("freelancing instapay"))
        assertEquals(listOf(3L), search("  TUTORING  "))
        assertEquals(listOf(1L, 2L, 3L), search(""))
        assertEquals(emptyList<Long>(), search("payroll instapay"))
    }

    @Test
    fun summaryUsesFilteredItemsAndMonthTotalsFromAll() {
        val all = listOf(
            item(10_000_00, date = LocalDate.of(2026, 12, 1), category = salary),
            item(2_500_50, date = LocalDate.of(2026, 12, 5), category = freelancing),
            item(9_000_00, date = LocalDate.of(2026, 11, 1), category = salary),
            item(50_00, date = LocalDate.of(2026, 12, 2), currency = "USD"),
        )
        val filtered = IncomeCalculator.filter(all, IncomeFilter(categoryIds = setOf(salary.id)), today)

        val summary = IncomeCalculator.summarize(filtered, all, today)

        assertEquals(3, summary.count)
        assertEquals("EGP", summary.primaryCurrency)
        assertEquals(19_000_00L, summary.primaryTotal)
        assertEquals(9_500_00L, summary.averageMinor)
        assertEquals(listOf("EGP", "USD"), summary.totals.map { it.currencyCode })
        // Month totals ignore the category filter and the other currency.
        assertEquals(12_500_50L, summary.thisMonth)
        assertEquals(9_000_00L, summary.lastMonth)
        assertEquals(listOf(salary.id), summary.byCategory.map { it.category.id })
        assertEquals(100, summary.byCategory.single().percent)
    }

    @Test
    fun categoryBreakdownIsSortedByAmount() {
        val items = listOf(
            item(1_000, category = salary),
            item(3_000, category = freelancing),
            item(1_000, category = freelancing),
        )

        val summary = IncomeCalculator.summarize(items, items, today)

        assertEquals(listOf("Freelancing", "Salary"), summary.byCategory.map { it.category.name })
        assertEquals(listOf(4_000L, 1_000L), summary.byCategory.map { it.amount })
        assertEquals(listOf(2, 1), summary.byCategory.map { it.count })
        assertEquals(listOf(80, 20), summary.byCategory.map { it.percent })
    }

    @Test
    fun emptySummaryIsZero() {
        val summary = IncomeCalculator.summarize(emptyList(), emptyList(), today)

        assertEquals(0, summary.count)
        assertEquals(null, summary.primaryCurrency)
        assertEquals(0L, summary.primaryTotal)
        assertEquals(0L, summary.thisMonth)
    }
}
