package com.esmohamed609.personalfinance.core.domain.transaction

import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.ExpenseDetails
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.DateRange
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import com.esmohamed609.personalfinance.core.model.transaction.CategoryKey
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transaction.TransactionItem
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import com.esmohamed609.personalfinance.core.model.transaction.TransactionTypeFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TransactionCalculatorTest {

    private val today = LocalDate.of(2026, 12, 10)
    private val created = Instant.parse("2026-12-10T10:00:00Z")
    private val food = ExpenseCategory(1, "Food", DefaultExpenseCategory.FOOD)
    private val bills = ExpenseCategory(4, "Bills", DefaultExpenseCategory.BILLS)
    private val fun_ = ExpenseCategory(6, "Entertainment", DefaultExpenseCategory.ENTERTAINMENT)
    private val salary = IncomeCategory(1, "Salary", DefaultIncomeCategory.SALARY)
    private var nextId = 1L

    private fun expense(
        amount: Long,
        category: ExpenseCategory = food,
        necessity: Necessity = Necessity.ESSENTIAL,
        date: LocalDate = today,
        currency: String = "EGP",
        accountId: Long = 1,
        description: String = "",
        notes: String = "",
    ) = ExpenseDetails(
        Expense(nextId++, amount, currency, accountId, category.id, date, necessity, description, notes, null, created, created),
        category,
        accountName = if (accountId == 1L) "Wallet" else "Bank",
        accountIsActive = true,
    ).toTransaction()

    private fun income(amount: Long, date: LocalDate = today, currency: String = "EGP", accountId: Long = 1) = IncomeDetails(
        Income(nextId++, amount, currency, accountId, salary.id, date, "Pay", "", created, created),
        salary,
        accountName = "Wallet",
        accountIsActive = true,
    ).toTransaction()

    /** A movement that changes where money sits but is not spending or earning. */
    private fun movement(kind: TransactionKind, amount: Long, date: LocalDate = today) = TransactionItem(
        kind = kind,
        id = nextId++,
        amount = amount,
        currencyCode = "EGP",
        accountId = 1,
        accountName = "Wallet",
        accountIsActive = true,
        categoryId = 0,
        categoryName = kind.name,
        date = date,
        description = "",
        notes = "",
        createdAt = created,
    )

    @Test
    fun spendingCountsOnlyExpenses() {
        val items = listOf(
            expense(100_00),
            expense(25_50),
            income(5_000_00),
            movement(TransactionKind.TRANSFER, 1_000_00),
            movement(TransactionKind.SAVINGS, 300_00),
        )
        assertEquals(125_50L, TransactionCalculator.totalSpent(items, "EGP"))
        assertEquals(5_000_00L, TransactionCalculator.totalEarned(items, "EGP"))
    }

    @Test
    fun summaryIgnoresTransfersAndSavings() {
        val items = listOf(
            expense(200_00),
            movement(TransactionKind.TRANSFER, 9_999_00),
            movement(TransactionKind.SAVINGS, 500_00, date = today.minusMonths(1)),
        )
        val summary = TransactionCalculator.summarize(items, items, today)

        assertEquals(200_00L, summary.spent)
        assertEquals(1, summary.expenseCount)
        assertEquals(0L, summary.earned)
        assertEquals(200_00L, summary.thisMonthSpent)
        assertEquals(0L, summary.lastMonthSpent)
        assertEquals(listOf("Food"), summary.byCategory.map { it.categoryName })
    }

    @Test
    fun summarySplitsEssentialAndOptionalExactly() {
        val items = listOf(
            expense(10_01, necessity = Necessity.ESSENTIAL),
            expense(20_02, category = bills, necessity = Necessity.ESSENTIAL),
            expense(5_00, category = fun_, necessity = Necessity.OPTIONAL),
            expense(0_01, category = fun_, necessity = Necessity.OPTIONAL),
        )
        val summary = TransactionCalculator.summarize(items, items, today)

        assertEquals(35_04L, summary.spent)
        assertEquals(30_03L, summary.essential)
        assertEquals(5_01L, summary.optional)
        assertEquals(summary.spent, summary.essential + summary.optional)
        // 3003 / 3504 = 85.70% -> 86.
        assertEquals(86, summary.essentialPercent)
    }

    @Test
    fun summaryAveragesAndRanksCategories() {
        val items = listOf(
            expense(100_00),
            expense(50_00, category = bills),
            expense(1_00),
        )
        val summary = TransactionCalculator.summarize(items, items, today)

        // (10000 + 5000 + 100) / 3 = 5033.33 -> 5033.
        assertEquals(50_33L, summary.averageExpense)
        assertEquals(listOf("Food", "Bills"), summary.byCategory.map { it.categoryName })
        assertEquals(listOf(101_00L, 50_00L), summary.byCategory.map { it.amount })
        assertEquals(listOf(2, 1), summary.byCategory.map { it.count })
        assertEquals(listOf(67, 33), summary.byCategory.map { it.percent })
    }

    @Test
    fun netIsIncomeMinusSpending() {
        val items = listOf(income(1_000_00), expense(1_250_00))
        val summary = TransactionCalculator.summarize(items, items, today)
        assertEquals(-250_00L, summary.net)
        assertEquals(1, summary.incomeCount)
    }

    @Test
    fun monthFiguresUseEveryExpenseEvenWhenFiltered() {
        val all = listOf(
            expense(100_00, date = today.withDayOfMonth(1)),
            expense(40_00, category = bills, date = LocalDate.of(2026, 11, 30)),
            expense(60_00, date = LocalDate.of(2026, 11, 1)),
            expense(999_00, date = LocalDate.of(2026, 10, 31)),
        )
        val onlyBills = TransactionCalculator.filter(all, TransactionFilter(categoryKeys = setOf(CategoryKey(TransactionKind.EXPENSE, bills.id))), today)
        val summary = TransactionCalculator.summarize(onlyBills, all, today)

        assertEquals(40_00L, summary.spent)
        assertEquals(100_00L, summary.thisMonthSpent)
        assertEquals(100_00L, summary.lastMonthSpent)
    }

    @Test
    fun currenciesAreNeverMixed() {
        val items = listOf(
            expense(100_00, currency = "USD"),
            expense(50_00, currency = "USD"),
            expense(10_00, currency = "EGP"),
        )
        val summary = TransactionCalculator.summarize(items, items, today)

        // EGP is the app default, so it leads even with fewer entries.
        assertEquals("EGP", summary.currencyCode)
        assertEquals(10_00L, summary.spent)
        assertEquals(listOf("USD"), summary.otherCurrencies)

        val usdOnly = items.filter { it.currencyCode == "USD" }
        assertEquals("USD", TransactionCalculator.summarize(usdOnly, items, today).currencyCode)
        assertEquals(150_00L, TransactionCalculator.summarize(usdOnly, items, today).spent)
    }

    @Test
    fun emptyListHasNoCurrencyAndZeroTotals() {
        val summary = TransactionCalculator.summarize(emptyList(), emptyList(), today)
        assertNull(summary.currencyCode)
        assertEquals(0L, summary.spent)
        assertEquals(0, summary.essentialPercent)
        assertEquals(0L, summary.averageExpense)
    }

    @Test(expected = ArithmeticException::class)
    fun sumsThrowInsteadOfOverflowing() {
        TransactionCalculator.totalSpent(listOf(expense(Long.MAX_VALUE), expense(1)), "EGP")
    }

    @Test
    fun filtersByTypeAndNecessity() {
        val essential = expense(1_00, necessity = Necessity.ESSENTIAL)
        val optional = expense(2_00, category = fun_, necessity = Necessity.OPTIONAL)
        val pay = income(3_00)
        val items = listOf(essential, optional, pay)

        fun ids(type: TransactionTypeFilter) = TransactionCalculator.filter(items, TransactionFilter(type = type), today).map { it.key }
        assertEquals(items.map { it.key }, ids(TransactionTypeFilter.ALL))
        assertEquals(listOf(essential.key, optional.key), ids(TransactionTypeFilter.EXPENSES))
        assertEquals(listOf(essential.key), ids(TransactionTypeFilter.ESSENTIAL))
        assertEquals(listOf(optional.key), ids(TransactionTypeFilter.OPTIONAL))
        assertEquals(listOf(pay.key), ids(TransactionTypeFilter.INCOME))
    }

    @Test
    fun filtersByDateAccountCategoryAndSearch() {
        val lunch = expense(1_00, description = "Lunch with team", date = today)
        val taxi = expense(2_00, category = bills, notes = "Uber to airport", accountId = 2, date = today.minusMonths(1))
        val old = expense(3_00, date = LocalDate.of(2025, 6, 1))
        val items = listOf(lunch, taxi, old)

        assertEquals(listOf(lunch), TransactionCalculator.filter(items, TransactionFilter(datePreset = DatePreset.THIS_MONTH), today))
        assertEquals(
            listOf(taxi),
            TransactionCalculator.filter(
                items,
                TransactionFilter(datePreset = DatePreset.CUSTOM, customRange = DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))),
                today,
            ),
        )
        assertEquals(listOf(taxi), TransactionCalculator.filter(items, TransactionFilter(accountIds = setOf(2)), today))
        assertEquals(listOf(taxi), TransactionCalculator.filter(items, TransactionFilter(query = "UBER airport"), today))
        assertEquals(listOf(lunch, old), TransactionCalculator.filter(items, TransactionFilter(query = "food"), today))
        assertEquals(listOf(taxi), TransactionCalculator.filter(items, TransactionFilter(query = "bank"), today))
        assertTrue(TransactionCalculator.filter(items, TransactionFilter(query = "lunch airport"), today).isEmpty())
    }

    @Test
    fun categoryFilterKeepsIncomeAndExpenseIdsApart() {
        // Income category 1 (Salary) and expense category 1 (Food) share an id.
        val lunch = expense(1_00)
        val pay = income(5_00)
        val onlySalary = TransactionCalculator.filter(
            listOf(lunch, pay),
            TransactionFilter(categoryKeys = setOf(CategoryKey(TransactionKind.INCOME, 1))),
            today,
        )
        assertEquals(listOf(pay), onlySalary)
    }

    @Test
    fun mergeSortsNewestFirst() {
        val older = expense(1_00, date = today.minusDays(2))
        val newest = income(2_00, date = today)
        val middle = expense(3_00, date = today.minusDays(1))
        val merged = TransactionCalculator.merge(emptyList(), emptyList())
        assertTrue(merged.isEmpty())
        assertEquals(listOf(newest, middle, older), listOf(older, newest, middle).sortedWith(TransactionCalculator.DisplayOrder))
    }

    @Test
    fun balanceAfterExpenseGivesBackTheEditedAmountFirst() {
        assertEquals(-15_00L, TransactionCalculator.balanceAfterExpense(currentBalance = 10_00, amount = 25_00))
        // Editing a 40.00 expense to 30.00 on an account now at 60.00 leaves 70.00.
        assertEquals(70_00L, TransactionCalculator.balanceAfterExpense(currentBalance = 60_00, amount = 30_00, previousAmount = 40_00))
    }

    @Test
    fun onlyExpenseKindCountsAsSpending() {
        assertEquals(listOf(TransactionKind.EXPENSE), TransactionKind.entries.filter { it.countsAsSpending })
        assertEquals(listOf(TransactionKind.INCOME), TransactionKind.entries.filter { it.countsAsIncome })
    }
}
