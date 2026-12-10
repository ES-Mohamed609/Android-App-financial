package com.esmohamed609.personalfinance.core.domain.dashboard

import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.AccountsOverview
import com.esmohamed609.personalfinance.core.model.account.CurrencyTotal
import com.esmohamed609.personalfinance.core.model.dashboard.BudgetUsage
import com.esmohamed609.personalfinance.core.model.dashboard.CashFlowBucket
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntry
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntryKind
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardPeriod
import com.esmohamed609.personalfinance.core.model.income.CurrencyAmount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class DashboardCalculatorTest {

    private val december = DashboardPeriod.Month(YearMonth.of(2026, 12))

    private fun account(id: Long, type: AccountType, balance: Long, currency: String = "EGP", active: Boolean = true) =
        AccountWithBalance(
            Account(
                id = id, name = "A$id", type = type, currencyCode = currency, openingBalance = balance,
                createdAt = Instant.EPOCH, icon = type.defaultIcon, color = type.defaultColor, isActive = active,
            ),
            balance,
        )

    private fun overview(vararg accounts: AccountWithBalance): AccountsOverview {
        val active = accounts.filter { it.account.isActive }
        return AccountsOverview(
            activeAccounts = active,
            archivedAccounts = accounts.filterNot { it.account.isActive },
            totals = active.groupBy { it.account.currencyCode }
                .map { (code, list) -> CurrencyTotal(code, list.sumOf { it.currentBalance }, list.size) }
                .sortedByDescending { it.currencyCode == "EGP" },
        )
    }

    private var nextKey = 0
    private fun entry(kind: DashboardEntryKind, amount: Long, date: LocalDate, currency: String = "EGP") =
        DashboardEntry(
            key = "e${nextKey++}", kind = kind, amount = amount, currencyCode = currency, date = date,
            title = "t", category = "c", accountName = "a", createdAt = Instant.EPOCH.plusSeconds(nextKey.toLong()),
        )

    @Test
    fun totalsUseOnlyIncomeAndExpenseInThePeriodAndPrimaryCurrency() {
        val entries = listOf(
            entry(DashboardEntryKind.INCOME, 1_000_000, LocalDate.of(2026, 12, 1)),
            entry(DashboardEntryKind.INCOME, 250_050, LocalDate.of(2026, 12, 31)),
            entry(DashboardEntryKind.EXPENSE, 400_025, LocalDate.of(2026, 12, 15)),
            // Transfers are never income or expense.
            entry(DashboardEntryKind.TRANSFER, 300_000, LocalDate.of(2026, 12, 10)),
            // Outside the month.
            entry(DashboardEntryKind.INCOME, 999, LocalDate.of(2026, 11, 30)),
            entry(DashboardEntryKind.EXPENSE, 999, LocalDate.of(2027, 1, 1)),
            // Other currency.
            entry(DashboardEntryKind.INCOME, 5_000, LocalDate.of(2026, 12, 5), currency = "USD"),
        )
        val summary = DashboardCalculator.summarize(december, overview(account(1, AccountType.CASH, 0)), entries)

        assertEquals("EGP", summary.currencyCode)
        assertEquals(1_250_050L, summary.income)
        assertEquals(400_025L, summary.expenses)
        assertEquals(850_025L, summary.netSavings)
        // 850025 / 1250050 = 67.998% -> 68
        assertEquals(68, summary.savingsRate)
        assertEquals(5, summary.recent.size)
        assertEquals(LocalDate.of(2026, 12, 31), summary.recent.first().date)
    }

    @Test
    fun savingsAreCountedOnceInsideTotalBalance() {
        val summary = DashboardCalculator.summarize(
            december,
            overview(
                account(1, AccountType.CASH, 100_000),
                account(2, AccountType.SAVINGS_ACCOUNT, 500_000),
                account(3, AccountType.SAVINGS_ACCOUNT, 70_000, active = false),
                account(4, AccountType.BANK_ACCOUNT, 2_000, currency = "USD"),
            ),
            emptyList(),
        )
        assertEquals(600_000L, summary.totalBalance)
        assertEquals(500_000L, summary.totalSavings)
        assertEquals(listOf(CurrencyAmount("USD", 2_000)), summary.otherBalances)
        assertEquals(2, summary.accounts.filter { it.account.currencyCode == "EGP" }.size)
    }

    @Test
    fun savingsRateIsNullWithoutIncomeAndNegativeWhenOverspending() {
        assertNull(DashboardCalculator.savingsRate(0, 100))
        assertEquals(-50, DashboardCalculator.savingsRate(1_000, 1_500))
        assertEquals(100, DashboardCalculator.savingsRate(1_000, 0))
        // 1/3 = 33.33 -> 33 ; 2/3 = 66.67 -> 67
        assertEquals(33, DashboardCalculator.savingsRate(3, 2))
        assertEquals(67, DashboardCalculator.savingsRate(3, 1))
    }

    @Test
    fun changeComparesWithThePreviousPeriodOfTheSameLength() {
        val entries = listOf(
            entry(DashboardEntryKind.INCOME, 200, LocalDate.of(2026, 11, 3)),
            entry(DashboardEntryKind.INCOME, 300, LocalDate.of(2026, 12, 3)),
            entry(DashboardEntryKind.EXPENSE, 100, LocalDate.of(2026, 12, 4)),
        )
        val summary = DashboardCalculator.summarize(december, overview(), entries)
        assertEquals(50, summary.incomeChange)
        assertNull(summary.expenseChange)

        val custom = DashboardPeriod.Custom(LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 20))
        assertEquals(
            DashboardPeriod.Custom(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)),
            custom.previous(),
        )
    }

    @Test
    fun cashFlowIsDailyForAMonthAndMonthlyForLongRanges() {
        val entries = listOf(
            entry(DashboardEntryKind.INCOME, 10, LocalDate.of(2026, 12, 1)),
            entry(DashboardEntryKind.INCOME, 15, LocalDate.of(2026, 12, 1)),
            entry(DashboardEntryKind.EXPENSE, 7, LocalDate.of(2026, 12, 31)),
        )
        val (bucket, points) = DashboardCalculator.cashFlow(december, entries)
        assertEquals(CashFlowBucket.DAY, bucket)
        assertEquals(31, points.size)
        assertEquals(25L, points.first().income)
        assertEquals(7L, points.last().expense)
        assertEquals(entries.filter { it.kind == DashboardEntryKind.INCOME }.sumOf { it.amount }, points.sumOf { it.income })

        val year = DashboardPeriod.Custom(LocalDate.of(2026, 1, 15), LocalDate.of(2026, 12, 31))
        val (yearBucket, yearPoints) = DashboardCalculator.cashFlow(year, entries)
        assertEquals(CashFlowBucket.MONTH, yearBucket)
        assertEquals(12, yearPoints.size)
        assertEquals(25L, yearPoints.last().income)
    }

    @Test
    fun budgetUsageSumsPrimaryCurrencyBudgets() {
        val summary = DashboardCalculator.summarize(
            december,
            overview(account(1, AccountType.CASH, 0)),
            emptyList(),
            budgets = listOf(
                BudgetUsage("Food", 50_000, 100_000, "EGP"),
                BudgetUsage("Rent", 300_000, 300_000, "EGP"),
                BudgetUsage("Travel", 10, 20, "USD"),
            ),
        )
        assertEquals(350_000L, summary.budgetUsage!!.spent)
        assertEquals(400_000L, summary.budgetUsage!!.limit)
        assertEquals("Rent", summary.budgets.first().name)
    }

    @Test
    fun noAccountsFallsBackToDefaultCurrencyAndZeroes() {
        val summary = DashboardCalculator.summarize(december, overview(), emptyList())
        assertEquals("EGP", summary.currencyCode)
        assertEquals(0L, summary.totalBalance)
        assertNull(summary.savingsRate)
        assertNull(summary.budgetUsage)
    }
}
